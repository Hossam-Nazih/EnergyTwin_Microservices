package ma.emsi.energytwin.meter.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.emsi.energytwin.meter.entity.Building;
import ma.emsi.energytwin.meter.entity.ImportJob;
import ma.emsi.energytwin.meter.entity.Measurement;
import ma.emsi.energytwin.meter.repository.BuildingRepository;
import ma.emsi.energytwin.meter.repository.ImportJobRepository;
import ma.emsi.energytwin.meter.repository.MeasurementRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.*;

/**
 * Asynchronous CSV import. Header: {@code timestamp,<column>,<column>...}. The target is the column named
 * "value" or, if there is none, the first column; all columns are stored (they are the multivariate
 * history sent to the forecaster). Timestamps: ISO local date-time or "yyyy-MM-dd HH:mm[:ss]".
 *
 * Missing or non-numeric cells and missing time steps are filled CAUSALLY: forward-fill with the last known
 * value of the same column only (never a later one, so no future information leaks into the series).
 * At most MAX_GAP_STEPS consecutive steps are filled; longer gaps stay empty.
 */
@Service
public class ImportService {

    static final int MAX_GAP_STEPS = 48;
    private static final Logger log = LoggerFactory.getLogger(ImportService.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final BuildingRepository buildings;
    private final ImportJobRepository jobs;
    private final MeasurementRepository measurements;
    private final TransactionTemplate tx;
    private final ImportOutbox outbox;

    public ImportService(BuildingRepository buildings, ImportJobRepository jobs, MeasurementRepository measurements,
                         TransactionTemplate tx, ImportOutbox outbox) {
        this.buildings = buildings;
        this.jobs = jobs;
        this.measurements = measurements;
        this.tx = tx;
        this.outbox = outbox;
    }

    @Async
    public void runImport(UUID jobId, byte[] content) {
        ImportJob job = jobs.findById(jobId).orElseThrow();   // reassigned after the final save
        try {
            job.setStatus(ImportJob.Status.RUNNING);
            jobs.save(job);
            Building b = buildings.findById(job.getBuildingId()).orElseThrow();

            Parsed parsed = parse(content, job);
            Result res = tx.execute(s -> store(b, parsed));

            job.setRowsImported(res.real);
            job.setRowsImputed(res.imputed);
            job.setStatus(ImportJob.Status.DONE);
            boolean changed = res.real + res.imputed > 0;
            if (changed) job.eventPending(res.from, res.to);
            job = jobs.save(job);
            if (changed) outbox.publish(job);
        } catch (Exception e) {
            log.warn("import {} failed: {}", jobId, e.toString());
            job.setStatus(ImportJob.Status.FAILED);
            job.setErrorMessage(e.getMessage() == null ? e.toString() : e.getMessage());
            jobs.save(job);
        }
    }

    /** rows: timestamp -> one cell per column, null = missing/invalid. Duplicated timestamps: the last line wins. */
    record Parsed(List<String> columns, int targetIdx, TreeMap<LocalDateTime, Double[]> rows) {}

    Parsed parse(byte[] content, ImportJob job) throws Exception {
        TreeMap<LocalDateTime, Double[]> out = new TreeMap<>();
        int total = 0;
        List<String> cols;
        int targetIdx;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new ByteArrayInputStream(content), StandardCharsets.UTF_8))) {
            String header = r.readLine();
            if (header == null) throw new IllegalArgumentException("Empty file");
            String[] h = header.replace("\"", "").trim().split("[,;]");
            if (h.length < 2 || !h[0].trim().equalsIgnoreCase("timestamp")) {
                throw new IllegalArgumentException("First line must be the header: timestamp,value (more columns allowed)");
            }
            cols = new ArrayList<>();
            for (int i = 1; i < h.length; i++) cols.add(h[i].trim());
            if (new HashSet<>(cols).size() != cols.size() || cols.stream().anyMatch(String::isEmpty)) {
                throw new IllegalArgumentException("Header columns must be non-empty and unique");
            }
            targetIdx = Math.max(0, cols.indexOf("value"));

            String line;
            int lineNo = 1;
            while ((line = r.readLine()) != null) {
                lineNo++;
                if (line.isBlank()) continue;
                String[] p = line.split("[,;]", -1);
                if (p.length < 2) throw new IllegalArgumentException("Line " + lineNo + ": expected timestamp and values");
                LocalDateTime ts;
                try {
                    ts = LocalDateTime.parse(p[0].trim().replace("\"", "").replace(' ', 'T'));
                } catch (DateTimeParseException e) {
                    throw new IllegalArgumentException("Line " + lineNo + ": bad timestamp '" + p[0].trim() + "'");
                }
                Double[] cells = new Double[cols.size()];
                for (int i = 0; i < cols.size(); i++) {
                    if (i + 1 >= p.length) continue;
                    try {
                        double d = Double.parseDouble(p[i + 1].trim());
                        if (!Double.isNaN(d) && !Double.isInfinite(d)) cells[i] = d;
                    } catch (NumberFormatException ignored) { /* stays missing */ }
                }
                if (cells[targetIdx] != null && cells[targetIdx] < 0) cells[targetIdx] = null; // consumption cannot be negative
                out.put(ts, cells);
                total++;
            }
        }
        if (out.isEmpty()) throw new IllegalArgumentException("The file contains no data rows");
        job.setRowsTotal(total);
        return new Parsed(cols, targetIdx, out);
    }

    record Result(int real, int imputed, LocalDateTime from, LocalDateTime to) {}

    Result store(Building b, Parsed in) {
        Duration step = Duration.ofMinutes(b.getStepMinutes());
        LocalDateTime first = in.rows().firstKey(), last = in.rows().lastKey();
        List<String> cols = in.columns();

        // causal context: last known value of every column before the file starts (if the building already has data)
        Map<String, Double> lastKnown = new HashMap<>();
        measurements.findFirstByBuildingIdAndTsLessThanOrderByTsDesc(b.getId(), first)
                .ifPresent(m -> lastKnown.putAll(readExtra(m.getExtra())));
        Set<LocalDateTime> existing = new HashSet<>(measurements.timestampsBetween(b.getId(), first, last));

        List<Measurement> toSave = new ArrayList<>();
        int real = 0, imputed = 0, gapRun = 0;
        String targetCol = cols.get(in.targetIdx());
        for (LocalDateTime t = first; !t.isAfter(last); t = t.plus(step)) {
            Double[] cells = in.rows().get(t);
            boolean isReal = cells != null && cells[in.targetIdx()] != null;
            if (isReal) gapRun = 0; else gapRun++;
            if (!isReal && gapRun > MAX_GAP_STEPS) continue;

            Map<String, Double> row = new LinkedHashMap<>();
            boolean complete = true;
            for (int i = 0; i < cols.size(); i++) {
                Double v = cells == null ? null : cells[i];
                if (v != null) lastKnown.put(cols.get(i), v);
                else v = lastKnown.get(cols.get(i));
                if (v == null) complete = false; else row.put(cols.get(i), v);
            }
            if (!complete || existing.contains(t)) continue;
            toSave.add(new Measurement(b.getId(), t, row.get(targetCol), !isReal, writeExtra(row)));
            if (isReal) real++; else imputed++;
        }
        measurements.saveAll(toSave);
        return new Result(real, imputed, first, last);
    }

    static String writeExtra(Map<String, Double> row) {
        try {
            return JSON.writeValueAsString(row);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static Map<String, Double> readExtra(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try {
            return JSON.readValue(json, new TypeReference<LinkedHashMap<String, Double>>() {});
        } catch (Exception e) {
            return Map.of();
        }
    }
}
