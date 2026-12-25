import React, { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import {
  AlertCircle,
  Bot,
  CheckCircle2,
  Clock,
  MapPin,
  Radio,
  RefreshCw,
  Send,
  XCircle,
} from 'lucide-react';
import { api, API_BASE, ApiError } from '../api/client';
import { OrderStatusBadge, PaymentStatusBadge } from '../components/StatusBadge';
import { useAuth } from '../context/AuthContext';
import { Order, OrderHistoryEntry, OrderStatus, SupportAskResponse, TrackingSnapshot } from '../types';

const PIPELINE: OrderStatus[] = ['PLACED', 'ACCEPTED', 'READY', 'PICKED_UP', 'DELIVERED'];

export const OrderTrackingPage: React.FC = () => {
  const { id } = useParams<{ id: string }>();
  const { token, role } = useAuth();

  const [order, setOrder] = useState<Order | null>(null);
  const [history, setHistory] = useState<OrderHistoryEntry[]>([]);
  const [snapshot, setSnapshot] = useState<TrackingSnapshot | null>(null);
  const [sseState, setSseState] = useState<'connecting' | 'connected' | 'disconnected'>('connecting');
  const [reconnectTick, setReconnectTick] = useState(0);
  const [error, setError] = useState<string | null>(null);
  const [actionMsg, setActionMsg] = useState<string | null>(null);

  const [question, setQuestion] = useState('Where is my order?');
  const [supportReply, setSupportReply] = useState<SupportAskResponse | null>(null);
  const [askingSupport, setAskingSupport] = useState(false);

  const loadOrderDetails = async () => {
    if (!id || !token) return;
    try {
      const [ord, hist, snap] = await Promise.all([
        api.getOrder(id, token),
        api.getOrderHistory(id, token),
        api.getTrackingSnapshot(id, token),
      ]);
      setOrder(ord);
      setHistory(hist);
      setSnapshot(snap);
    } catch (err) {
      setError(err instanceof ApiError ? `${err.code}: ${err.message}` : 'Failed to load order details.');
    }
  };

  useEffect(() => {
    loadOrderDetails();
  }, [id, token]);

  useEffect(() => {
    if (!id || !token) return;
    setSseState('connecting');
    const url = `${API_BASE}/api/orders/${encodeURIComponent(id)}/track?token=${encodeURIComponent(token)}`;
    const es = new EventSource(url);

    es.onopen = () => setSseState('connected');
    es.addEventListener('tracking', (event) => {
      try {
        const data: TrackingSnapshot = JSON.parse((event as MessageEvent).data);
        setSnapshot(data);
        setSseState('connected');
        setOrder((prev) => {
          if (prev && prev.status !== data.status) {
            api.getOrderHistory(id, token).then(setHistory).catch(() => {});
          }
          return prev
            ? {
                ...prev,
                status: data.status,
                payment_status: data.payment_status,
                rider_id: data.rider_id,
              }
            : prev;
        });
      } catch {
        // ignore malformed event
      }
    });
    es.onerror = () => {
      setSseState('disconnected');
    };

    return () => {
      es.close();
      setSseState('disconnected');
    };
  }, [id, token, reconnectTick]);

  const handleCancelOrder = async () => {
    if (!id || !token) return;
    setError(null);
    setActionMsg(null);
    try {
      const updated = await api.updateOrderStatus(id, 'CANCELLED', token, 'Cancelled from tracking view');
      setOrder(updated);
      setActionMsg('Order cancelled.');
      loadOrderDetails();
    } catch (err) {
      setError(err instanceof ApiError ? `${err.code}: ${err.message}` : 'Unable to cancel order.');
    }
  };

  const handleAskSupport = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!id || !token || !question.trim()) return;
    setAskingSupport(true);
    setError(null);
    try {
      const reply = await api.askSupport(id, question.trim(), token);
      setSupportReply(reply);
    } catch (err) {
      setError(err instanceof ApiError ? `${err.code}: ${err.message}` : 'AI Support request failed.');
    } finally {
      setAskingSupport(false);
    }
  };

  if (!token) {
    return (
      <div className="container page-enter" style={{ padding: '48px 18px', maxWidth: 520 }}>
        <div className="card" style={{ textAlign: 'center', padding: 32 }}>
          <h1 style={{ margin: '0 0 8px', fontSize: '1.3rem', fontWeight: 800 }}>Sign In to Track Order</h1>
          <Link to="/auth" className="btn btn-primary" style={{ marginTop: 12 }}>
            Sign In
          </Link>
        </div>
      </div>
    );
  }

  const currentStatus = snapshot?.status || order?.status;
  const activeStepIndex = currentStatus ? PIPELINE.indexOf(currentStatus) : -1;
  const canCancel =
    (role === 'CUSTOMER' || role === 'RESTAURANT' || role === 'ADMIN') &&
    currentStatus &&
    ['PLACED', 'ACCEPTED', 'READY'].includes(currentStatus);

  return (
    <div className="container page-enter" style={{ padding: '26px 18px 54px' }}>
      <div className="section-header">
        <div>
          <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
            <h1 className="section-title">Live Order Tracking</h1>
            <span
              className={`badge ${
                sseState === 'connected'
                  ? 'badge-green'
                  : sseState === 'connecting'
                    ? 'badge-amber'
                    : 'badge-red'
              }`}
            >
              <Radio size={12} />{' '}
              {sseState === 'connected'
                ? 'SSE Connected'
                : sseState === 'connecting'
                  ? 'Connecting SSE...'
                  : 'SSE Disconnected'}
            </span>
          </div>
          <p className="section-subtitle">
            Order ID: <code>{id}</code>
          </p>
        </div>
        <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
          {sseState === 'disconnected' && (
            <button
              type="button"
              className="btn btn-fresh btn-sm"
              onClick={() => setReconnectTick((t) => t + 1)}
            >
              <RefreshCw size={14} /> Reconnect SSE
            </button>
          )}
          <button type="button" className="btn btn-outline btn-sm" onClick={loadOrderDetails}>
            <RefreshCw size={14} /> Refresh
          </button>
          {canCancel && (
            <button type="button" className="btn btn-outline btn-sm" onClick={handleCancelOrder}>
              <XCircle size={14} /> Cancel Order
            </button>
          )}
          <Link to="/orders" className="btn btn-outline btn-sm">
            All Orders
          </Link>
        </div>
      </div>

      {error && (
        <div className="alert-error" style={{ marginBottom: 16 }}>
          <AlertCircle size={17} /> <span>{error}</span>
        </div>
      )}
      {actionMsg && (
        <div className="alert-success" style={{ marginBottom: 16 }}>
          <CheckCircle2 size={17} /> <span>{actionMsg}</span>
        </div>
      )}

      {/* Progress Stepper */}
      {currentStatus && (
        <div className="card" style={{ marginBottom: 18 }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 10, marginBottom: 14 }}>
            <div style={{ display: 'flex', gap: 8, alignItems: 'center' }}>
              <OrderStatusBadge status={currentStatus} />
              <PaymentStatusBadge status={snapshot?.payment_status || order?.payment_status || 'PENDING'} />
            </div>
            <div style={{ display: 'flex', alignItems: 'center', gap: 6, fontWeight: 700, fontSize: '0.88rem', color: 'var(--fresh)' }}>
              <Clock size={15} />
              <span>
                {snapshot?.eta_minutes !== null && snapshot?.eta_minutes !== undefined
                  ? `ETA: ${snapshot.eta_minutes} min — ${snapshot.eta_note}`
                  : snapshot?.eta_note || 'Calculating ETA...'}
              </span>
            </div>
          </div>

          {currentStatus === 'CANCELLED' ? (
            <div className="alert-error">
              <XCircle size={17} />
              <span>Order was cancelled{order?.cancel_reason ? `: ${order.cancel_reason}` : '.'}</span>
            </div>
          ) : (
            <div className="pipeline-steps">
              {PIPELINE.map((step, idx) => {
                const completed = activeStepIndex >= idx;
                return (
                  <div
                    key={step}
                    style={{
                      padding: 10,
                      borderRadius: 10,
                      border: `1px solid ${completed ? 'var(--fresh)' : 'var(--border)'}`,
                      background: completed ? 'var(--fresh-soft)' : 'var(--cream)',
                      textAlign: 'center',
                    }}
                  >
                    <div style={{ fontSize: '0.75rem', fontWeight: 800, color: completed ? 'var(--fresh)' : 'var(--muted)' }}>
                      {step.replace('_', ' ')}
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      )}

      <div className="grid grid-2" style={{ alignItems: 'start' }}>
        {/* Live Rider Telemetry & Order Info */}
        <div className="card" style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
          <h2 style={{ margin: 0, fontSize: '1.08rem', fontWeight: 800 }}>Rider Location &amp; Order Details</h2>

          <div
            style={{
              padding: 13,
              borderRadius: 10,
              background: 'var(--cream)',
              border: '1px solid var(--border)',
            }}
          >
            <div style={{ display: 'flex', alignItems: 'center', gap: 7, fontWeight: 700, marginBottom: 4 }}>
              <MapPin size={16} color="#e23744" />
              <span>
                {snapshot?.rider_id
                  ? `Assigned Rider: ${snapshot.rider_id}`
                  : 'Awaiting Rider Assignment'}
              </span>
            </div>
            {snapshot?.rider_latitude != null && snapshot?.rider_longitude != null ? (
              <div style={{ fontSize: '0.86rem', color: 'var(--ink)' }}>
                Real GPS Coordinates:{' '}
                <code>
                  {snapshot.rider_latitude.toFixed(5)}, {snapshot.rider_longitude.toFixed(5)}
                </code>
                <div style={{ fontSize: '0.76rem', color: 'var(--muted)', marginTop: 4 }}>
                  Last SSE ping: {new Date(snapshot.timestamp).toLocaleTimeString()}
                </div>
              </div>
            ) : (
              <div style={{ fontSize: '0.83rem', color: 'var(--muted)' }}>
                No rider GPS ping received yet. Coordinates appear only when a rider posts real location updates.
              </div>
            )}
          </div>

          {order && (
            <div style={{ fontSize: '0.86rem', display: 'flex', flexDirection: 'column', gap: 6 }}>
              <div>
                <strong>Restaurant:</strong> <code>{order.restaurant_id}</code>
              </div>
              <div>
                <strong>Items:</strong> {order.items_summary || 'Standard meal order'}
              </div>
              <div>
                <strong>Total Amount:</strong> ₹{Number(order.amount).toFixed(2)}
              </div>
              <div>
                <strong>Delivery Dropoff:</strong>{' '}
                <code>
                  {order.delivery_latitude.toFixed(4)}, {order.delivery_longitude.toFixed(4)}
                </code>
              </div>
            </div>
          )}

          <div>
            <h3 style={{ margin: '6px 0 8px', fontSize: '0.92rem', fontWeight: 800 }}>Status Timeline</h3>
            {history.length === 0 ? (
              <div style={{ fontSize: '0.82rem', color: 'var(--muted)' }}>No transitions recorded yet.</div>
            ) : (
              <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
                {history.map((h) => (
                  <div
                    key={h.id}
                    style={{
                      display: 'flex',
                      justifyContent: 'space-between',
                      fontSize: '0.8rem',
                      padding: '7px 10px',
                      borderRadius: 8,
                      background: 'var(--cream)',
                    }}
                  >
                    <span>
                      <strong>{h.toStatus}</strong> ({h.changedBy})
                    </span>
                    <span style={{ color: 'var(--muted)' }}>
                      {new Date(h.changedAt).toLocaleTimeString()}
                    </span>
                  </div>
                ))}
              </div>
            )}
          </div>
        </div>

        {/* Grounded AI Support Assistant */}
        <div className="card">
          <div style={{ display: 'flex', alignItems: 'center', gap: 8, marginBottom: 10 }}>
            <Bot size={19} color="#e23744" />
            <h2 style={{ margin: 0, fontSize: '1.08rem', fontWeight: 800 }}>Tomato Live AI Support</h2>
          </div>
          <p style={{ margin: '0 0 12px', fontSize: '0.84rem', color: 'var(--muted)' }}>
            Grounded responses from live database &amp; GEO state via <code>POST /api/support/ask</code>.
          </p>

          <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap', marginBottom: 10 }}>
            {['Where is my order?', 'Why is my order late?'].map((preset) => (
              <button
                key={preset}
                type="button"
                className="btn btn-outline btn-sm"
                onClick={() => setQuestion(preset)}
              >
                {preset}
              </button>
            ))}
          </div>

          <form onSubmit={handleAskSupport} style={{ display: 'flex', gap: 8, marginBottom: 14 }}>
            <input
              className="input"
              value={question}
              onChange={(e) => setQuestion(e.target.value)}
              placeholder="Ask about status or delay..."
            />
            <button type="submit" className="btn btn-primary" disabled={askingSupport}>
              <Send size={14} />
            </button>
          </form>

          {supportReply && (
            <div
              style={{
                padding: 14,
                borderRadius: 10,
                background: 'var(--tomato-soft)',
                border: '1px solid #fecdd3',
              }}
            >
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 6 }}>
                <span className="badge badge-red">Reason: {supportReply.delay_reason}</span>
                {supportReply.eta_minutes !== null && (
                  <span className="badge badge-green">ETA: {supportReply.eta_minutes} min</span>
                )}
              </div>
              <p style={{ margin: 0, fontSize: '0.86rem', lineHeight: 1.5 }}>{supportReply.answer}</p>
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
