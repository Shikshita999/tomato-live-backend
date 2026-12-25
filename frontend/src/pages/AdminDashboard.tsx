import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Activity, AlertCircle, RefreshCw, ShieldCheck, Store, Truck, Users } from 'lucide-react';
import { api, ApiError } from '../api/client';
import { OrderStatusBadge } from '../components/StatusBadge';
import { useAuth } from '../context/AuthContext';
import { AdminOverview } from '../types';

export const AdminDashboard: React.FC = () => {
  const { token, role } = useAuth();
  const [overview, setOverview] = useState<AdminOverview | null>(null);
  const [audit, setAudit] = useState<Record<string, unknown> | null>(null);
  const [auditNote, setAuditNote] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const load = async () => {
    if (!token || role !== 'ADMIN') return;
    setLoading(true);
    setError(null);
    setAuditNote(null);
    try {
      const ov = await api.getAdminOverview(token);
      setOverview(ov);
    } catch (err) {
      setError(err instanceof ApiError ? `${err.code}: ${err.message}` : 'Failed to load admin overview.');
    } finally {
      setLoading(false);
    }

    try {
      const au = await api.getEvalAudit();
      setAudit(au);
    } catch {
      setAudit(null);
      setAuditNote('Evaluation audit endpoint (/api/eval/audit) is unavailable or restricted.');
    }
  };

  useEffect(() => {
    load();
  }, [token, role]);

  if (!token || role !== 'ADMIN') {
    return (
      <div className="container page-enter" style={{ padding: '48px 18px', maxWidth: 520 }}>
        <div className="card" style={{ textAlign: 'center', padding: 32 }}>
          <h1 style={{ fontSize: '1.3rem' }}>Admin Operations Dashboard</h1>
          <p style={{ color: 'var(--muted)' }}>ADMIN role is required to view platform-wide metrics and rider fleet telemetry.</p>
          <Link to="/auth" className="btn btn-primary" style={{ marginTop: 10 }}>Sign In as Admin</Link>
        </div>
      </div>
    );
  }

  return (
    <div className="container page-enter" style={{ padding: '26px 18px 54px' }}>
      <div className="section-header">
        <div>
          <h1 className="section-title">
            <Activity size={22} style={{ verticalAlign: 'middle', marginRight: 6, color: 'var(--tomato)' }} />
            Platform Operations &amp; Dispatch Monitor
          </h1>
          <p className="section-subtitle">
            Real-time metrics from <code>GET /api/admin/overview</code> and <code>GET /api/eval/audit</code>.
          </p>
        </div>
        <button type="button" className="btn btn-outline btn-sm" onClick={load} disabled={loading}>
          <RefreshCw size={14} /> Refresh Metrics
        </button>
      </div>

      {error && (
        <div className="alert-error" style={{ marginBottom: 16 }}>
          <AlertCircle size={17} /> <span>{error}</span>
        </div>
      )}

      {loading && !overview ? (
        <div className="grid grid-4">
          {[1, 2, 3, 4].map((n) => (
            <div key={n} className="skeleton" style={{ height: 92 }} />
          ))}
        </div>
      ) : overview && (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 18 }}>
          <div className="grid grid-4">
            <div className="card">
              <div style={{ fontSize: '0.78rem', color: 'var(--muted)', fontWeight: 700 }}>Users / Kitchens</div>
              <div style={{ fontSize: '1.45rem', fontWeight: 800, marginTop: 4 }}>
                {overview.total_users ?? overview.total_customers} / {overview.total_restaurants}
              </div>
            </div>
            <div className="card">
              <div style={{ fontSize: '0.78rem', color: 'var(--muted)', fontWeight: 700 }}>Total Orders</div>
              <div style={{ fontSize: '1.45rem', fontWeight: 800, marginTop: 4 }}>{overview.total_orders}</div>
            </div>
            <div className="card">
              <div style={{ fontSize: '0.78rem', color: 'var(--muted)', fontWeight: 700 }}>Online Riders</div>
              <div style={{ fontSize: '1.45rem', fontWeight: 800, color: 'var(--fresh)', marginTop: 4 }}>
                {overview.online_riders} / {overview.total_riders}
              </div>
            </div>
            <div className="card">
              <div style={{ fontSize: '0.78rem', color: 'var(--muted)', fontWeight: 700 }}>Gross Order Value</div>
              <div style={{ fontSize: '1.45rem', fontWeight: 800, color: 'var(--tomato)', marginTop: 4 }}>
                ₹{Number(overview.gross_order_value).toFixed(0)}
              </div>
            </div>
          </div>

          <div className="grid grid-2" style={{ alignItems: 'start' }}>
            <div className="card">
              <h2 style={{ margin: '0 0 12px', fontSize: '1.08rem', fontWeight: 800 }}>
                Order Breakdown (Queue Depth: {overview.dispatch_queue_depth})
              </h2>
              <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                {Object.entries(overview.order_status_breakdown).length === 0 ? (
                  <div style={{ color: 'var(--muted)' }}>No orders in system yet.</div>
                ) : (
                  Object.entries(overview.order_status_breakdown).map(([status, count]) => (
                    <div key={status} style={{ display: 'flex', justifyContent: 'space-between', padding: '9px 12px', background: 'var(--cream)', borderRadius: 8 }}>
                      <strong>{status}</strong>
                      <span className="badge badge-neutral">{count}</span>
                    </div>
                  ))
                )}
              </div>

              {audit ? (
                <div style={{ marginTop: 14, padding: 12, borderRadius: 10, background: 'var(--fresh-soft)', border: '1px solid #bbf7d0' }}>
                  <div style={{ display: 'flex', alignItems: 'center', gap: 7, fontWeight: 800, color: 'var(--fresh)', marginBottom: 4 }}>
                    <ShieldCheck size={16} /> Database Invariant Audit
                  </div>
                  <div style={{ fontSize: '0.82rem' }}>
                    Duplicate Order Assignments: <strong>{String(audit.duplicate_order_assignments ?? 0)}</strong> · Capacity Violations:{' '}
                    <strong>{String(audit.capacity_violations ?? 0)}</strong>
                  </div>
                </div>
              ) : auditNote ? (
                <div className="alert-info" style={{ marginTop: 14 }}>{auditNote}</div>
              ) : null}
            </div>

            <div className="card">
              <h2 style={{ margin: '0 0 12px', fontSize: '1.08rem', fontWeight: 800 }}>
                <Truck size={16} style={{ verticalAlign: 'middle', marginRight: 6, color: 'var(--fresh)' }} />
                Rider Fleet Status ({overview.riders.length})
              </h2>
              <div style={{ display: 'flex', flexDirection: 'column', gap: 8, maxHeight: 280, overflowY: 'auto' }}>
                {overview.riders.length === 0 ? (
                  <div style={{ color: 'var(--muted)' }}>No riders registered yet.</div>
                ) : (
                  overview.riders.map((r) => (
                    <div key={r.id} style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: '9px 12px', background: 'var(--cream)', borderRadius: 8 }}>
                      <div>
                        <div style={{ fontWeight: 700 }}>{r.name}</div>
                        <div style={{ fontSize: '0.78rem', color: 'var(--muted)' }}>
                          <code>{r.id}</code> · Load: {r.activeOrdersCount}/{r.capacity}
                        </div>
                      </div>
                      <span className={`badge ${r.status === 'ONLINE' ? 'badge-green' : 'badge-neutral'}`}>
                        {r.status}
                      </span>
                    </div>
                  ))
                )}
              </div>
            </div>
          </div>

          <div className="grid grid-2" style={{ alignItems: 'start' }}>
            <div className="card">
              <h2 style={{ margin: '0 0 12px', fontSize: '1.08rem', fontWeight: 800 }}>
                <Store size={16} style={{ verticalAlign: 'middle', marginRight: 6, color: 'var(--tomato)' }} />
                Partner Restaurants ({overview.restaurants?.length ?? overview.total_restaurants})
              </h2>
              <div style={{ display: 'flex', flexDirection: 'column', gap: 8, maxHeight: 260, overflowY: 'auto' }}>
                {(overview.restaurants || []).length === 0 ? (
                  <div style={{ color: 'var(--muted)' }}>No restaurants registered yet.</div>
                ) : (
                  (overview.restaurants || []).map((rest) => (
                    <div key={rest.id} style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: '8px 11px', background: 'var(--cream)', borderRadius: 8 }}>
                      <div>
                        <div style={{ fontWeight: 700 }}>{rest.name}</div>
                        <div style={{ fontSize: '0.76rem', color: 'var(--muted)' }}>
                          <code>{rest.id}</code> · {rest.cuisine || 'Multi-Cuisine'} · Prep {rest.avgPrepMinutes}m
                        </div>
                      </div>
                      <span className={`badge ${rest.demoData ? 'badge-neutral' : 'badge-green'}`}>
                        {rest.demoData ? 'Demo' : 'Active'}
                      </span>
                    </div>
                  ))
                )}
              </div>
            </div>

            <div className="card">
              <h2 style={{ margin: '0 0 12px', fontSize: '1.08rem', fontWeight: 800 }}>
                <Users size={16} style={{ verticalAlign: 'middle', marginRight: 6, color: 'var(--tomato)' }} />
                Registered Users ({overview.users?.length ?? 0})
              </h2>
              <div style={{ display: 'flex', flexDirection: 'column', gap: 8, maxHeight: 260, overflowY: 'auto' }}>
                {(overview.users || []).length === 0 ? (
                  <div style={{ color: 'var(--muted)' }}>No users registered yet.</div>
                ) : (
                  (overview.users || []).map((u) => (
                    <div key={u.id} style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: '8px 11px', background: 'var(--cream)', borderRadius: 8 }}>
                      <div>
                        <div style={{ fontWeight: 700 }}>{u.username}</div>
                        <div style={{ fontSize: '0.75rem', color: 'var(--muted)' }}>
                          Actor: <code>{u.actorId}</code>
                        </div>
                      </div>
                      <span className="badge badge-neutral">{u.role}</span>
                    </div>
                  ))
                )}
              </div>
            </div>
          </div>

          <div className="card">
            <h2 style={{ margin: '0 0 12px', fontSize: '1.08rem', fontWeight: 800 }}>
              Recent Platform Orders ({overview.recent_orders?.length ?? 0})
            </h2>
            {(overview.recent_orders || []).length === 0 ? (
              <div style={{ color: 'var(--muted)' }}>No orders created yet.</div>
            ) : (
              <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                {(overview.recent_orders || []).map((ord) => (
                  <div key={ord.id} style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 8, padding: '9px 12px', background: 'var(--cream)', borderRadius: 8 }}>
                    <div>
                      <code>{ord.id}</code>
                      <span style={{ fontSize: '0.8rem', color: 'var(--muted)', marginLeft: 10 }}>
                        Customer: {ord.customerId} → Restaurant: {ord.restaurantId}
                        {ord.riderId ? ` · Rider: ${ord.riderId}` : ''}
                      </span>
                    </div>
                    <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                      <strong>₹{Number(ord.amount).toFixed(2)}</strong>
                      <OrderStatusBadge status={ord.status} />
                      <Link to={`/orders/${encodeURIComponent(ord.id)}/track`} className="btn btn-outline btn-sm">
                        Track
                      </Link>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
};
