import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { AlertCircle, CheckCircle2, ChefHat, Info, Plus, RefreshCw } from 'lucide-react';
import { api, ApiError } from '../api/client';
import { OrderStatusBadge, PaymentStatusBadge } from '../components/StatusBadge';
import { useAuth } from '../context/AuthContext';
import { MenuItem, Order, OrderStatus } from '../types';

export const RestaurantDashboard: React.FC = () => {
  const { token, role, actorId, profile } = useAuth();
  const [orders, setOrders] = useState<Order[]>([]);
  const [menu, setMenu] = useState<MenuItem[]>([]);
  const [dishName, setDishName] = useState('');
  const [dishCategory, setDishCategory] = useState('Mains');
  const [dishPrice, setDishPrice] = useState('199');
  const [dishVeg, setDishVeg] = useState(true);
  const [dishDesc, setDishDesc] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);

  const loadData = async () => {
    if (!token) return;
    setError(null);
    try {
      const ordList = await api.listOrders(token);
      setOrders(ordList);
      if (actorId && role === 'RESTAURANT') {
        const items = await api.getMenu(actorId);
        setMenu(items);
      }
    } catch (err) {
      setError(err instanceof ApiError ? `${err.code}: ${err.message}` : 'Failed to load kitchen data.');
    }
  };

  useEffect(() => {
    loadData();
  }, [token, actorId, role]);

  if (!token || (role !== 'RESTAURANT' && role !== 'ADMIN')) {
    return (
      <div className="container page-enter" style={{ padding: '48px 18px', maxWidth: 520 }}>
        <div className="card" style={{ textAlign: 'center', padding: 32 }}>
          <h1 style={{ fontSize: '1.3rem' }}>Restaurant Dashboard</h1>
          <p style={{ color: 'var(--muted)' }}>Sign in with a RESTAURANT or ADMIN account to manage kitchen orders.</p>
          <Link to="/auth" className="btn btn-primary" style={{ marginTop: 10 }}>Sign In</Link>
        </div>
      </div>
    );
  }

  const transition = async (orderId: string, nextStatus: OrderStatus) => {
    setError(null);
    setSuccess(null);
    try {
      await api.updateOrderStatus(orderId, nextStatus, token);
      setSuccess(`Order ${orderId} transitioned to ${nextStatus}.${nextStatus === 'READY' ? ' Dispatched to rider queue!' : ''}`);
      loadData();
    } catch (err) {
      setError(err instanceof ApiError ? `${err.code}: ${err.message}` : 'Status update failed.');
    }
  };

  const handleAddDish = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!actorId || role !== 'RESTAURANT') return;
    setError(null);
    setSuccess(null);
    try {
      await api.addMenuItem(
        actorId,
        {
          name: dishName.trim(),
          category: dishCategory.trim(),
          price: Number(dishPrice),
          veg: dishVeg,
          description: dishDesc.trim(),
        },
        token
      );
      setDishName('');
      setDishDesc('');
      setSuccess('Added new dish to restaurant menu.');
      loadData();
    } catch (err) {
      setError(err instanceof ApiError ? `${err.code}: ${err.message}` : 'Failed to add menu item.');
    }
  };

  return (
    <div className="container page-enter" style={{ padding: '26px 18px 54px' }}>
      <div className="section-header">
        <div>
          <h1 className="section-title">
            <ChefHat size={22} style={{ verticalAlign: 'middle', marginRight: 6, color: 'var(--tomato)' }} />
            {profile?.name || 'Restaurant Kitchen Dashboard'}
          </h1>
          <p className="section-subtitle">
            Restaurant ID: <code>{actorId}</code> · Accept orders and mark READY to trigger automatic rider dispatch.
          </p>
        </div>
        <button type="button" className="btn btn-outline btn-sm" onClick={loadData}>
          <RefreshCw size={14} /> Refresh Queue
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
          <h2 style={{ margin: '0 0 12px', fontSize: '1.08rem', fontWeight: 800 }}>Kitchen Order Queue</h2>
          {orders.length === 0 ? (
            <div style={{ color: 'var(--muted)', padding: 16 }}>No orders received for this restaurant yet.</div>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
              {orders.map((order) => (
                <div
                  key={order.id}
                  style={{ padding: 12, borderRadius: 10, background: 'var(--cream)', border: '1px solid var(--border)' }}
                >
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 6 }}>
                    <code>{order.id}</code>
                    <div style={{ display: 'flex', gap: 6 }}>
                      <OrderStatusBadge status={order.status} />
                      <PaymentStatusBadge status={order.payment_status} />
                    </div>
                  </div>
                  <div style={{ fontWeight: 700, marginTop: 6 }}>{order.items_summary || 'Order items'}</div>
                  <div style={{ fontSize: '0.8rem', color: 'var(--muted)', marginTop: 3 }}>
                    Amount: ₹{Number(order.amount).toFixed(2)} · Rider: {order.rider_id || 'Unassigned'}
                  </div>

                  <div style={{ display: 'flex', gap: 6, marginTop: 10, flexWrap: 'wrap' }}>
                    {order.status === 'PLACED' && (
                      <button type="button" className="btn btn-fresh btn-sm" onClick={() => transition(order.id, 'ACCEPTED')}>
                        Accept Order
                      </button>
                    )}
                    {order.status === 'ACCEPTED' && (
                      <button type="button" className="btn btn-primary btn-sm" onClick={() => transition(order.id, 'READY')}>
                        Mark READY (Dispatch Rider)
                      </button>
                    )}
                    {['PLACED', 'ACCEPTED', 'READY'].includes(order.status) && (
                      <button type="button" className="btn btn-outline btn-sm" onClick={() => transition(order.id, 'CANCELLED')}>
                        Cancel
                      </button>
                    )}
                    <Link to={`/orders/${encodeURIComponent(order.id)}/track`} className="btn btn-ghost btn-sm">
                      Track
                    </Link>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>

        <div className="card">
          <h2 style={{ margin: '0 0 12px', fontSize: '1.08rem', fontWeight: 800 }}>Menu Management</h2>
          {role !== 'RESTAURANT' ? (
            <div className="alert-info">
              <Info size={16} />
              <span>Sign in with a RESTAURANT account to add dishes to a specific kitchen menu.</span>
            </div>
          ) : (
            <>
              <form onSubmit={handleAddDish} style={{ marginBottom: 18 }}>
                <div className="field">
                  <label htmlFor="dish-name">Dish Name</label>
                  <input id="dish-name" className="input" required value={dishName} onChange={(e) => setDishName(e.target.value)} placeholder="e.g. Paneer Tikka Bowl" />
                </div>
                <div className="grid grid-2" style={{ gap: 10 }}>
                  <div className="field">
                    <label htmlFor="dish-cat">Category</label>
                    <input id="dish-cat" className="input" value={dishCategory} onChange={(e) => setDishCategory(e.target.value)} />
                  </div>
                  <div className="field">
                    <label htmlFor="dish-price">Price (₹)</label>
                    <input id="dish-price" type="number" min={1} className="input" required value={dishPrice} onChange={(e) => setDishPrice(e.target.value)} />
                  </div>
                </div>
                <div className="field">
                  <label htmlFor="dish-desc">Description</label>
                  <input id="dish-desc" className="input" value={dishDesc} onChange={(e) => setDishDesc(e.target.value)} placeholder="Fresh ingredients & prep style" />
                </div>
                <label style={{ display: 'flex', alignItems: 'center', gap: 7, marginBottom: 12, fontSize: '0.86rem', fontWeight: 600 }}>
                  <input type="checkbox" checked={dishVeg} onChange={(e) => setDishVeg(e.target.checked)} />
                  Vegetarian Dish
                </label>
                <button type="submit" className="btn btn-primary btn-sm">
                  <Plus size={14} /> Add Dish to Menu
                </button>
              </form>

              <h3 style={{ margin: '0 0 8px', fontSize: '0.94rem', fontWeight: 800 }}>Active Menu ({menu.length})</h3>
              <div style={{ display: 'flex', flexDirection: 'column', gap: 7 }}>
                {menu.map((item) => (
                  <div key={item.id} style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: '7px 10px', background: 'var(--cream)', borderRadius: 8, fontSize: '0.84rem' }}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
                      <span className={item.veg ? 'veg-dot' : 'nonveg-dot'} />
                      <span>{item.name}</span>
                    </div>
                    <strong>₹{Number(item.price).toFixed(2)}</strong>
                  </div>
                ))}
              </div>
            </>
          )}
        </div>
      </div>
    </div>
  );
};
