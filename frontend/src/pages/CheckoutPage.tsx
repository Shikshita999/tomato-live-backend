import React, { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { AlertCircle, CreditCard, Info, ShieldCheck } from 'lucide-react';
import { api, ApiError } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useCart } from '../context/CartContext';
import { useLocationArea } from '../context/LocationContext';

export const CheckoutPage: React.FC = () => {
  const { token, role, actorId, profile } = useAuth();
  const { restaurant, items, subtotal, clearCart } = useCart();
  const { area } = useLocationArea();
  const navigate = useNavigate();

  const [customerIdInput, setCustomerIdInput] = useState(actorId || '');
  const [deliveryLat, setDeliveryLat] = useState(String(area.latitude));
  const [deliveryLon, setDeliveryLon] = useState(String(area.longitude));
  const [idempotencyKey] = useState(() => `web-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (profile?.latitude) setDeliveryLat(String(profile.latitude));
    else setDeliveryLat(String(area.latitude));
    if (profile?.longitude) setDeliveryLon(String(profile.longitude));
    else setDeliveryLon(String(area.longitude));
    if (actorId && role === 'CUSTOMER') setCustomerIdInput(actorId);
  }, [profile, actorId, role, area]);

  if (!token) {
    return (
      <div className="container page-enter" style={{ padding: '48px 18px', maxWidth: 520 }}>
        <div className="card" style={{ textAlign: 'center', padding: 32 }}>
          <h1 style={{ margin: '0 0 8px', fontSize: '1.3rem', fontWeight: 800 }}>Sign In Required</h1>
          <p style={{ color: 'var(--muted)', marginBottom: 18 }}>
            Please sign in as a Customer (or Admin) to place an idempotent order.
          </p>
          <Link to="/auth" className="btn btn-primary">
            Go to Sign In
          </Link>
        </div>
      </div>
    );
  }

  if (!restaurant || items.length === 0) {
    return (
      <div className="container page-enter" style={{ padding: '48px 18px', maxWidth: 520 }}>
        <div className="card" style={{ textAlign: 'center', padding: 32 }}>
          <h1 style={{ margin: '0 0 8px', fontSize: '1.3rem', fontWeight: 800 }}>Nothing to Checkout</h1>
          <p style={{ color: 'var(--muted)', marginBottom: 18 }}>
            Add items from a restaurant before checking out.
          </p>
          <Link to="/restaurants" className="btn btn-primary">
            Browse Restaurants
          </Link>
        </div>
      </div>
    );
  }

  const canOrder = role === 'CUSTOMER' || role === 'ADMIN';

  const handlePlaceOrder = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      const summary = items.map((ci) => `${ci.item.name} x${ci.quantity}`).join(', ');
      const created = await api.createOrder(
        {
          customer_id: customerIdInput.trim(),
          restaurant_id: restaurant.id,
          amount: Number(subtotal.toFixed(2)),
          delivery_latitude: Number(deliveryLat),
          delivery_longitude: Number(deliveryLon),
          items_summary: summary,
        },
        idempotencyKey,
        token
      );
      clearCart();
      navigate(`/orders/${encodeURIComponent(created.id)}/track`);
    } catch (err) {
      if (err instanceof ApiError) {
        setError(`${err.code}: ${err.message}`);
      } else {
        setError('Failed to submit order to backend.');
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="container page-enter" style={{ padding: '28px 18px 54px', maxWidth: 880 }}>
      <div className="section-header">
        <div>
          <h1 className="section-title">Checkout</h1>
          <p className="section-subtitle">
            Protected by <code>Idempotency-Key</code> deduplication on <code>POST /api/orders</code>.
          </p>
        </div>
      </div>

      {!canOrder && (
        <div className="alert-error" style={{ marginBottom: 16 }}>
          <AlertCircle size={17} />
          <span>
            You are signed in as <strong>{role}</strong>. Only CUSTOMER or ADMIN accounts can place orders.
          </span>
        </div>
      )}

      {error && (
        <div className="alert-error" style={{ marginBottom: 16 }}>
          <AlertCircle size={17} /> <span>{error}</span>
        </div>
      )}

      <div className="grid grid-2" style={{ alignItems: 'start' }}>
        <form className="card" onSubmit={handlePlaceOrder}>
          <h2 style={{ margin: '0 0 14px', fontSize: '1.08rem', fontWeight: 800 }}>Delivery Coordinates ({area.label})</h2>

          <div className="field">
            <label htmlFor="chk-cust">Customer ID</label>
            <input
              id="chk-cust"
              className="input"
              required
              value={customerIdInput}
              readOnly={role === 'CUSTOMER'}
              onChange={(e) => setCustomerIdInput(e.target.value)}
            />
          </div>

          <div className="grid grid-2" style={{ gap: 10 }}>
            <div className="field">
              <label htmlFor="chk-lat">Delivery Latitude</label>
              <input
                id="chk-lat"
                type="number"
                step="0.0001"
                required
                className="input"
                value={deliveryLat}
                onChange={(e) => setDeliveryLat(e.target.value)}
              />
            </div>
            <div className="field">
              <label htmlFor="chk-lon">Delivery Longitude</label>
              <input
                id="chk-lon"
                type="number"
                step="0.0001"
                required
                className="input"
                value={deliveryLon}
                onChange={(e) => setDeliveryLon(e.target.value)}
              />
            </div>
          </div>

          <div className="alert-info" style={{ marginBottom: 14 }}>
            <Info size={17} style={{ flexShrink: 0 }} />
            <span style={{ fontSize: '0.8rem' }}>
              Idempotency Key: <code>{idempotencyKey}</code>. Payment starts as <strong>PENDING</strong> and updates to <strong>PAID</strong> only after a valid HMAC-SHA256 webhook at <code>POST /api/payments/webhook</code>.
            </span>
          </div>

          <button
            type="submit"
            className="btn btn-primary"
            style={{ width: '100%' }}
            disabled={submitting || !canOrder}
          >
            <CreditCard size={16} /> {submitting ? 'Placing Order...' : `Place Order (₹${subtotal.toFixed(2)})`}
          </button>
        </form>

        <div className="card">
          <h2 style={{ margin: '0 0 12px', fontSize: '1.08rem', fontWeight: 800 }}>
            {restaurant.name}
          </h2>
          {items.map(({ item, quantity }) => (
            <div
              key={item.id}
              style={{ display: 'flex', justifyContent: 'space-between', marginBottom: 8, fontSize: '0.88rem' }}
            >
              <span>
                {item.name} × {quantity}
              </span>
              <strong>₹{(item.price * quantity).toFixed(2)}</strong>
            </div>
          ))}
          <div
            style={{
              display: 'flex',
              justifyContent: 'space-between',
              paddingTop: 12,
              marginTop: 12,
              borderTop: '1px solid var(--border)',
              fontWeight: 800,
              fontSize: '1.04rem',
            }}
          >
            <span>Order Total</span>
            <span>₹{subtotal.toFixed(2)}</span>
          </div>

          <div style={{ display: 'flex', alignItems: 'center', gap: 7, marginTop: 14, fontSize: '0.8rem', color: 'var(--fresh)' }}>
            <ShieldCheck size={15} />
            <span>Validated on backend with Pessimistic Locking &amp; State Machine checks.</span>
          </div>
        </div>
      </div>
    </div>
  );
};
