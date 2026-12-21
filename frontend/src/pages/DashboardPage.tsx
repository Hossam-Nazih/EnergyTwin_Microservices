import { FormEvent, useCallback, useEffect, useMemo, useState } from 'react';
import {
  Area,
  CartesianGrid,
  ComposedChart,
  Line,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { AlertTriangle, CheckCircle2, Play, Plus } from 'lucide-react';
import { api, ApiError } from '../api/client';
import { useAuth } from '../context/AuthContext';
import type { AlertDto, BuildingDto, ObservationDto, PredictionDto } from '../types';

export function DashboardPage() {
  const { user } = useAuth();
  const isAdmin = user?.roles.includes('ADMIN') ?? false;

  const [buildings, setBuildings] = useState<BuildingDto[]>([]);
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [observations, setObservations] = useState<ObservationDto[]>([]);
  const [latestForecast, setLatestForecast] = useState<PredictionDto | null>(null);
  const [openAlerts, setOpenAlerts] = useState<AlertDto[]>([]);

  const [model, setModel] = useState('tft');
  const [forecasting, setForecasting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const [showNewBuilding, setShowNewBuilding] = useState(false);
  const [bCode, setBCode] = useState('');
  const [bName, setBName] = useState('');
  const [bStep, setBStep] = useState(60);
  const [bUnit, setBUnit] = useState('kW');

  const loadBuildings = useCallback(async () => {
    try {
      const list = await api.listBuildings();
      setBuildings(list);
      setSelectedId((prev) => (prev && list.some((b) => b.id === prev) ? prev : list[0]?.id ?? null));
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load buildings');
    }
  }, []);

  const loadBuildingData = useCallback(async (buildingId: number) => {
    setError(null);
    try {
      const [obsPage, predPage, alertsPage] = await Promise.all([
        api.observations(buildingId, 100, 0),
        api.listPredictions(buildingId, 0, 1),
        api.listAlerts({ buildingId: String(buildingId), status: 'OPEN', size: 20 }),
      ]);
      setObservations(obsPage.content);
      setLatestForecast(predPage.content[0] ?? null);
      setOpenAlerts(alertsPage.content);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load building telemetry');
    }
  }, []);

  useEffect(() => {
    void loadBuildings();
  }, [loadBuildings]);

  useEffect(() => {
    if (selectedId != null) {
      void loadBuildingData(selectedId);
    }
  }, [selectedId, loadBuildingData]);

  useEffect(() => {
    const onLiveAlert = (ev: Event) => {
      const alert = (ev as CustomEvent<AlertDto>).detail;
      if (selectedId != null && alert.buildingId === String(selectedId)) {
        setOpenAlerts((prev) => (prev.some((a) => a.id === alert.id) ? prev : [alert, ...prev]));
      }
    };
    window.addEventListener('energytwin:alert', onLiveAlert);
    return () => window.removeEventListener('energytwin:alert', onLiveAlert);
  }, [selectedId]);

  async function handleRunForecast() {
    if (selectedId == null) return;
    setError(null);
    setForecasting(true);
    try {
      const pred = await api.predict(selectedId, model);
      setLatestForecast(pred);
      setTimeout(() => {
        void api.listAlerts({ buildingId: String(selectedId), status: 'OPEN', size: 20 })
          .then((p) => setOpenAlerts(p.content))
          .catch(() => {});
      }, 600);
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Forecast failed');
    } finally {
      setForecasting(false);
    }
  }

  async function handleAck(alertId: number) {
    try {
      await api.acknowledgeAlert(alertId);
      setOpenAlerts((prev) => prev.filter((a) => a.id !== alertId));
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to acknowledge alert');
    }
  }

  async function handleCreateBuilding(e: FormEvent) {
    e.preventDefault();
    setError(null);
    try {
      const created = await api.createBuilding({
        code: bCode.trim(),
        name: bName.trim(),
        timezone: 'UTC',
        stepMinutes: bStep,
        unit: bUnit.trim() || 'kW',
      });
      setBuildings((prev) => [...prev, created]);
      setSelectedId(created.id);
      setShowNewBuilding(false);
      setBCode('');
      setBName('');
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not create building');
    }
  }

  const chartData = useMemo(() => {
    const sorted = [...observations].sort((a, b) => a.ts.localeCompare(b.ts));
    const points: Array<{
      label: string;
      actual?: number;
      predicted?: number;
      intervalBand?: [number, number];
    }> = sorted.map((o) => ({
      label: o.ts.slice(5, 16).replace('T', ' '),
      actual: o.value,
    }));

    if (latestForecast) {
      points.push({
        label: `${latestForecast.predictionFor.slice(5, 16).replace('T', ' ')} (Forecast)`,
        predicted: latestForecast.predictedValue,
        intervalBand: [latestForecast.intervalLow, latestForecast.intervalHigh],
      });
    }
    return points;
  }, [observations, latestForecast]);

  const currentBuilding = buildings.find((b) => b.id === selectedId) ?? null;

  return (
    <>
      <div className="card">
        <div className="card-header" style={{ marginBottom: 0 }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.85rem', flexWrap: 'wrap' }}>
            <h2 className="card-title" style={{ fontSize: '1.15rem' }}>Building Overview</h2>
            <select
              className="select"
              style={{ width: 'auto', minWidth: '220px' }}
              value={selectedId ?? ''}
              onChange={(e) => setSelectedId(e.target.value ? Number(e.target.value) : null)}
            >
              {buildings.length === 0 && <option value="">No buildings yet</option>}
              {buildings.map((b) => (
                <option key={b.id} value={b.id}>
                  #{b.id} — {b.code} ({b.name})
                </option>
              ))}
            </select>
            {isAdmin && (
              <button className="btn btn-secondary btn-sm" onClick={() => setShowNewBuilding((v) => !v)}>
                <Plus size={14} /> Add Building
              </button>
            )}
          </div>

          <div style={{ display: 'flex', alignItems: 'center', gap: '0.6rem' }}>
            <select
              className="select"
              style={{ width: 'auto' }}
              value={model}
              onChange={(e) => setModel(e.target.value)}
            >
              <option value="tft">TFT (Temporal Fusion Transformer)</option>
              <option value="wavenet">WaveNet</option>
              <option value="bilstm_attention">BiLSTM + Attention</option>
              <option value="bigru_attention">BiGRU + Attention</option>
              <option value="lstm">LSTM</option>
              <option value="gru">GRU</option>
            </select>
            <button
              className="btn btn-primary"
              disabled={selectedId == null || forecasting}
              onClick={handleRunForecast}
            >
              <Play size={15} /> {forecasting ? 'Forecasting...' : 'Run Forecast'}
            </button>
          </div>
        </div>

        {showNewBuilding && (
          <form
            onSubmit={handleCreateBuilding}
            style={{
              marginTop: '1rem',
              paddingTop: '1rem',
              borderTop: '1px solid var(--border)',
              display: 'grid',
              gridTemplateColumns: 'repeat(auto-fit, minmax(150px, 1fr))',
              gap: '0.75rem',
              alignItems: 'end',
            }}
          >
            <div className="field">
              <label>Code</label>
              <input className="input" required value={bCode} onChange={(e) => setBCode(e.target.value)} placeholder="B" />
            </div>
            <div className="field">
              <label>Name</label>
              <input className="input" required value={bName} onChange={(e) => setBName(e.target.value)} placeholder="Household" />
            </div>
            <div className="field">
              <label>Step (min)</label>
              <input className="input" type="number" min={1} max={1440} value={bStep} onChange={(e) => setBStep(Number(e.target.value))} />
            </div>
            <div className="field">
              <label>Unit</label>
              <input className="input" required value={bUnit} onChange={(e) => setBUnit(e.target.value)} placeholder="kW" />
            </div>
            <button type="submit" className="btn btn-primary">Create</button>
          </form>
        )}
      </div>

      {error && (
        <div className="alert-banner alert-error">
          <span>{error}</span>
          <button className="btn btn-secondary btn-sm" onClick={() => setError(null)}>Dismiss</button>
        </div>
      )}

      <div className="grid-4">
        <div className="card">
          <div className="muted">Loaded Observations</div>
          <div className="stat-value">{observations.length}</div>
        </div>
        <div className="card">
          <div className="muted">Latest Forecast</div>
          <div className="stat-value">
            {latestForecast ? `${latestForecast.predictedValue.toFixed(3)} ${latestForecast.unit}` : '—'}
          </div>
          <div className="muted" style={{ fontSize: '0.76rem' }}>
            {latestForecast ? `${latestForecast.model} • ${latestForecast.predictionFor.replace('T', ' ')}` : 'Run a forecast'}
          </div>
        </div>
        <div className="card">
          <div className="muted">90% Confidence Interval</div>
          <div className="stat-value" style={{ fontSize: '1.25rem' }}>
            {latestForecast
              ? `${latestForecast.intervalLow.toFixed(3)} – ${latestForecast.intervalHigh.toFixed(3)} ${latestForecast.unit}`
              : '—'}
          </div>
          <div className="muted" style={{ fontSize: '0.76rem' }}>
            {latestForecast?.latencyMs != null ? `Latency: ${latestForecast.latencyMs.toFixed(1)} ms` : '—'}
          </div>
        </div>
        <div className="card">
          <div className="muted">Open Alerts</div>
          <div className="stat-value" style={{ color: openAlerts.length > 0 ? 'var(--warning)' : 'var(--accent)' }}>
            {openAlerts.length}
          </div>
          <div className="muted" style={{ fontSize: '0.76rem' }}>
            {currentBuilding ? `${currentBuilding.name} (${currentBuilding.unit})` : 'No building selected'}
          </div>
        </div>
      </div>

      <div className="card">
        <div className="card-header">
          <h3 className="card-title">Consumption History &amp; Next-Step Forecast (90% Interval)</h3>
          <span className="muted">
            {currentBuilding ? `Step: ${currentBuilding.stepMinutes} min • Unit: ${currentBuilding.unit}` : ''}
          </span>
        </div>
        <div style={{ width: '100%', height: 340 }}>
          {chartData.length === 0 ? (
            <div className="muted" style={{ display: 'grid', placeItems: 'center', height: '100%' }}>
              No observations available for this building. Import a CSV from the CSV Import page.
            </div>
          ) : (
            <ResponsiveContainer>
              <ComposedChart data={chartData}>
                <CartesianGrid strokeDasharray="3 3" stroke="#263449" />
                <XAxis dataKey="label" tick={{ fill: '#94a3b8', fontSize: 11 }} minTickGap={24} />
                <YAxis tick={{ fill: '#94a3b8', fontSize: 11 }} />
                <Tooltip
                  contentStyle={{ background: '#0f172a', border: '1px solid #263449', borderRadius: 8 }}
                />
                <Area
                  type="monotone"
                  dataKey="intervalBand"
                  fill="rgba(56, 189, 248, 0.25)"
                  stroke="none"
                  name="90% Interval"
                />
                <Line
                  type="monotone"
                  dataKey="actual"
                  stroke="#10b981"
                  strokeWidth={2}
                  dot={false}
                  name="Actual"
                />
                <Line
                  type="monotone"
                  dataKey="predicted"
                  stroke="#f59e0b"
                  strokeWidth={3}
                  dot={{ r: 5, fill: '#f59e0b' }}
                  name="Forecast"
                />
              </ComposedChart>
            </ResponsiveContainer>
          )}
        </div>
      </div>

      <div className="card">
        <div className="card-header">
          <h3 className="card-title" style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
            <AlertTriangle size={17} color="var(--warning)" /> Open Alerts (Live)
          </h3>
        </div>
        {openAlerts.length === 0 ? (
          <div className="muted">No open alerts for this building.</div>
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>ID</th>
                  <th>Level</th>
                  <th>Predicted</th>
                  <th>Threshold</th>
                  <th>Forecast Time</th>
                  <th>Raised At</th>
                  <th>Action</th>
                </tr>
              </thead>
              <tbody>
                {openAlerts.map((a) => (
                  <tr key={a.id}>
                    <td>#{a.id}</td>
                    <td>
                      <span className={`badge ${a.level === 'CRITICAL' ? 'badge-danger' : 'badge-warning'}`}>
                        {a.level}
                      </span>
                    </td>
                    <td>{a.predictedValue.toFixed(3)}</td>
                    <td>{a.thresholdValue.toFixed(3)}</td>
                    <td>{a.predictionFor.replace('T', ' ')}</td>
                    <td>{a.raisedAt.replace('T', ' ').slice(0, 19)}</td>
                    <td>
                      <button className="btn btn-secondary btn-sm" onClick={() => handleAck(a.id)}>
                        <CheckCircle2 size={14} /> Acknowledge
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </>
  );
}

