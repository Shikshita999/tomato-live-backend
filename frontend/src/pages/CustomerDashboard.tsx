import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { AlertCircle, ArrowRight, ClipboardList, ShoppingBag, Store } from 'lucide-react';
import { api, ApiError } from '../api/client';
import { OrderStatusBadge, PaymentStatusBadge } from '../components/StatusBadge';
import { useAuth } from '../context/AuthContext';
import { useCart } from '../context/CartContext';
import { Order } from '../types';

export const CustomerDashboard: React.FC = () => {
  const { token, role, profile } = useAuth();
  const { totalItems, subtotal } = useCart();
  const [orders, setOrders] = useState<Order[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!token) return;
    setLoading(true);
    api
      .listOrders(token)
      .then(setOrders)
      .catch((err) => setError(err instanceof ApiError ? err.message : 'Unable to fetch orders.'))
      .finally(() => setLoading(false));
  }, [token]);

  if (!token) {
    return (
      <div className="container page-enter" style={{ padding: '48px 18px', maxWidth: 500 }}>
        <div className="card" style={{ textAlign: 'center', padding: 32 }}>
          <h1 style={{ fontSize: '1.3rem' }}>Customer Dashboard</h1>
          <Link to="/auth" className="btn btn-primary" style={{ marginTop: 10 }}>Sign In</Link>
        </div>
      </div>
    );
  }

  const activeOrders = orders.filter((o) => !['DELIVERED', 'CANCELLED'].includes(o.status));
  const deliveredCount = orders.filter((o) => o.status === 'DELIVERED').length;

  return (
    <div className="container page-enter" style={{ padding: '26px 18px 54px' }}>
      <div className="section-header">
        <div>
          <h1 className="section-title">Welcome, {profile?.name || 'Customer'}</h1>
          <p className="section-subtitle">
            Role: <span className="badge badge-red">{role}</span> · Track active deliveries and view past orders.
          </p>
        </div>
        <Link to="/restaurants" className="btn btn-primary btn-sm">
          <Store size={15} /> Order Food
        </Link>
      </div>

      {error && (
        <div className="alert-error" style={{ marginBottom: 16 }}>
          <AlertCircle size={17} /> <span>{error}</span>
        </div>
      )}

      <div className="grid grid-3" style={{ marginBottom: 18 }}>
        <div className="card">
          <div style={{ fontSize: '0.8rem', color: 'var(--muted)', fontWeight: 700 }}>Active Orders</div>
          <div style={{ fontSize: '1.65rem', fontWeight: 800, color: 'var(--tomato)', marginTop: 4 }}>
            {activeOrders.length}
          </div>
        </div>
        <div className="card">
          <div style={{ fontSize: '0.8rem', color: 'var(--muted)', fontWeight: 700 }}>Delivered Orders</div>
          <div style={{ fontSize: '1.65rem', fontWeight: 800, color: 'var(--fresh)', marginTop: 4 }}>
            {deliveredCount}
          </div>
        </div>
        <div className="card">
          <div style={{ fontSize: '0.8rem', color: 'var(--muted)', fontWeight: 700 }}>Current Cart</div>
          <div style={{ fontSize: '1.2rem', fontWeight: 800, marginTop: 4 }}>
            {totalItems} items · ₹{subtotal.toFixed(0)}
          </div>
          <Link to="/cart" style={{ fontSize: '0.8rem', fontWeight: 700, color: 'var(--tomato)', display: 'inline-flex', alignItems: 'center', gap: 4, marginTop: 4 }}>
            <ShoppingBag size={13} /> Open Cart
          </Link>
        </div>
      </div>

      <div className="card">
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12 }}>
          <h2 style={{ margin: 0, fontSize: '1.08rem', fontWeight: 800 }}>Recent &amp; Active Orders</h2>
          <Link to="/orders" className="btn btn-outline btn-sm">
            <ClipboardList size={14} /> View All
          </Link>
        </div>

        {loading ? (
          <div className="skeleton" style={{ height: 96 }} />
        ) : orders.length === 0 ? (
          <div style={{ padding: 24, textAlign: 'center', color: 'var(--muted)' }}>
            No orders placed yet. Browse restaurants to place your first order!
          </div>
        ) : (
          <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
            {orders.slice(0, 6).map((order) => (
              <div
                key={order.id}
                style={{
                  display: 'flex',
                  justifyContent: 'space-between',
                  alignItems: 'center',
                  flexWrap: 'wrap',
                  gap: 10,
                  padding: 12,
                  borderRadius: 10,
                  background: 'var(--cream)',
                  border: '1px solid var(--border)',
                }}
              >
                <div>
                  <div style={{ fontWeight: 700 }}>{order.items_summary || order.id}</div>
                  <div style={{ fontSize: '0.78rem', color: 'var(--muted)', marginTop: 2 }}>
                    <code>{order.id}</code> · ₹{Number(order.amount).toFixed(2)}
                  </div>
                </div>
                <div style={{ display: 'flex', alignItems: 'center', gap: 7 }}>
                  <OrderStatusBadge status={order.status} />
                  <PaymentStatusBadge status={order.payment_status} />
                  <Link to={`/orders/${encodeURIComponent(order.id)}/track`} className="btn btn-primary btn-sm">
                    Track <ArrowRight size={13} />
                  </Link>
                </div>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
};
