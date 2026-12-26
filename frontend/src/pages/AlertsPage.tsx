import { useCallback, useEffect, useState } from 'react';
import { CheckCircle2, RefreshCw } from 'lucide-react';
import { api, ApiError } from '../api/client';
import { useBuildings } from '../hooks/useBuildingName';
import type { AlertDto, AlertStatus, PageResponse } from '../types';

export function AlertsPage() {
  const [buildingId, setBuildingId] = useState('');
  const [status, setStatus] = useState<AlertStatus | ''>('');
  const [page, setPage] = useState(0);
  const [data, setData] = useState<PageResponse<AlertDto> | null>(null);
  const [error, setError] = useState<string | null>(null);
  const { buildings, nameOf } = useBuildings();

  const load = useCallback(async () => {
    setError(null);
    try {
      const res = await api.listAlerts({
        buildingId: buildingId.trim() || undefined,
        status,
        page,
        size: 15,
      });
      setData(res);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load alerts');
    }
  }, [buildingId, status, page]);

  useEffect(() => {
    void load();
  }, [load]);

  useEffect(() => {
    const onLiveAlert = () => {
      void load();
    };
    window.addEventListener('energytwin:alert', onLiveAlert);
    return () => window.removeEventListener('energytwin:alert', onLiveAlert);
  }, [load]);

  async function handleAck(id: number) {
    setError(null);
    try {
      await api.acknowledgeAlert(id);
      await load();
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not acknowledge alert');
    }
  }

  return (
    <div className="card">
      <div className="card-header">
        <h2 className="card-title">Alerts History</h2>
        <div style={{ display: 'flex', gap: '0.6rem', flexWrap: 'wrap', alignItems: 'center' }}>
          <select
            className="select"
            aria-label="Building"
            style={{ width: 190 }}
            value={buildingId}
            onChange={(e) => {
              setPage(0);
              setBuildingId(e.target.value);
            }}
          >
            <option value="">All buildings</option>
            {buildings.map((b) => (
              <option key={b.id} value={String(b.id)}>
                {b.name}
              </option>
            ))}
          </select>
          <select
            className="select"
            style={{ width: 160 }}
            value={status}
            onChange={(e) => {
              setPage(0);
              setStatus(e.target.value as AlertStatus | '');
            }}
          >
            <option value="">All statuses</option>
            <option value="OPEN">OPEN</option>
            <option value="ACKNOWLEDGED">ACKNOWLEDGED</option>
            <option value="CLOSED">CLOSED</option>
          </select>
          <button className="btn btn-secondary btn-sm" onClick={load}>
            <RefreshCw size={14} /> Refresh
          </button>
        </div>
      </div>

      {error && (
        <div className="alert-banner alert-error" style={{ marginBottom: '1rem' }}>
          <span>{error}</span>
        </div>
      )}

      {!data || data.content.length === 0 ? (
        <div className="muted">No alerts match the current filter.</div>
      ) : (
        <>
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>ID</th>
                  <th>Building</th>
                  <th>Level</th>
                  <th>Status</th>
                  <th>Predicted</th>
                  <th>Threshold</th>
                  <th>Prediction For</th>
                  <th>Raised At</th>
                  <th>Ack By</th>
                  <th>Action</th>
                </tr>
              </thead>
              <tbody>
                {data.content.map((a) => (
                  <tr key={a.id}>
                    <td>#{a.id}</td>
                    <td>{nameOf(a.buildingId)}</td>
                    <td>
                      <span className={`badge ${a.level === 'CRITICAL' ? 'badge-danger' : 'badge-warning'}`}>
                        {a.level}
                      </span>
                    </td>
                    <td>
                      <span
                        className={`badge ${
                          a.status === 'OPEN'
                            ? 'badge-danger'
                            : a.status === 'ACKNOWLEDGED'
                              ? 'badge-info'
                              : 'badge-neutral'
                        }`}
                      >
                        {a.status}
                      </span>
                    </td>
                    <td>{a.predictedValue.toFixed(3)}</td>
                    <td>{a.thresholdValue.toFixed(3)}</td>
                    <td>{a.predictionFor.replace('T', ' ')}</td>
                    <td>{a.raisedAt.replace('T', ' ').slice(0, 19)}</td>
                    <td className="muted">{a.ackBy ? a.ackBy.slice(0, 8) : '-'}</td>
                    <td>
                      {a.status === 'OPEN' ? (
                        <button className="btn btn-primary btn-sm" onClick={() => handleAck(a.id)}>
                          <CheckCircle2 size={13} /> Acknowledge
                        </button>
                      ) : (
                        <span className="muted">-</span>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginTop: '1rem' }}>
            <span className="muted">
              Page {data.number + 1} of {Math.max(data.totalPages, 1)} ({data.totalElements} alerts)
            </span>
            <div style={{ display: 'flex', gap: '0.5rem' }}>
              <button
                className="btn btn-secondary btn-sm"
                disabled={page === 0}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
              >
                Previous
              </button>
              <button
                className="btn btn-secondary btn-sm"
                disabled={page + 1 >= data.totalPages}
                onClick={() => setPage((p) => p + 1)}
              >
                Next
              </button>
            </div>
          </div>
        </>
      )}
    </div>
  );
}
