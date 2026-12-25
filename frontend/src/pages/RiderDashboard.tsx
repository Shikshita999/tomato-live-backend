import React, { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { AlertCircle, CheckCircle2, Info, MapPin, Navigation, RefreshCw, Truck } from 'lucide-react';
import { api, ApiError } from '../api/client';
import { OrderStatusBadge } from '../components/StatusBadge';
import { useAuth } from '../context/AuthContext';
import { Order, OrderStatus, RiderOffer, RiderProfile } from '../types';

export const RiderDashboard: React.FC = () => {
  const { token, role, actorId } = useAuth();
  const [rider, setRider] = useState<RiderProfile | null>(null);
  const [offers, setOffers] = useState<RiderOffer[]>([]);
  const [orders, setOrders] = useState<Order[]>([]);
  const [lat, setLat] = useState('12.9722');
  const [lon, setLon] = useState('77.5952');
  const coordsRef = useRef({ lat: 12.9722, lon: 77.5952 });
  const [autoPing, setAutoPing] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);

  useEffect(() => {
    const parsedLat = Number(lat);
    const parsedLon = Number(lon);
    if (!Number.isNaN(parsedLat) && !Number.isNaN(parsedLon)) {
      coordsRef.current = { lat: parsedLat, lon: parsedLon };
    }
  }, [lat, lon]);

  const loadRiderState = async () => {
    if (!token || !actorId || role !== 'RIDER') return;
    try {
      const [profileRes, offersRes, ordersRes] = await Promise.all([
        api.getRiderProfile(actorId, token),
        api.getRiderOffers(actorId, token),
        api.listOrders(token),
      ]);
      setRider(profileRes);
      setOffers(offersRes.offers);
      setOrders(ordersRes);
      if (profileRes.latitude && profileRes.longitude) {
        setLat(String(profileRes.latitude));
        setLon(String(profileRes.longitude));
      }
    } catch (err) {
      setError(err instanceof ApiError ? `${err.code}: ${err.message}` : 'Failed to load rider state.');
    }
  };

  useEffect(() => {
    loadRiderState();
  }, [token, actorId, role]);

  useEffect(() => {
    if (!autoPing || !token || !actorId || role !== 'RIDER') return;
    const interval = setInterval(() => {
      const jitterLat = coordsRef.current.lat + (Math.random() - 0.5) * 0.0004;
      const jitterLon = coordsRef.current.lon + (Math.random() - 0.5) * 0.0004;
      api
        .updateRiderLocation(actorId, jitterLat, jitterLon, token)
        .then(() => {
          coordsRef.current = { lat: jitterLat, lon: jitterLon };
          setLat(jitterLat.toFixed(5));
          setLon(jitterLon.toFixed(5));
          loadRiderState();
        })
        .catch(() => {});
    }, 5000);
    return () => clearInterval(interval);
  }, [autoPing, token, actorId, role]);

  if (!token || (role !== 'RIDER' && role !== 'ADMIN')) {
    return (
      <div className="container page-enter" style={{ padding: '48px 18px', maxWidth: 520 }}>
        <div className="card" style={{ textAlign: 'center', padding: 32 }}>
          <h1 style={{ fontSize: '1.3rem' }}>Rider Dashboard</h1>
          <p style={{ color: 'var(--muted)' }}>Sign in with a RIDER account to receive dispatch offers and send GPS pings.</p>
          <Link to="/auth" className="btn btn-primary" style={{ marginTop: 10 }}>Sign In</Link>
        </div>
      </div>
    );
  }

  if (role === 'ADMIN') {
    return (
      <div className="container page-enter" style={{ padding: '36px 18px', maxWidth: 680 }}>
        <div className="card" style={{ padding: 28 }}>
          <div className="alert-info" style={{ marginBottom: 14 }}>
            <Info size={17} />
            <span>You are signed in as <strong>ADMIN</strong>. Rider offer acceptance and GPS pings belong to individual RIDER accounts.</span>
          </div>
          <Link to="/dashboard/admin" className="btn btn-primary btn-sm">Open Admin Fleet Monitor</Link>
        </div>
      </div>
    );
  }

  const sendLocationPing = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!actorId) return;
    setError(null);
    setSuccess(null);
    try {
      await api.updateRiderLocation(actorId, Number(lat), Number(lon), token);
      setSuccess('Location pinged; rider marked ONLINE in GEO store.');
      loadRiderState();
    } catch (err) {
      setError(err instanceof ApiError ? `${err.code}: ${err.message}` : 'Location ping failed.');
    }
  };

  const handleAccept = async (offerId: string) => {
    if (!actorId) return;
    setError(null);
    setSuccess(null);
    try {
      await api.acceptOffer(actorId, offerId, token);
      setSuccess(`Accepted offer ${offerId}! Order assigned to your route.`);
      loadRiderState();
    } catch (err) {
      setError(err instanceof ApiError ? `${err.code}: ${err.message}` : 'Failed to accept offer.');
    }
  };

  const handleReject = async (offerId: string) => {
    if (!actorId) return;
    setError(null);
    try {
      await api.rejectOffer(actorId, offerId, token);
      setSuccess(`Rejected offer ${offerId}; order re-queued for next rider.`);
      loadRiderState();
    } catch (err) {
      setError(err instanceof ApiError ? `${err.code}: ${err.message}` : 'Failed to reject offer.');
    }
  };

  const handleOrderStep = async (orderId: string, status: OrderStatus) => {
    setError(null);
    setSuccess(null);
    try {
      await api.updateOrderStatus(orderId, status, token);
      setSuccess(`Order ${orderId} updated to ${status}.`);
      loadRiderState();
    } catch (err) {
      setError(err instanceof ApiError ? `${err.code}: ${err.message}` : 'Status update failed.');
    }
  };

  return (
    <div className="container page-enter" style={{ padding: '26px 18px 54px' }}>
      <div className="section-header">
        <div>
          <h1 className="section-title">
            <Truck size={22} style={{ verticalAlign: 'middle', marginRight: 6, color: 'var(--fresh)' }} />
            Rider Dispatch Console
          </h1>
          <p className="section-subtitle">
            Rider ID: <code>{actorId}</code> · Status:{' '}
            <span className={`badge ${rider?.status === 'ONLINE' ? 'badge-green' : 'badge-amber'}`}>
              {rider?.status || 'UNKNOWN'}
            </span>{' '}
            · Capacity: <strong>{rider ? `${rider.activeOrdersCount}/${rider.capacity}` : '-'}</strong>
          </p>
        </div>
        <button type="button" className="btn btn-outline btn-sm" onClick={loadRiderState}>
          <RefreshCw size={14} /> Refresh Offers
        </button>
      </div>

      {error && (
        <div className="alert-error" style={{ marginBottom: 16 }}>
          <AlertCircle size={17} /> <span>{error}</span>
        </div>
      )}
      {success && (
        <div className="alert-success" style={{ marginBottom: 16 }}>
          <CheckCircle2 size={17} /> <span>{success}</span>
        </div>
      )}

      <div className="grid grid-2" style={{ alignItems: 'start' }}>
        <div className="card">
          <h2 style={{ margin: '0 0 8px', fontSize: '1.08rem', fontWeight: 800 }}>
            <MapPin size={16} color="#e23744" style={{ verticalAlign: 'middle', marginRight: 6 }} />
            5-Second GPS Heartbeat
          </h2>
          <p style={{ margin: '0 0 12px', fontSize: '0.82rem', color: 'var(--muted)' }}>
            Riders inactive for 60 seconds automatically transition to OFFLINE.
          </p>

          <form onSubmit={sendLocationPing}>
            <div className="grid grid-2" style={{ gap: 10 }}>
              <div className="field">
                <label htmlFor="rider-lat">Latitude</label>
                <input id="rider-lat" type="number" step="0.00001" className="input" value={lat} onChange={(e) => setLat(e.target.value)} />
              </div>
              <div className="field">
                <label htmlFor="rider-lon">Longitude</label>
                <input id="rider-lon" type="number" step="0.00001" className="input" value={lon} onChange={(e) => setLon(e.target.value)} />
              </div>
            </div>

            <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
              <button type="submit" className="btn btn-primary btn-sm">
                <Navigation size={14} /> {rider?.status === 'ONLINE' ? 'Send Location Ping' : 'Go Online (Send Ping)'}
              </button>
              <button
                type="button"
                className={`btn btn-sm ${autoPing ? 'btn-fresh' : 'btn-outline'}`}
                onClick={() => setAutoPing((p) => !p)}
              >
                {autoPing ? 'Auto-Ping ON (5s)' : 'Enable 5s Auto-Ping'}
              </button>
            </div>
          </form>

          <h3 style={{ margin: '18px 0 10px', fontSize: '0.98rem', fontWeight: 800 }}>
            Pending Delivery Offers ({offers.length})
          </h3>
          {offers.length === 0 ? (
            <div style={{ fontSize: '0.84rem', color: 'var(--muted)' }}>
              No pending 30-second offers right now.
            </div>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
              {offers.map((offer) => (
                <div key={offer.offer_id} style={{ padding: 12, borderRadius: 10, background: 'var(--amber-soft)', border: '1px solid #fde68a' }}>
                  <div style={{ fontWeight: 800 }}>Order: <code>{offer.order_id}</code></div>
                  <div style={{ fontSize: '0.78rem', color: 'var(--muted)', marginTop: 3 }}>
                    Distance: {offer.distance_km} km · Expires: {new Date(offer.expires_at).toLocaleTimeString()}
                  </div>
                  <div style={{ display: 'flex', gap: 8, marginTop: 8 }}>
                    <button type="button" className="btn btn-fresh btn-sm" onClick={() => handleAccept(offer.offer_id)}>
                      Accept Offer
                    </button>
                    <button type="button" className="btn btn-outline btn-sm" onClick={() => handleReject(offer.offer_id)}>
                      Reject
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>

        <div className="card">
          <h2 style={{ margin: '0 0 12px', fontSize: '1.08rem', fontWeight: 800 }}>Assigned Deliveries</h2>
          {orders.length === 0 ? (
            <div style={{ color: 'var(--muted)' }}>No deliveries assigned to you yet.</div>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
              {orders.map((order) => (
                <div key={order.id} style={{ padding: 12, borderRadius: 10, background: 'var(--cream)', border: '1px solid var(--border)' }}>
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <code>{order.id}</code>
                    <OrderStatusBadge status={order.status} />
                  </div>
                  <div style={{ fontWeight: 700, marginTop: 5 }}>{order.items_summary || 'Delivery Order'}</div>
                  <div style={{ fontSize: '0.78rem', color: 'var(--muted)', marginTop: 3 }}>
                    Dropoff: {order.delivery_latitude.toFixed(4)}, {order.delivery_longitude.toFixed(4)}
                  </div>
                  <div style={{ display: 'flex', gap: 8, marginTop: 10 }}>
                    {order.status === 'READY' && (
                      <button type="button" className="btn btn-primary btn-sm" onClick={() => handleOrderStep(order.id, 'PICKED_UP')}>
                        Mark PICKED_UP
                      </button>
                    )}
                    {order.status === 'PICKED_UP' && (
                      <button type="button" className="btn btn-fresh btn-sm" onClick={() => handleOrderStep(order.id, 'DELIVERED')}>
                        Mark DELIVERED
                      </button>
                    )}
                    <Link to={`/orders/${encodeURIComponent(order.id)}/track`} className="btn btn-outline btn-sm">
                      Open SSE View
                    </Link>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
