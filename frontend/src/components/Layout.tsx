import { useCallback, useState } from 'react';
import { NavLink, Outlet } from 'react-router-dom';
import {
  BellRing,
  LogOut,
  Wifi,
  WifiOff,
  Zap,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { useAlertSocket } from '../hooks/useAlertSocket';
import { useBuildings } from '../hooks/useBuildingName';
import type { AlertDto } from '../types';

export function Layout() {
  const { user, logout } = useAuth();
  const [toasts, setToasts] = useState<AlertDto[]>([]);

  const handleLiveAlert = useCallback((alert: AlertDto) => {
    setToasts((prev) => [alert, ...prev].slice(0, 4));
    window.dispatchEvent(new CustomEvent('energytwin:alert', { detail: alert }));
  }, []);

  const wsConnected = useAlertSocket(handleLiveAlert);
  const { nameOf } = useBuildings(toasts.length);

  return (
    <div className="app-shell">
      <aside className="rail">
        <div className="rail-logo" title="EnergyTwin Smart">
          <Zap size={20} />
        </div>
        <div className="rail-group">
          <NavLink to="/alerts" className="rail-btn" title="Alerts" aria-label="Alerts">
            <BellRing size={18} />
          </NavLink>
          <span
            className={`rail-btn ${wsConnected ? 'live' : ''}`}
            title={wsConnected ? 'Live alerts connected' : 'Live alerts offline'}
          >
            {wsConnected ? <Wifi size={18} /> : <WifiOff size={18} />}
          </span>
        </div>
        <button
          className="rail-btn rail-end"
          onClick={logout}
          title={`Sign out ${user?.username ?? ''}`}
          aria-label="Sign out"
        >
          <LogOut size={18} />
        </button>
      </aside>

      <div className="main-area">
        <header className="topbar">
          <nav className="tabs">
            {[
              ['/', 'Forecast'],
              ['/thresholds', 'Thresholds'],
              ['/alerts', 'Alerts'],
              ['/models', 'Models & accuracy'],
              ['/import', 'CSV import'],
            ].map(([to, label]) => (
              <NavLink key={to} to={to} end={to === '/'} className="tab">
                {label}
              </NavLink>
            ))}
          </nav>
          <div className="who">
            <strong>{user?.username}</strong>
            <span className="muted">{user?.roles.join(', ')}</span>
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
                <strong>{t.level} alert, {nameOf(t.buildingId)}</strong>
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

