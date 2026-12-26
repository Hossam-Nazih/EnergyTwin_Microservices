import { FormEvent, useCallback, useEffect, useState } from 'react';
import { GitCompare } from 'lucide-react';
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { api, ApiError } from '../api/client';
import { typeLabel } from '../buildingTypes';
import type { AccuracyDto, BuildingDto, ComparisonDto } from '../types';

const MODELS = ['tft', 'wavenet', 'bilstm_attention', 'bigru_attention', 'gru', 'lstm'];

export function ModelsPage() {
  const [buildings, setBuildings] = useState<BuildingDto[]>([]);
  const [buildingId, setBuildingId] = useState<number | null>(null);
  const [modelA, setModelA] = useState('tft');
  const [modelB, setModelB] = useState('bigru_attention');
  const [windowSize, setWindowSize] = useState(100);

  const [comparison, setComparison] = useState<ComparisonDto | null>(null);
  const [accuracy, setAccuracy] = useState<AccuracyDto | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    void api.listBuildings().then((list) => {
      setBuildings(list);
      if (list.length > 0) setBuildingId(list[0].id);
    }).catch(() => {});
  }, []);

  const loadAccuracy = useCallback(async (id: number, win: number) => {
    try {
      const acc = await api.accuracy(id, win);
      setAccuracy(acc);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load accuracy');
    }
  }, []);

  useEffect(() => {
    if (buildingId != null) {
      void loadAccuracy(buildingId, windowSize);
    }
  }, [buildingId, windowSize, loadAccuracy]);

  async function handleCompare(e: FormEvent) {
    e.preventDefault();
    if (buildingId == null) return;
    setError(null);
    setLoading(true);
    try {
      const res = await api.compareModels(buildingId, modelA, modelB);
      setComparison(res);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Model comparison failed');
    } finally {
      setLoading(false);
    }
  }

  const byModelData = accuracy
    ? Object.entries(accuracy.byModel).map(([model, stats]) => ({
        model,
        mae: Number(stats.mae.toFixed(4)),
        n: stats.n,
      }))
    : [];

  return (
    <>
      <div className="card">
        <div className="card-header">
          <h2 className="card-title">Model Comparison</h2>
          <select
            className="select"
            style={{ width: 'auto', minWidth: 220 }}
            value={buildingId ?? ''}
            onChange={(e) => setBuildingId(e.target.value ? Number(e.target.value) : null)}
          >
            {buildings.length === 0 && <option value="">No buildings available</option>}
            {buildings.map((b) => (
              <option key={b.id} value={b.id}>
                {b.name} ({typeLabel(b.code)})
              </option>
            ))}
          </select>
        </div>

        {error && (
          <div className="alert-banner alert-error" style={{ marginBottom: '1rem' }}>
            <span>{error}</span>
          </div>
        )}

        <form
          onSubmit={handleCompare}
          style={{
            display: 'grid',
            gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))',
            gap: '0.85rem',
            alignItems: 'end',
          }}
        >
          <div className="field">
            <label>Model A</label>
            <select className="select" value={modelA} onChange={(e) => setModelA(e.target.value)}>
              {MODELS.map((m) => <option key={m} value={m}>{m}</option>)}
            </select>
          </div>
          <div className="field">
            <label>Model B</label>
            <select className="select" value={modelB} onChange={(e) => setModelB(e.target.value)}>
              {MODELS.map((m) => <option key={m} value={m}>{m}</option>)}
            </select>
          </div>
          <button type="submit" className="btn btn-primary" disabled={buildingId == null || loading}>
            <GitCompare size={15} /> {loading ? 'Comparing...' : 'Compare Models'}
          </button>
        </form>

        {comparison && (
          <div className="grid-3" style={{ marginTop: '1.25rem' }}>
            <div className="card" style={{ background: 'var(--bg)' }}>
              <div className="muted">Model A: {comparison.a.model}</div>
              <div className="stat-value">
                {comparison.a.predictedValue.toFixed(4)} {comparison.a.unit}
              </div>
              <div className="muted" style={{ fontSize: '0.8rem', marginTop: '0.25rem' }}>
                90% CI: {comparison.a.intervalLow.toFixed(3)} to {comparison.a.intervalHigh.toFixed(3)}
              </div>
            </div>
            <div className="card" style={{ background: 'var(--bg)' }}>
              <div className="muted">Model B: {comparison.b.model}</div>
              <div className="stat-value">
                {comparison.b.predictedValue.toFixed(4)} {comparison.b.unit}
              </div>
              <div className="muted" style={{ fontSize: '0.8rem', marginTop: '0.25rem' }}>
                90% CI: {comparison.b.intervalLow.toFixed(3)} to {comparison.b.intervalHigh.toFixed(3)}
              </div>
            </div>
            <div className="card" style={{ background: 'var(--bg)' }}>
              <div className="muted">Absolute Difference</div>
              <div className="stat-value" style={{ color: 'var(--info)' }}>
                {comparison.differenceAbs.toFixed(4)} {comparison.a.unit}
              </div>
              <div className="muted" style={{ fontSize: '0.8rem', marginTop: '0.25rem' }}>
                Target: {comparison.a.predictionFor.replace('T', ' ')}
              </div>
            </div>
          </div>
        )}
      </div>

      <div className="card">
        <div className="card-header">
          <h3 className="card-title">Archived Forecast Accuracy</h3>
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem' }}>
            <span className="muted">Window:</span>
            <select
              className="select"
              style={{ width: 'auto' }}
              value={windowSize}
              onChange={(e) => setWindowSize(Number(e.target.value))}
            >
              <option value={25}>Last 25</option>
              <option value={100}>Last 100</option>
              <option value={500}>Last 500</option>
            </select>
          </div>
        </div>

        <div className="grid-3" style={{ marginBottom: '1.25rem' }}>
          <div className="card" style={{ background: 'var(--bg)' }}>
            <div className="muted">Coverage of the 90% interval</div>
            <div className="stat-value">{accuracy && accuracy.n > 0 ? `${(accuracy.coverage * 100).toFixed(1)}%` : '-'}</div>
          </div>
          <div className="card" style={{ background: 'var(--bg)' }}>
            <div className="muted">Evaluated Forecasts</div>
            <div className="stat-value">{accuracy?.n ?? 0}</div>
          </div>
          <div className="card" style={{ background: 'var(--bg)' }}>
            <div className="muted">Overall MAE</div>
            <div className="stat-value">{accuracy ? accuracy.mae.toFixed(4) : '0.0000'}</div>
          </div>
          <div className="card" style={{ background: 'var(--bg)' }}>
            <div className="muted">Overall RMSE</div>
            <div className="stat-value">{accuracy ? accuracy.rmse.toFixed(4) : '0.0000'}</div>
          </div>
        </div>

        {byModelData.length === 0 ? (
          <div className="muted">
            No evaluated forecasts yet (accuracy is computed once actual observations arrive for archived predictions).
          </div>
        ) : (
          <div style={{ width: '100%', height: 260 }}>
            <ResponsiveContainer>
              <BarChart data={byModelData}>
                <CartesianGrid strokeDasharray="3 3" stroke="#e3e3e0" />
                <XAxis dataKey="model" tick={{ fill: '#6c6c72' }} />
                <YAxis tick={{ fill: '#6c6c72' }} />
                <Tooltip contentStyle={{ background: '#ffffff', border: '1px solid #e3e3e0', borderRadius: 8 }} />
                <Bar dataKey="mae" fill="#e87052" name="MAE" radius={[6, 6, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        )}
      </div>
    </>
  );
}

