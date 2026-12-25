import React, { useEffect, useMemo, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import {
  AlertCircle,
  CheckCircle2,
  Clock,
  Leaf,
  Minus,
  Plus,
  RefreshCw,
  Search,
  ShoppingBag,
  SlidersHorizontal,
  Star,
} from 'lucide-react';
import { api, ApiError } from '../api/client';
import { useCart } from '../context/CartContext';
import { MenuItem, Restaurant } from '../types';

const CUISINES = ['All', 'North Indian', 'Italian', 'South Indian', 'Healthy'];

export const RestaurantsPage: React.FC = () => {
  const [searchParams, setSearchParams] = useSearchParams();
  const { addItem, updateQuantity, items: cartItems, totalItems, subtotal, restaurant: cartRestaurant } = useCart();

  const [query, setQuery] = useState(searchParams.get('q') || '');
  const [cuisine, setCuisine] = useState(searchParams.get('cuisine') || 'All');
  const [sort, setSort] = useState('rating');
  const [vegOnly, setVegOnly] = useState(false);

  const [restaurants, setRestaurants] = useState<Restaurant[]>([]);
  const [selectedRest, setSelectedRest] = useState<Restaurant | null>(null);
  const [menu, setMenu] = useState<MenuItem[]>([]);
  const [loadingRest, setLoadingRest] = useState(true);
  const [loadingMenu, setLoadingMenu] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [toast, setToast] = useState<string | null>(null);

  const loadRestaurants = () => {
    setLoadingRest(true);
    setError(null);
    api
      .listRestaurants({ q: query.trim() || undefined, cuisine, sort })
      .then((list) => {
        setRestaurants(list);
        const paramId = searchParams.get('selected');
        setSelectedRest((prev) => {
          if (paramId) {
            const matched = list.find((r) => r.id === paramId);
            if (matched) return matched;
          }
          if (prev && list.some((r) => r.id === prev.id)) {
            return list.find((r) => r.id === prev.id) || list[0] || null;
          }
          return list[0] || null;
        });
      })
      .catch((err) => {
        setError(
          err instanceof ApiError
            ? err.message
            : 'Unable to load restaurants from the backend.'
        );
      })
      .finally(() => setLoadingRest(false));
  };

  useEffect(() => {
    const timer = setTimeout(loadRestaurants, 150);
    return () => clearTimeout(timer);
  }, [query, cuisine, sort]);

  useEffect(() => {
    if (!selectedRest) {
      setMenu([]);
      return;
    }
    setLoadingMenu(true);
    api
      .getMenu(selectedRest.id)
      .then(setMenu)
      .catch((err) => {
        setError(err instanceof ApiError ? err.message : 'Failed to load restaurant menu.');
      })
      .finally(() => setLoadingMenu(false));
  }, [selectedRest?.id]);

  const handleSelectRestaurant = (rest: Restaurant) => {
    setSelectedRest(rest);
    const next = new URLSearchParams(searchParams);
    next.set('selected', rest.id);
    setSearchParams(next, { replace: true });
  };

  const handleAdd = (item: MenuItem) => {
    if (!selectedRest) return;
    const { switchedRestaurant } = addItem(selectedRest, item);
    setToast(
      switchedRestaurant
        ? `Started a new cart for ${selectedRest.name} with ${item.name}.`
        : `Added ${item.name} to cart.`
    );
    setTimeout(() => setToast(null), 2400);
  };

  const qtyByItemId = useMemo(() => {
    const map: Record<string, number> = {};
    if (cartRestaurant?.id === selectedRest?.id) {
      for (const ci of cartItems) {
        map[ci.item.id] = ci.quantity;
      }
    }
    return map;
  }, [cartItems, cartRestaurant?.id, selectedRest?.id]);

  const filteredMenu = menu.filter((item) => {
    if (vegOnly && !item.veg) return false;
    if (query.trim() && selectedRest) {
      const q = query.toLowerCase();
      const restMatches =
        selectedRest.name.toLowerCase().includes(q) ||
        (selectedRest.cuisine || '').toLowerCase().includes(q);
      if (!restMatches) {
        return (
          item.name.toLowerCase().includes(q) ||
          (item.category || '').toLowerCase().includes(q) ||
          (item.description || '').toLowerCase().includes(q)
        );
      }
    }
    return true;
  });

  const resetFilters = () => {
    setQuery('');
    setCuisine('All');
    setSort('rating');
    setVegOnly(false);
    setSearchParams({}, { replace: true });
  };

  return (
    <div className="container page-enter" style={{ padding: '24px 18px 54px' }}>
      <div className="section-header">
        <div>
          <h1 className="section-title">Restaurants &amp; Live Menus</h1>
          <p className="section-subtitle">
            Search kitchens, filter by cuisine or veg preference, and build your order.
          </p>
        </div>
        {totalItems > 0 && (
          <Link to="/cart" className="btn btn-primary btn-sm">
            <ShoppingBag size={15} /> View Cart ({totalItems} · ₹{subtotal.toFixed(0)})
          </Link>
        )}
      </div>

      {/* Search, Cuisine Chips & Sort Bar */}
      <div className="card" style={{ marginBottom: 18, padding: 14 }}>
        <div style={{ display: 'flex', flexWrap: 'wrap', gap: 10, alignItems: 'center', justifyContent: 'space-between' }}>
          <div style={{ position: 'relative', flex: '1 1 240px' }}>
            <Search size={15} color="#78716c" style={{ position: 'absolute', left: 11, top: 11 }} />
            <input
              className="input"
              style={{ paddingLeft: 33 }}
              placeholder="Search restaurants, cuisines, or area..."
              value={query}
              onChange={(e) => setQuery(e.target.value)}
            />
          </div>

          <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', alignItems: 'center' }}>
            <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
              <SlidersHorizontal size={14} color="#57534e" />
              <select
                aria-label="Sort restaurants"
                className="select"
                style={{ width: 'auto', padding: '7px 10px', fontSize: '0.82rem' }}
                value={sort}
                onChange={(e) => setSort(e.target.value)}
              >
                <option value="rating">Sort: Top Rated</option>
                <option value="prep">Sort: Fastest Prep</option>
                <option value="price_asc">Price: Low to High</option>
                <option value="price_desc">Price: High to Low</option>
              </select>
            </div>

            <button
              type="button"
              className={`btn btn-sm ${vegOnly ? 'btn-fresh' : 'btn-outline'}`}
              onClick={() => setVegOnly((v) => !v)}
            >
              <Leaf size={14} /> Veg Only
            </button>
          </div>
        </div>

        <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap', marginTop: 10 }}>
          {CUISINES.map((c) => (
            <button
              key={c}
              type="button"
              className={`btn btn-sm ${cuisine === c ? 'btn-primary' : 'btn-outline'}`}
              onClick={() => setCuisine(c)}
            >
              {c}
            </button>
          ))}
        </div>
      </div>

      {error && (
        <div className="alert-error" style={{ marginBottom: 16, justifyContent: 'space-between' }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
            <AlertCircle size={17} /> <span>{error}</span>
          </div>
          <button type="button" className="btn btn-outline btn-sm" onClick={loadRestaurants}>
            <RefreshCw size={13} /> Retry
          </button>
        </div>
      )}

      {toast && (
        <div className="alert-success" style={{ marginBottom: 16 }}>
          <CheckCircle2 size={17} /> <span>{toast}</span>
        </div>
      )}

      {loadingRest ? (
        <div className="grid grid-3">
          {[1, 2, 3].map((n) => (
            <div key={n} className="skeleton" style={{ height: 220 }} />
          ))}
        </div>
      ) : restaurants.length === 0 ? (
        <div className="card" style={{ textAlign: 'center', padding: 36 }}>
          <div style={{ fontWeight: 700, marginBottom: 6 }}>No restaurants matched your filters</div>
          <div style={{ color: 'var(--muted)', fontSize: '0.86rem', marginBottom: 14 }}>
            Try clearing your search or switching cuisine filters.
          </div>
          <button type="button" className="btn btn-outline btn-sm" onClick={resetFilters}>
            Clear Filters
          </button>
        </div>
      ) : (
        <div className="catalog-layout">
          {/* Restaurant Cards Column */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
            {restaurants.map((rest) => {
              const active = selectedRest?.id === rest.id;
              return (
                <button
                  key={rest.id}
                  type="button"
                  onClick={() => handleSelectRestaurant(rest)}
                  className="food-card"
                  style={{
                    textAlign: 'left',
                    cursor: 'pointer',
                    padding: 0,
                    border: `2px solid ${active ? 'var(--tomato)' : 'var(--border)'}`,
                  }}
                >
                  <div style={{ position: 'relative', height: 110, width: '100%', overflow: 'hidden' }}>
                    <img
                      src={rest.imageUrl || '/images/rest-spice.jpg'}
                      alt={rest.name}
                      style={{ width: '100%', height: '100%', objectFit: 'cover' }}
                    />
                    {rest.demoData && (
                      <span
                        className="badge badge-neutral"
                        style={{ position: 'absolute', top: 8, left: 8, background: 'rgba(255,255,255,0.92)' }}
                      >
                        Demo Kitchen
                      </span>
                    )}
                    <span
                      className="rating-pill"
                      style={{ position: 'absolute', bottom: 8, right: 8 }}
                    >
                      {(rest.rating ?? 4.5).toFixed(1)} <Star size={11} fill="#fff" />
                    </span>
                  </div>
                  <div style={{ padding: 12, width: '100%' }}>
                    <div style={{ fontWeight: 800, fontSize: '0.95rem' }}>{rest.name}</div>
                    <div style={{ fontSize: '0.78rem', color: 'var(--muted)', marginTop: 2 }}>
                      {rest.cuisine || 'Multi-Cuisine'}
                    </div>
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginTop: 8, fontSize: '0.76rem', color: 'var(--muted)' }}>
                      <span className="badge badge-green">
                        <Clock size={11} /> {rest.avgPrepMinutes} min
                      </span>
                      <span>₹{rest.priceForTwo ?? 400} for two</span>
                    </div>
                  </div>
                </button>
              );
            })}
          </div>

          {/* Selected Restaurant Menu Panel */}
          <div>
            {selectedRest && (
              <div className="card" style={{ marginBottom: 16, padding: 16 }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 10 }}>
                  <div>
                    <div style={{ display: 'flex', alignItems: 'center', gap: 8, flexWrap: 'wrap' }}>
                      <h2 style={{ margin: 0, fontSize: '1.2rem', fontWeight: 800 }}>
                        {selectedRest.name}
                      </h2>
                      <span className="rating-pill">
                        {(selectedRest.rating ?? 4.5).toFixed(1)} <Star size={11} fill="#fff" />
                      </span>
                      {selectedRest.demoData && (
                        <span className="badge badge-neutral">Demo Catalog</span>
                      )}
                    </div>
                    <div style={{ fontSize: '0.82rem', color: 'var(--muted)', marginTop: 4 }}>
                      {selectedRest.cuisine || 'Multi-Cuisine'} · {selectedRest.areaName || 'Bengaluru'} · Avg prep{' '}
                      {selectedRest.avgPrepMinutes} min · ₹{selectedRest.priceForTwo ?? 400} for two
                    </div>
                  </div>
                  <span className="badge badge-green">Open &amp; Accepting Orders</span>
                </div>
              </div>
            )}

            {loadingMenu ? (
              <div className="grid grid-2">
                {[1, 2, 3, 4].map((n) => (
                  <div key={n} className="skeleton" style={{ height: 150 }} />
                ))}
              </div>
            ) : filteredMenu.length === 0 ? (
              <div className="card" style={{ padding: 32, textAlign: 'center', color: 'var(--muted)' }}>
                No matching dishes found in this menu.
              </div>
            ) : (
              <div className="grid grid-2">
                {filteredMenu.map((item) => {
                  const qty = qtyByItemId[item.id] || 0;
                  return (
                    <div key={item.id} className="food-card">
                      <div className="food-card-img-wrap" style={{ height: 132 }}>
                        <img
                          src={item.imageUrl || selectedRest?.imageUrl || '/images/dish-paneer.jpg'}
                          alt={item.name}
                          className="food-card-img"
                        />
                        <span
                          className="rating-pill"
                          style={{ position: 'absolute', bottom: 8, left: 8 }}
                        >
                          {(item.rating ?? 4.6).toFixed(1)} <Star size={11} fill="#fff" />
                        </span>
                      </div>
                      <div style={{ padding: 13, flex: 1, display: 'flex', flexDirection: 'column', justifyContent: 'space-between', gap: 10 }}>
                        <div>
                          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 8 }}>
                            <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
                              <span className={item.veg ? 'veg-dot' : 'nonveg-dot'} />
                              <span style={{ fontSize: '0.73rem', fontWeight: 700, color: 'var(--muted)' }}>
                                {item.category}
                              </span>
                            </div>
                          </div>
                          <h3 style={{ margin: '6px 0 4px', fontSize: '0.96rem', fontWeight: 800 }}>
                            {item.name}
                          </h3>
                          <p style={{ margin: 0, fontSize: '0.8rem', color: 'var(--muted)', lineHeight: 1.45 }}>
                            {item.description || 'Prepared fresh to order.'}
                          </p>
                        </div>

                        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', paddingTop: 8, borderTop: '1px solid var(--border)' }}>
                          <strong style={{ fontSize: '1rem' }}>₹{Number(item.price).toFixed(2)}</strong>
                          {qty > 0 ? (
                            <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                              <button
                                type="button"
                                className="btn btn-outline btn-sm"
                                aria-label={`Remove ${item.name}`}
                                onClick={() => updateQuantity(item.id, -1)}
                              >
                                <Minus size={13} />
                              </button>
                              <strong style={{ minWidth: 16, textAlign: 'center' }}>{qty}</strong>
                              <button
                                type="button"
                                className="btn btn-primary btn-sm"
                                aria-label={`Add more ${item.name}`}
                                onClick={() => updateQuantity(item.id, 1)}
                              >
                                <Plus size={13} />
                              </button>
                            </div>
                          ) : (
                            <button type="button" className="btn btn-primary btn-sm" onClick={() => handleAdd(item)}>
                              <Plus size={14} /> Add to Cart
                            </button>
                          )}
                        </div>
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
};
