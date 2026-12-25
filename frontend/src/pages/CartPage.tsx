import React from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ArrowRight, Minus, Plus, ShoppingBag, Trash2 } from 'lucide-react';
import { useCart } from '../context/CartContext';

export const CartPage: React.FC = () => {
  const { restaurant, items, subtotal, updateQuantity, clearCart } = useCart();
  const navigate = useNavigate();

  if (items.length === 0 || !restaurant) {
    return (
      <div className="container page-enter" style={{ padding: '48px 18px', maxWidth: 560 }}>
        <div className="card" style={{ textAlign: 'center', padding: 36 }}>
          <ShoppingBag size={36} color="#e23744" style={{ marginBottom: 10 }} />
          <h1 style={{ margin: '0 0 8px', fontSize: '1.3rem', fontWeight: 800 }}>Your Cart is Empty</h1>
          <p style={{ margin: '0 0 18px', color: 'var(--muted)' }}>
            Explore partner kitchens and add fresh dishes to get started.
          </p>
          <Link to="/restaurants" className="btn btn-primary btn-sm">
            Browse Restaurants
          </Link>
        </div>
      </div>
    );
  }

  return (
    <div className="container page-enter" style={{ padding: '26px 18px 54px', maxWidth: 880 }}>
      <div className="section-header">
        <div>
          <h1 className="section-title">Shopping Cart</h1>
          <p className="section-subtitle">
            Ordering from <strong>{restaurant.name}</strong>
          </p>
        </div>
        <button type="button" className="btn btn-outline btn-sm" onClick={clearCart}>
          <Trash2 size={15} /> Clear Cart
        </button>
      </div>

      <div className="grid grid-2" style={{ alignItems: 'start' }}>
        <div className="card" style={{ display: 'flex', flexDirection: 'column', gap: 14 }}>
          {items.map(({ item, quantity }) => (
            <div
              key={item.id}
              style={{
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
                gap: 12,
                paddingBottom: 14,
                borderBottom: '1px solid var(--border)',
              }}
            >
              <div>
                <div style={{ fontWeight: 700 }}>{item.name}</div>
                <div style={{ fontSize: '0.84rem', color: 'var(--muted)' }}>
                  ₹{Number(item.price).toFixed(2)} each
                </div>
              </div>
              <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
                <button
                  type="button"
                  className="btn btn-outline btn-sm"
                  aria-label={`Decrease ${item.name}`}
                  onClick={() => updateQuantity(item.id, -1)}
                >
                  <Minus size={14} />
                </button>
                <span style={{ fontWeight: 800, minWidth: 20, textAlign: 'center' }}>{quantity}</span>
                <button
                  type="button"
                  className="btn btn-outline btn-sm"
                  aria-label={`Increase ${item.name}`}
                  onClick={() => updateQuantity(item.id, 1)}
                >
                  <Plus size={14} />
                </button>
              </div>
            </div>
          ))}
        </div>

        <div className="card">
          <h2 style={{ margin: '0 0 16px', fontSize: '1.15rem', fontWeight: 800 }}>Order Summary</h2>
          <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: 10, color: 'var(--muted)' }}>
            <span>Items Subtotal</span>
            <span>₹{subtotal.toFixed(2)}</span>
          </div>
          <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: 16, color: 'var(--muted)' }}>
            <span>Estimated Kitchen Prep</span>
            <span>{restaurant.avgPrepMinutes} min</span>
          </div>
          <div
            style={{
              display: 'flex',
              justifyContent: 'space-between',
              paddingTop: 14,
              borderTop: '1px solid var(--border)',
              fontWeight: 800,
              fontSize: '1.12rem',
              marginBottom: 20,
            }}
          >
            <span>Total Payable</span>
            <span>₹{subtotal.toFixed(2)}</span>
          </div>

          <button
            type="button"
            className="btn btn-primary"
            style={{ width: '100%' }}
            onClick={() => navigate('/checkout')}
          >
            Proceed to Checkout <ArrowRight size={16} />
          </button>
        </div>
      </div>
    </div>
  );
};
