import { FormEvent, useEffect, useState } from 'react';
import { UploadCloud } from 'lucide-react';
import { api, ApiError } from '../api/client';
import type { BuildingDto, ImportJobDto, QualityReportDto } from '../types';

export function ImportPage() {
  const [buildings, setBuildings] = useState<BuildingDto[]>([]);
  const [buildingId, setBuildingId] = useState<number | null>(null);
  const [file, setFile] = useState<File | null>(null);
  const [job, setJob] = useState<ImportJobDto | null>(null);
  const [quality, setQuality] = useState<QualityReportDto | null>(null);
  const [uploading, setUploading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    void api.listBuildings().then((list) => {
      setBuildings(list);
      if (list.length > 0) setBuildingId(list[0].id);
    }).catch(() => {});
  }, []);

  useEffect(() => {
    if (buildingId == null) return;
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

  async function handleUpload(e: FormEvent) {
    e.preventDefault();
    if (buildingId == null || !file) return;
    setError(null);
    setUploading(true);
    try {
      const started = await api.importCsv(buildingId, file);
      setJob(started);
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
              onChange={(e) => setBuildingId(e.target.value ? Number(e.target.value) : null)}
            >
              {buildings.length === 0 && <option value="">No buildings found</option>}
              {buildings.map((b) => (
                <option key={b.id} value={b.id}>
                  #{b.id} — {b.code} ({b.name})
                </option>
              ))}
            </select>
          </div>

          <div className="field">
            <label>CSV File (e.g. sample_B_72h.csv)</label>
            <input
              type="file"
              accept=".csv,text/csv"
              className="input"
              required
              onChange={(e) => setFile(e.target.files?.[0] ?? null)}
            />
          </div>

          <button type="submit" className="btn btn-primary" disabled={buildingId == null || !file || uploading}>
            <UploadCloud size={16} /> {uploading ? 'Uploading...' : 'Import CSV'}
          </button>
        </form>

        {job && (
          <div className="card" style={{ marginTop: '1.25rem', background: 'var(--bg)' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.6rem' }}>
              <strong>Job {job.jobId.slice(0, 8)}...</strong>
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
          <h3 className="card-title">Building Data Quality</h3>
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
                {quality.firstTs ? quality.firstTs.replace('T', ' ') : '—'}
              </div>
            </div>
            <div className="card" style={{ background: 'var(--bg)' }}>
              <div className="muted">Last Timestamp</div>
              <div style={{ marginTop: '0.4rem', fontWeight: 600 }}>
                {quality.lastTs ? quality.lastTs.replace('T', ' ') : '—'}
              </div>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}

