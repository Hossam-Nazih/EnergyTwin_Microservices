package ma.emsi.energytwin.meter.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "import_job")
public class ImportJob {
    public enum Status { PENDING, RUNNING, DONE, FAILED }

    @Id
    private UUID id = UUID.randomUUID();
    @Column(name = "building_id", nullable = false)
    private Long buildingId;
    @Column(nullable = false, length = 200)
    private String filename;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Status status = Status.PENDING;
    @Column(name = "rows_total", nullable = false)
    private int rowsTotal;
    @Column(name = "rows_imported", nullable = false)
    private int rowsImported;
    @Column(name = "rows_imputed", nullable = false)
    private int rowsImputed;
    @Column(name = "error_message", length = 400)
    private String errorMessage;
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "event_from")
    private java.time.LocalDateTime eventFrom;

    @Column(name = "event_to")
    private java.time.LocalDateTime eventTo;

    public void eventPending(java.time.LocalDateTime from, java.time.LocalDateTime to) { this.eventFrom = from; this.eventTo = to; }
    public void eventSent() { this.eventFrom = null; this.eventTo = null; }
    public java.time.LocalDateTime getEventFrom() { return eventFrom; }
    public java.time.LocalDateTime getEventTo() { return eventTo; }

    protected ImportJob() {}

    public ImportJob(Long buildingId, String filename) {
        this.buildingId = buildingId;
        this.filename = filename;
    }

    public UUID getId() { return id; }
    public Long getBuildingId() { return buildingId; }
    public String getFilename() { return filename; }
    public Status getStatus() { return status; }
    public int getRowsTotal() { return rowsTotal; }
    public int getRowsImported() { return rowsImported; }
    public int getRowsImputed() { return rowsImputed; }
    public String getErrorMessage() { return errorMessage; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    public void setStatus(Status status) { this.status = status; }
    public void setRowsTotal(int v) { this.rowsTotal = v; }
    public void setRowsImported(int v) { this.rowsImported = v; }
    public void setRowsImputed(int v) { this.rowsImputed = v; }
    public void setErrorMessage(String m) { this.errorMessage = m == null ? null : m.substring(0, Math.min(400, m.length())); }
}
