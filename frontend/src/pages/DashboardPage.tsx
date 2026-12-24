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
import { BellRing, CheckCircle2, Gauge, Play, Plus, TrendingUp } from 'lucide-react';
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
  const [range, setRange] = useState(100);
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
  const visibleData = chartData.slice(-(range + (latestForecast ? 1 : 0)));
  const peak = visibleData.reduce<number | null>(
    (max, p) => (p.actual != null && (max == null || p.actual > max) ? p.actual : max),
    null,
  );
  const unit = currentBuilding?.unit ?? '';

  return (
    <>
      <div className="page-head">
        <div>
          <h1>Energy forecast</h1>
          <p className="muted">
            {currentBuilding
              ? `${currentBuilding.name}, one reading every ${currentBuilding.stepMinutes} min, in ${unit}`
              : 'No building selected'}
          </p>
        </div>
        <div className="controls">
          <select
            className="select"
            aria-label="Building"
            value={selectedId ?? ''}
            onChange={(e) => setSelectedId(e.target.value ? Number(e.target.value) : null)}
          >
            {buildings.length === 0 && <option value="">No buildings yet</option>}
            {buildings.map((b) => (
              <option key={b.id} value={b.id}>
                #{b.id} {b.code} ({b.name})
              </option>
            ))}
          </select>
          {isAdmin && (
            <button className="btn btn-secondary" onClick={() => setShowNewBuilding((v) => !v)}>
              <Plus size={14} /> Add building
            </button>
          )}
          <select className="select" aria-label="Model" value={model} onChange={(e) => setModel(e.target.value)}>
            <option value="tft">TFT (Temporal Fusion Transformer)</option>
            <option value="wavenet">WaveNet</option>
            <option value="bilstm_attention">BiLSTM + Attention</option>
            <option value="bigru_attention">BiGRU + Attention</option>
            <option value="lstm">LSTM</option>
            <option value="gru">GRU</option>
          </select>
          <button className="btn btn-primary" disabled={selectedId == null || forecasting} onClick={handleRunForecast}>
            <Play size={15} /> {forecasting ? 'Forecasting...' : 'Run forecast'}
          </button>
        </div>
      </div>

        {showNewBuilding && (
          <form
            className="card"
            onSubmit={handleCreateBuilding}
            style={{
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

      {error && (
        <div className="alert-banner alert-error">
          <span>{error}</span>
          <button className="btn btn-secondary btn-sm" onClick={() => setError(null)}>Dismiss</button>
        </div>
      )}

      <div className="grid-3">
        <div className="card kpi">
          <div className="kpi-head"><span className="kpi-icon"><TrendingUp size={18} /></span>Next forecast</div>
          <div className="stat-value">
            {latestForecast ? `${latestForecast.predictedValue.toFixed(3)} ${latestForecast.unit}` : '—'}
          </div>
          <div className="muted">
            {latestForecast ? `${latestForecast.model} for ${latestForecast.predictionFor.replace('T', ' ')}` : 'Run a forecast'}
          </div>
        </div>
        <div className="card kpi">
          <div className="kpi-head"><span className="kpi-icon"><Gauge size={18} /></span>90% range</div>
          <div className="stat-value">
            {latestForecast
              ? `${latestForecast.intervalLow.toFixed(3)} to ${latestForecast.intervalHigh.toFixed(3)}`
              : '—'}
          </div>
          <div className="muted">
            {latestForecast?.latencyMs != null ? `Answered in ${latestForecast.latencyMs.toFixed(1)} ms` : '—'}
          </div>
        </div>
        <div className="card kpi">
          <div className="kpi-head"><span className="kpi-icon"><BellRing size={18} /></span>Open alerts</div>
          <div className="stat-value">{openAlerts.length}</div>
          <div className="muted">{openAlerts.length > 0 ? 'Waiting for you' : 'Nothing to do'}</div>
        </div>
      </div>

      <div className="forecast-row">
        <section className="chart-panel">
          <div className="card-header">
            <h3>Forecast vs actual</h3>
            <div className="ranges">
              {[24, 48, 100].map((n) => (
                <button key={n} className={`pill ${range === n ? 'on' : ''}`} onClick={() => setRange(n)}>
                  Last {n}
                </button>
              ))}
            </div>
          </div>
          <div className="chart-body">
            <div className="chart-box">
              {visibleData.length === 0 ? (
                <div className="chart-empty">No data for this building. Import a file on the CSV import tab.</div>
              ) : (
                <ResponsiveContainer>
                  <ComposedChart data={visibleData}>
                    <CartesianGrid vertical={false} strokeDasharray="2 4" stroke="#44444a" />
                    <XAxis dataKey="label" tick={{ fill: '#b4b4bb', fontSize: 11 }} minTickGap={32} axisLine={false} tickLine={false} />
                    <YAxis tick={{ fill: '#b4b4bb', fontSize: 11 }} axisLine={false} tickLine={false} />
                    <Tooltip contentStyle={{ background: '#ffffff', border: 0, borderRadius: 10, color: '#1c1c1f' }} />
                    <Area type="monotone" dataKey="intervalBand" fill="rgba(232, 112, 82, 0.35)" stroke="none" name="90% range" />
                    <Line type="monotone" dataKey="actual" stroke="#ffffff" strokeWidth={2} dot={false} name="Actual" />
                    <Line type="monotone" dataKey="predicted" stroke="#e87052" strokeWidth={3} dot={{ r: 6, fill: '#e87052' }} name="Forecast" />
                  </ComposedChart>
                </ResponsiveContainer>
              )}
            </div>
            <div className="peak">
              <span>Peak shown</span>
              <strong>{peak != null ? peak.toFixed(3) : '—'}</strong> {unit}
            </div>
          </div>
        </section>

        <section className="card">
          <div className="card-header">
            <h3 className="card-title">Open alerts</h3>
          </div>
          {openAlerts.length === 0 ? (
            <div className="muted">No open alerts for this building.</div>
          ) : (
            <ul className="alert-list">
              {openAlerts.map((a) => (
                <li key={a.id}>
                  <div className="alert-line">
                    <span className={`badge ${a.level === 'CRITICAL' ? 'badge-danger' : 'badge-warning'}`}>{a.level}</span>
                    <span className="muted">#{a.id}</span>
                  </div>
                  <div>
                    Predicted <strong>{a.predictedValue.toFixed(3)}</strong>, limit {a.thresholdValue.toFixed(3)}
                  </div>
                  <div className="muted">For {a.predictionFor.replace('T', ' ')}</div>
                  <button className="btn btn-secondary btn-sm" onClick={() => handleAck(a.id)}>
                    <CheckCircle2 size={14} /> Acknowledge
                  </button>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>
    </>
  );
}
