import { FormEvent, useEffect, useState } from 'react';
import { UploadCloud } from 'lucide-react';
import { api, ApiError } from '../api/client';
import type { BuildingDto, ImportJobDto, QualityReportDto } from '../types';
import { useAuth } from '../context/AuthContext';
import { TYPES, TypeCode, typeLabel } from '../buildingTypes';

export function ImportPage() {
  const [buildings, setBuildings] = useState<BuildingDto[]>([]);
  const [buildingId, setBuildingId] = useState<number | null>(null);
  const [file, setFile] = useState<File | null>(null);
  const [job, setJob] = useState<ImportJobDto | null>(null);
  const [quality, setQuality] = useState<QualityReportDto | null>(null);
  const [uploading, setUploading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [name, setName] = useState('');
  const [type, setType] = useState<TypeCode>('B');
  const [unit, setUnit] = useState('kW');
  const { user } = useAuth();
  const isAdmin = user?.roles.includes('ADMIN') ?? false;

  useEffect(() => {
    void api.listBuildings().then((list) => {
      setBuildings(list);
      // admins start on "new building", other users on the first one
      if (!isAdmin && list.length > 0) setBuildingId(list[0].id);
    }).catch(() => {});
  }, [isAdmin]);

  useEffect(() => {
    if (buildingId == null) {
      setQuality(null);
      return;
    }
    void api.buildingQuality(buildingId).then(setQuality).catch(() => setQuality(null));
  }, [buildingId]);

  useEffect(() => {
    if (!job || job.status === 'DONE' || job.status === 'FAILED') return;
    const timer = setInterval(() => {
      void api.importJob(job.jobId).then((updated) => {
        setJob(updated);
        if (updated.status === 'DONE' && buildingId != null) {
          void api.buildingQuality(buildingId).then(setQuality).catch(() => {});
        }
      }).catch(() => {});
    }, 600);
    return () => clearInterval(timer);
  }, [job, buildingId]);

  const labelOf = (id: number | null) => {
    const b = buildings.find((x) => x.id === id);
    return b ? `${b.name} (${typeLabel(b.code)})` : 'the new building';
  };

  function pickBuilding(id: number | null) {
    setBuildingId(id);
    const b = buildings.find((x) => x.id === id);
    setUnit(b ? b.unit : TYPES[type].unit);
  }

  // look at the file before creating anything, so a bad file leaves no empty building behind
  async function checkFile(f: File, code: TypeCode, isNew: boolean) {
    const lines = (await f.text()).split(/\r?\n/).filter((l) => l.trim());
    const header = (lines[0] ?? '').replace(/"/g, '').split(/[,;]/).map((h) => h.trim());
    if (header[0]?.toLowerCase() !== 'timestamp' || header.length < 2) {
      return 'The first line must be: timestamp,value';
    }
    const missing = TYPES[code].columns.filter((c) => !header.includes(c));
    if (missing.length > 0) return `A Household file also needs these columns: ${missing.join(', ')}`;
    if (isNew && lines.length - 1 < TYPES[code].minRows) {
      return `The file has ${lines.length - 1} readings, ${TYPES[code].label} needs at least ${TYPES[code].minRows} (one week)`;
    }
    return null;
  }

  async function handleUpload(e: FormEvent) {
    e.preventDefault();
    if (!file) return;
    const isNew = buildingId == null;
    const existing = buildings.find((b) => b.id === buildingId);
    const code = (existing ? existing.code : type) as TypeCode;
    setError(null);
    setJob(null);
    if (isNew && buildings.some((b) => b.name.toLowerCase() === name.trim().toLowerCase())) {
      setError('You already have a building with this name');
      return;
    }
    setUploading(true);
    try {
      const problem = await checkFile(file, code, isNew);
      if (problem) {
        setError(problem);
        return;
      }
      let id = buildingId;
      if (id == null) {
        const created = await api.createBuilding({
          code,
          name: name.trim(),
          timezone: 'UTC',
          stepMinutes: TYPES[code].step,
          unit: TYPES[code].unit,
        });
        setBuildings((prev) => [...prev, created]);
        setBuildingId(created.id);
        id = created.id;
      }
      setJob(await api.importCsv(id, file, unit));
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Upload failed');
    } finally {
      setUploading(false);
    }
  }

  return (
    <div className="grid-2">
      <div className="card">
        <div className="card-header">
          <h2 className="card-title">CSV Meter Data Import</h2>
        </div>

        {error && (
          <div className="alert-banner alert-error" style={{ marginBottom: '1rem' }}>
            <span>{error}</span>
          </div>
        )}

        <form onSubmit={handleUpload} style={{ display: 'flex', flexDirection: 'column', gap: '0.9rem' }}>
          <div className="field">
            <label>Building</label>
            <select
              className="select"
              value={buildingId ?? ''}
              onChange={(e) => pickBuilding(e.target.value ? Number(e.target.value) : null)}
            >
              {isAdmin && <option value="">New building</option>}
              {buildings.map((b) => (
                <option key={b.id} value={b.id}>
                  {b.name} ({typeLabel(b.code)})
                </option>
              ))}
            </select>
          </div>

          {buildingId == null && (
            <>
              <div className="field">
                <label>Building name</label>
                <input className="input" required maxLength={80} value={name} onChange={(e) => setName(e.target.value)} />
              </div>
              <div className="field">
                <label>Type of data</label>
                <select
                  className="select"
                  value={type}
                  onChange={(e) => {
                    const code = e.target.value as TypeCode;
                    setType(code);
                    setUnit(TYPES[code].unit);
                  }}
                >
                  <option value="B">Household (one reading every hour)</option>
                  <option value="A">Appliances (one reading every 10 minutes)</option>
                </select>
              </div>
            </>
          )}

          <div className="field">
            <label>Unit used in the file</label>
            <select className="select" value={unit} onChange={(e) => setUnit(e.target.value)}>
              <option value="kW">kW</option>
              <option value="Wh">Wh</option>
            </select>
          </div>

          <div className="field">
            <label>CSV File (e.g. sample_B_14d.csv)</label>
            <input
              type="file"
              accept=".csv,text/csv"
              className="input"
              required
              onChange={(e) => setFile(e.target.files?.[0] ?? null)}
            />
          </div>

          <button type="submit" className="btn btn-primary" disabled={(buildingId == null && !name.trim()) || !file || uploading}>
            <UploadCloud size={16} /> {uploading ? 'Uploading...' : buildingId == null ? 'Create building and import' : `Import into ${labelOf(buildingId)}`}
          </button>
        </form>

        {job && (
          <div className="card" style={{ marginTop: '1.25rem', background: 'var(--bg)' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.6rem' }}>
              <strong>{job.filename} for {labelOf(job.buildingId)}</strong>
              <span
                className={`badge ${
                  job.status === 'DONE'
                    ? 'badge-success'
                    : job.status === 'FAILED'
                      ? 'badge-danger'
                      : 'badge-info'
                }`}
              >
                {job.status}
              </span>
            </div>
            <div className="muted" style={{ display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', gap: '0.5rem' }}>
              <div>Total: <strong>{job.rowsTotal}</strong></div>
              <div>Imported: <strong>{job.rowsImported}</strong></div>
              <div>Imputed: <strong>{job.rowsImputed}</strong></div>
            </div>
            {job.error && (
              <div className="alert-banner alert-error" style={{ marginTop: '0.75rem' }}>
                <span>{job.error}</span>
              </div>
            )}
          </div>
        )}
      </div>

      <div className="card">
        <div className="card-header">
          <h3 className="card-title">{buildingId == null ? 'Data' : `Data of ${labelOf(buildingId)}`}</h3>
        </div>
        {!quality ? (
          <div className="muted">Select a building to inspect observation quality metrics.</div>
        ) : (
          <div className="grid-2">
            <div className="card" style={{ background: 'var(--bg)' }}>
              <div className="muted">Observations</div>
              <div className="stat-value">{quality.observations}</div>
            </div>
            <div className="card" style={{ background: 'var(--bg)' }}>
              <div className="muted">Imputed Points</div>
              <div className="stat-value">
                {quality.imputed} ({(quality.imputedRatio * 100).toFixed(1)}%)
              </div>
            </div>
            <div className="card" style={{ background: 'var(--bg)' }}>
              <div className="muted">First Timestamp</div>
              <div style={{ marginTop: '0.4rem', fontWeight: 600 }}>
                {quality.firstTs ? quality.firstTs.replace('T', ' ') : '-'}
              </div>
            </div>
            <div className="card" style={{ background: 'var(--bg)' }}>
              <div className="muted">Last Timestamp</div>
              <div style={{ marginTop: '0.4rem', fontWeight: 600 }}>
                {quality.lastTs ? quality.lastTs.replace('T', ' ') : '-'}
              </div>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}

