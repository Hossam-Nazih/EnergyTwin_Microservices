import { useCallback, useState } from 'react';
import { NavLink, Outlet } from 'react-router-dom';
import {
  Activity,
  BellRing,
  Cpu,
  LayoutDashboard,
  LogOut,
  SlidersHorizontal,
  UploadCloud,
  Wifi,
  WifiOff,
  Zap,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { useAlertSocket } from '../hooks/useAlertSocket';
import type { AlertDto } from '../types';

export function Layout() {
  const { user, logout } = useAuth();
  const [toasts, setToasts] = useState<AlertDto[]>([]);

  const handleLiveAlert = useCallback((alert: AlertDto) => {
    setToasts((prev) => [alert, ...prev].slice(0, 4));
    window.dispatchEvent(new CustomEvent('energytwin:alert', { detail: alert }));
  }, []);

  const wsConnected = useAlertSocket(handleLiveAlert);

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <div className="brand">
          <div className="brand-icon">
            <Zap size={18} />
          </div>
          <div>
            <div>EnergyTwin</div>
            <div className="muted" style={{ fontSize: '0.72rem' }}>Smart Grid Console</div>
          </div>
        </div>

        <nav className="nav-links">
          <NavLink to="/" end className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
            <LayoutDashboard size={17} /> Dashboard
          </NavLink>
          <NavLink to="/thresholds" className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
            <SlidersHorizontal size={17} /> Thresholds
          </NavLink>
          <NavLink to="/alerts" className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
            <BellRing size={17} /> Alerts
          </NavLink>
          <NavLink to="/models" className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
            <Cpu size={17} /> Models &amp; Accuracy
          </NavLink>
          <NavLink to="/import" className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}>
            <UploadCloud size={17} /> CSV Import
          </NavLink>
        </nav>

        <div className="card" style={{ padding: '0.85rem' }}>
          <div style={{ fontSize: '0.86rem', fontWeight: 600 }}>{user?.username}</div>
          <div className="muted" style={{ fontSize: '0.75rem', marginBottom: '0.6rem' }}>
            {user?.roles.join(', ')}
          </div>
          <button className="btn btn-secondary btn-sm" style={{ width: '100%' }} onClick={logout}>
            <LogOut size={14} /> Sign out
          </button>
        </div>
      </aside>

      <div className="main-area">
        <header className="topbar">
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', fontSize: '0.9rem' }}>
            <Activity size={16} color="var(--accent)" />
            <span className="muted">API Gateway:</span>
            <code>http://localhost:8080</code>
          </div>
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.75rem' }}>
            <span className={`badge ${wsConnected ? 'badge-success' : 'badge-neutral'}`}>
              {wsConnected ? <Wifi size={12} /> : <WifiOff size={12} />}
              {wsConnected ? 'Alerts WS Live' : 'Alerts WS Offline'}
            </span>
          </div>
        </header>

        <main className="content">
          <Outlet />
        </main>
      </div>

      {toasts.length > 0 && (
        <div className="toast-stack">
          {toasts.map((t) => (
            <div key={`${t.id}-${t.raisedAt}`} className="toast">
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '0.25rem' }}>
                <strong>{t.level} Alert • Building {t.buildingId}</strong>
                <button
                  className="btn btn-secondary btn-sm"
                  onClick={() => setToasts((prev) => prev.filter((item) => item.id !== t.id))}
                >
                  ×
                </button>
              </div>
              <div className="muted">
                Predicted <strong>{t.predictedValue.toFixed(3)}</strong> exceeded{' '}
                <strong>{t.thresholdValue.toFixed(3)}</strong>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}

