import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { AlertCircle, ArrowRight, ClipboardList, RefreshCw } from 'lucide-react';
import { api, ApiError } from '../api/client';
import { OrderStatusBadge, PaymentStatusBadge } from '../components/StatusBadge';
import { useAuth } from '../context/AuthContext';
import { Order } from '../types';

export const OrderHistoryPage: React.FC = () => {
  const { token, role } = useAuth();
  const [orders, setOrders] = useState<Order[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const load = async () => {
    if (!token) return;
    setLoading(true);
    setError(null);
    try {
      const list = await api.listOrders(token);
      setOrders(list);
    } catch (err) {
      setError(err instanceof ApiError ? `${err.code}: ${err.message}` : 'Failed to load orders.');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    load();
  }, [token]);

  if (!token) {
    return (
      <div className="container page-enter" style={{ padding: '60px 20px', maxWidth: 520 }}>
        <div className="card" style={{ textAlign: 'center', padding: 40 }}>
          <h1 style={{ margin: '0 0 10px' }}>Order History</h1>
          <p style={{ color: 'var(--muted)', marginBottom: 20 }}>Please sign in to view your orders.</p>
          <Link to="/auth" className="btn btn-primary">Sign In</Link>
        </div>
      </div>
    );
  }

  return (
    <div className="container page-enter" style={{ padding: '26px 18px 54px' }}>
      <div className="section-header">
        <div>
          <h1 className="section-title">Order History</h1>
          <p className="section-subtitle">
            Showing orders scoped to your authenticated <strong>{role}</strong> account.
          </p>
        </div>
        <button type="button" className="btn btn-outline btn-sm" onClick={load}>
          <RefreshCw size={14} /> Refresh
        </button>
      </div>

      {error && (
        <div className="alert-error" style={{ marginBottom: 16 }}>
          <AlertCircle size={17} /> <span>{error}</span>
        </div>
      )}

      {loading ? (
        <div className="grid grid-2">
          {[1, 2].map((n) => (
            <div key={n} className="skeleton" style={{ height: 140 }} />
          ))}
        </div>
      ) : orders.length === 0 ? (
        <div className="card" style={{ padding: 44, textAlign: 'center' }}>
          <ClipboardList size={38} color="#e23744" style={{ marginBottom: 10 }} />
          <h2 style={{ margin: '0 0 8px' }}>No Orders Yet</h2>
          <p style={{ color: 'var(--muted)', marginBottom: 18 }}>
            Place your first order from the restaurant listing to see live tracking here.
          </p>
          <Link to="/restaurants" className="btn btn-primary">Browse Restaurants</Link>
        </div>
      ) : (
        <div className="grid grid-2">
          {orders.map((order) => (
            <div key={order.id} className="card card-hover" style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 8 }}>
                <code>{order.id}</code>
                <div style={{ display: 'flex', gap: 6 }}>
                  <OrderStatusBadge status={order.status} />
                  <PaymentStatusBadge status={order.payment_status} />
                </div>
              </div>

              <div style={{ fontWeight: 700 }}>{order.items_summary || 'Food Delivery Order'}</div>
              <div style={{ fontSize: '0.86rem', color: 'var(--muted)' }}>
                Restaurant: <code>{order.restaurant_id}</code> · Amount: <strong>₹{Number(order.amount).toFixed(2)}</strong>
              </div>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', paddingTop: 10, borderTop: '1px solid var(--border)' }}>
                <span style={{ fontSize: '0.8rem', color: 'var(--muted)' }}>
                  {new Date(order.created_at).toLocaleString()}
                </span>
                <Link to={`/orders/${encodeURIComponent(order.id)}/track`} className="btn btn-primary btn-sm">
                  Live Track <ArrowRight size={14} />
                </Link>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
};
