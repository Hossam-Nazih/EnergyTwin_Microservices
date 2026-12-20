import { FormEvent, useCallback, useEffect, useState } from 'react';
import { Pencil, Plus, Trash2 } from 'lucide-react';
import { api, ApiError } from '../api/client';
import { useAuth } from '../context/AuthContext';
import type { AlertLevel, BuildingDto, ThresholdDto } from '../types';

export function ThresholdsPage() {
  const { user } = useAuth();
  const [thresholds, setThresholds] = useState<ThresholdDto[]>([]);
  const [buildings, setBuildings] = useState<BuildingDto[]>([]);
  const [filterBuilding, setFilterBuilding] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);

  const [editingId, setEditingId] = useState<number | null>(null);
  const [buildingId, setBuildingId] = useState('1');
  const [name, setName] = useState('');
  const [value, setValue] = useState('2.5');
  const [unit, setUnit] = useState('kW');
  const [level, setLevel] = useState<AlertLevel>('WARNING');
  const [active, setActive] = useState(true);

  const load = useCallback(async () => {
    setError(null);
    try {
      const [tList, bList] = await Promise.all([
        api.listThresholds(filterBuilding || undefined),
        api.listBuildings().catch(() => [] as BuildingDto[]),
      ]);
      setThresholds(tList);
      setBuildings(bList);
      if (bList.length > 0 && !editingId && !buildingId) {
        setBuildingId(String(bList[0].id));
      }
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load thresholds');
    }
  }, [filterBuilding, editingId, buildingId]);

  useEffect(() => {
    void load();
  }, [load]);

  function resetForm() {
    setEditingId(null);
    setName('');
    setValue('2.5');
    setUnit('kW');
    setLevel('WARNING');
    setActive(true);
  }

  function startEdit(t: ThresholdDto) {
    setEditingId(t.id);
    setBuildingId(t.buildingId);
    setName(t.name);
    setValue(String(t.value));
    setUnit(t.unit);
    setLevel(t.level);
    setActive(t.active);
    setError(null);
    setSuccess(null);
  }

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    setError(null);
    setSuccess(null);
    const payload = {
      buildingId: buildingId.trim(),
      name: name.trim(),
      value: Number(value),
      unit: unit.trim() || 'kW',
      level,
      active,
    };
    try {
      if (editingId != null) {
        await api.updateThreshold(editingId, payload);
        setSuccess(`Updated threshold #${editingId}`);
      } else {
        await api.createThreshold(payload);
        setSuccess('Threshold created');
      }
      resetForm();
      await load();
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not save threshold');
    }
  }

  async function handleDelete(id: number) {
    setError(null);
    setSuccess(null);
    try {
      await api.deleteThreshold(id);
      setSuccess(`Deleted threshold #${id}`);
      if (editingId === id) resetForm();
      await load();
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not delete threshold');
    }
  }

  return (
    <>
      <div className="card">
        <div className="card-header">
          <h2 className="card-title">{editingId ? `Edit Threshold #${editingId}` : 'Create Threshold'}</h2>
          {editingId && (
            <button className="btn btn-secondary btn-sm" onClick={resetForm}>
              Cancel Edit
            </button>
          )}
        </div>

        {error && (
          <div className="alert-banner alert-error" style={{ marginBottom: '1rem' }}>
            <span>{error}</span>
          </div>
        )}
        {success && (
          <div className="alert-banner alert-success" style={{ marginBottom: '1rem' }}>
            <span>{success}</span>
          </div>
        )}

        <form
          onSubmit={handleSubmit}
          style={{
            display: 'grid',
            gridTemplateColumns: 'repeat(auto-fit, minmax(150px, 1fr))',
            gap: '0.85rem',
            alignItems: 'end',
          }}
        >
          <div className="field">
            <label>Building ID</label>
            {buildings.length > 0 ? (
              <select className="select" value={buildingId} onChange={(e) => setBuildingId(e.target.value)}>
                {buildings.map((b) => (
                  <option key={b.id} value={String(b.id)}>
                    {b.id} — {b.code} ({b.name})
                  </option>
                ))}
              </select>
            ) : (
              <input className="input" required value={buildingId} onChange={(e) => setBuildingId(e.target.value)} />
            )}
          </div>

          <div className="field">
            <label>Name</label>
            <input
              className="input"
              required
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="Peak Load Limit"
            />
          </div>

          <div className="field">
            <label>Value</label>
            <input
              className="input"
              type="number"
              step="0.01"
              min="0.01"
              required
              value={value}
              onChange={(e) => setValue(e.target.value)}
            />
          </div>

          <div className="field">
            <label>Unit</label>
            <input className="input" required value={unit} onChange={(e) => setUnit(e.target.value)} />
          </div>

          <div className="field">
            <label>Level</label>
            <select className="select" value={level} onChange={(e) => setLevel(e.target.value as AlertLevel)}>
              <option value="WARNING">WARNING</option>
              <option value="CRITICAL">CRITICAL</option>
            </select>
          </div>

          <div className="field">
            <label>Active</label>
            <select
              className="select"
              value={active ? 'true' : 'false'}
              onChange={(e) => setActive(e.target.value === 'true')}
            >
              <option value="true">Active</option>
              <option value="false">Paused</option>
            </select>
          </div>

          <button type="submit" className="btn btn-primary">
            <Plus size={15} /> {editingId ? 'Save Changes' : 'Create'}
          </button>
        </form>
      </div>

      <div className="card">
        <div className="card-header">
          <h3 className="card-title">Configured Thresholds</h3>
          <div style={{ display: 'flex', gap: '0.6rem', alignItems: 'center' }}>
            <input
              className="input"
              style={{ width: 170 }}
              placeholder="Filter buildingId..."
              value={filterBuilding}
              onChange={(e) => setFilterBuilding(e.target.value)}
            />
          </div>
        </div>

        {thresholds.length === 0 ? (
          <div className="muted">No thresholds configured yet.</div>
        ) : (
          <div className="table-wrap">
            <table>
              <thead>
                <tr>
                  <th>ID</th>
                  <th>Building</th>
                  <th>Name</th>
                  <th>Limit</th>
                  <th>Level</th>
                  <th>Status</th>
                  <th>Owner</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {thresholds.map((t) => {
                  const isOwner = user?.id === t.createdBy;
                  return (
                    <tr key={t.id}>
                      <td>#{t.id}</td>
                      <td>{t.buildingId}</td>
                      <td>{t.name}</td>
                      <td><strong>{t.value}</strong> {t.unit}</td>
                      <td>
                        <span className={`badge ${t.level === 'CRITICAL' ? 'badge-danger' : 'badge-warning'}`}>
                          {t.level}
                        </span>
                      </td>
                      <td>
                        <span className={`badge ${t.active ? 'badge-success' : 'badge-neutral'}`}>
                          {t.active ? 'Active' : 'Inactive'}
                        </span>
                      </td>
                      <td className="muted">{isOwner ? 'You' : t.createdBy.slice(0, 8)}</td>
                      <td>
                        <div style={{ display: 'flex', gap: '0.45rem' }}>
                          <button
                            className="btn btn-secondary btn-sm"
                            title={isOwner ? 'Edit' : 'Only the creator can edit'}
                            onClick={() => startEdit(t)}
                          >
                            <Pencil size={13} /> Edit
                          </button>
                          <button
                            className="btn btn-danger btn-sm"
                            title={isOwner ? 'Delete' : 'Only the creator can delete'}
                            onClick={() => handleDelete(t.id)}
                          >
                            <Trash2 size={13} /> Delete
                          </button>
                        </div>
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </>
  );
}

