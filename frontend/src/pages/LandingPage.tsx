import React, { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  AlertCircle,
  ArrowRight,
  CheckCircle2,
  Clock,
  Coffee,
  Flame,
  MapPin,
  Pizza,
  Plus,
  Radio,
  Salad,
  Search,
  ShieldCheck,
  Sparkles,
  Star,
  Tag,
  Truck,
  Utensils,
} from 'lucide-react';
import { api, ApiError } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useCart } from '../context/CartContext';
import { DELIVERY_AREAS, useLocationArea } from '../context/LocationContext';
import { Restaurant, TopDish } from '../types';

const CATEGORIES = [
  { label: 'Biryani', filter: 'Biryani', icon: Flame, bg: '#fff1f2', color: '#e23744' },
  { label: 'Pizza', filter: 'Pizza', icon: Pizza, bg: '#fffbeb', color: '#d97706' },
  { label: 'South Indian', filter: 'South Indian', icon: Coffee, bg: '#ecfdf5', color: '#16a34a' },
  { label: 'Healthy Bowls', filter: 'Healthy', icon: Salad, bg: '#ecfdf5', color: '#15803d' },
  { label: 'Mains & Curry', filter: 'Mains', icon: Utensils, bg: '#fff1f2', color: '#c81e2d' },
  { label: 'All Kitchens', filter: 'All', icon: Sparkles, bg: '#f5f5f4', color: '#1c1917' },
];

const DEMO_OFFERS = [
  {
    code: 'FRESH30',
    title: 'Zero Kitchen Markup',
    desc: 'Direct menu pricing from partner kitchens with transparent preparation ETAs.',
    badge: 'Platform Promise',
  },
  {
    code: 'SSE-LIVE',
    title: '5-Second GPS Updates',
    desc: 'Follow your rider’s real coordinates and live Haversine ETA via SSE.',
    badge: 'Live Telemetry',
  },
  {
    code: 'AI-HELP',
    title: 'Instant Delay Insights',
    desc: 'Ask our DB-grounded assistant why an order is waiting without guesswork.',
    badge: 'AI Support',
  },
];

const DEMO_REVIEWS = [
  {
    name: 'Ananya K.',
    area: 'Indiranagar (Demo Review)',
    rating: '4.9',
    text: 'Being able to watch the real order state transitions and live rider coordinates without refreshing made dinner planning effortless.',
  },
  {
    name: 'Rohan M.',
    area: 'Koramangala (Demo Review)',
    rating: '4.8',
    text: 'Fast checkout, instant order confirmation, and the AI support assistant accurately told me my dish was waiting for pickup.',
  },
  {
    name: 'Meera S.',
    area: 'Jayanagar (Demo Review)',
    rating: '4.9',
    text: 'Dakshin Tiffin Express arrived piping hot in under 15 minutes. Clean layout and super intuitive cart flow.',
  },
];

export const LandingPage: React.FC = () => {
  const { token, role } = useAuth();
  const { area, setAreaById } = useLocationArea();
  const { addItem } = useCart();
  const navigate = useNavigate();

  const [searchTerm, setSearchTerm] = useState('');
  const [restaurants, setRestaurants] = useState<Restaurant[]>([]);
  const [topDishes, setTopDishes] = useState<TopDish[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [toast, setToast] = useState<string | null>(null);

  useEffect(() => {
    setLoading(true);
    setError(null);
    Promise.all([
      api.listRestaurants({ sort: 'rating' }),
      api.getTopDishes({ limit: 4 }),
    ])
      .then(([rests, dishes]) => {
        setRestaurants(rests.slice(0, 4));
        setTopDishes(dishes);
      })
      .catch((err) => {
        setError(
          err instanceof ApiError
            ? err.message
            : 'Unable to reach Tomato Live backend on port 8080.'
        );
      })
      .finally(() => setLoading(false));
  }, []);

  const handleSearchSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const q = searchTerm.trim();
    navigate(q ? `/restaurants?q=${encodeURIComponent(q)}` : '/restaurants');
  };

  const handleAddTopDish = (dish: TopDish) => {
    const rest = restaurants.find((r) => r.id === dish.restaurantId) || {
      id: dish.restaurantId,
      name: dish.restaurantName,
      latitude: area.latitude,
      longitude: area.longitude,
      avgPrepMinutes: 15,
      active: true,
      imageUrl: dish.imageUrl,
    };
    addItem(rest, {
      id: dish.id,
      restaurantId: dish.restaurantId,
      name: dish.name,
      description: dish.description,
      category: dish.category,
      price: dish.price,
      rating: dish.rating,
      veg: dish.veg,
      available: true,
      demoData: dish.demoData,
      imageUrl: dish.imageUrl,
    });
    setToast(`Added ${dish.name} to cart.`);
    setTimeout(() => setToast(null), 2400);
  };

  const dashLink =
    role === 'RESTAURANT'
      ? '/dashboard/restaurant'
      : role === 'RIDER'
        ? '/dashboard/rider'
        : role === 'ADMIN'
          ? '/dashboard/admin'
          : '/dashboard/customer';

  return (
    <div className="page-enter">
      {/* Compact Hero Section */}
      <section
        style={{
          background:
            'linear-gradient(125deg, #ffffff 0%, #fff5f5 52%, #f0fdf4 100%)',
          borderBottom: '1px solid var(--border)',
          padding: '28px 0 34px',
        }}
      >
        <div className="container grid grid-2" style={{ alignItems: 'center', gap: 28 }}>
          <div style={{ minWidth: 0 }}>
            <div className="badge badge-green" style={{ marginBottom: 10, maxWidth: '100%', whiteSpace: 'normal' }}>
              <span className="pulse-dot" /> Delivering in {area.label} · Live SSE Tracking
            </div>
            <h1
              style={{
                fontSize: 'clamp(1.65rem, 2.7vw, 2.3rem)',
                fontWeight: 800,
                lineHeight: 1.15,
                letterSpacing: '-0.025em',
                margin: '0 0 10px',
              }}
            >
              Craving Fresh Food?{' '}
              <span style={{ color: 'var(--tomato)' }}>Delivered Fast &amp; Tracked Live.</span>
            </h1>
            <p
              style={{
                fontSize: '0.95rem',
                lineHeight: 1.55,
                color: 'var(--muted)',
                margin: '0 0 18px',
                maxWidth: 500,
              }}
            >
              Order from top local kitchens, pay securely, and watch automated rider dispatch
              plus real-time GPS updates down to the second.
            </p>

            {/* Combined Location + Search Bar */}
            <form onSubmit={handleSearchSubmit} className="hero-search-form">
              <div className="hero-search-loc">
                <MapPin size={15} color="#e23744" />
                <select
                  aria-label="Hero location selector"
                  value={area.id}
                  onChange={(e) => setAreaById(e.target.value)}
                  style={{ border: 'none', background: 'transparent', fontSize: '0.84rem', fontWeight: 600, outline: 'none', maxWidth: '100%' }}
                >
                  {DELIVERY_AREAS.map((a) => (
                    <option key={a.id} value={a.id}>
                      {a.label}
                    </option>
                  ))}
                </select>
              </div>
              <div className="hero-search-input-wrap">
                <Search size={15} color="#78716c" />
                <input
                  value={searchTerm}
                  onChange={(e) => setSearchTerm(e.target.value)}
                  placeholder="Search biryani, dosa, pizza, or kitchen..."
                  style={{ border: 'none', outline: 'none', width: '100%', minWidth: 0, fontSize: '0.88rem', background: 'transparent' }}
                />
              </div>
              <button type="submit" className="btn btn-primary btn-sm">
                Find Food
              </button>
            </form>

            <div style={{ display: 'flex', flexWrap: 'wrap', gap: 10, alignItems: 'center' }}>
              <Link to="/restaurants" className="btn btn-outline btn-sm">
                Explore All Kitchens <ArrowRight size={14} />
              </Link>
              {token ? (
                <Link to={dashLink} className="btn btn-fresh btn-sm">
                  Go to {role} Dashboard
                </Link>
              ) : (
                <Link to="/auth" className="btn btn-ghost btn-sm">
                  Sign In or Register
                </Link>
              )}
            </div>
          </div>

          <div style={{ position: 'relative' }}>
            <div
              style={{
                borderRadius: 18,
                overflow: 'hidden',
                boxShadow: 'var(--shadow-md)',
                border: '1px solid var(--border)',
                height: 290,
              }}
            >
              <img
                src="/images/hero-feast.jpg"
                alt="Fresh Indian biryani, artisan wood-fired pizza, and crispy masala dosa spread"
                style={{ width: '100%', height: '100%', objectFit: 'cover' }}
              />
            </div>
            <div
              className="card"
              style={{
                position: 'absolute',
                bottom: 14,
                left: 14,
                right: 14,
                padding: '10px 14px',
                background: 'rgba(255,255,255,0.95)',
                backdropFilter: 'blur(8px)',
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
                gap: 10,
                flexWrap: 'wrap',
              }}
            >
              <div style={{ display: 'flex', alignItems: 'center', gap: 8 }}>
                <Radio size={16} color="#16a34a" />
                <span style={{ fontWeight: 700, fontSize: '0.82rem' }}>
                  Async Dispatch + 30s Offer Timeout + SSE Tracking
                </span>
              </div>
              <span className="badge badge-green">Spring Boot 3</span>
            </div>
          </div>
        </div>
      </section>

      <div className="container" style={{ padding: '26px 18px 46px', display: 'flex', flexDirection: 'column', gap: 34 }}>
        {error && (
          <div className="alert-error">
            <AlertCircle size={17} /> <span>{error}</span>
          </div>
        )}
        {toast && (
          <div className="alert-success">
            <CheckCircle2 size={17} /> <span>{toast}</span>
          </div>
        )}

        {/* Explore Food Categories */}
        <section>
          <div className="section-header">
            <div>
              <h2 className="section-title">Explore Food Categories</h2>
              <p className="section-subtitle">Jump straight into your favorite cuisines.</p>
            </div>
          </div>
          <div className="grid grid-6">
            {CATEGORIES.map((cat) => {
              const Icon = cat.icon;
              return (
                <Link
                  key={cat.label}
                  to={
                    cat.filter === 'All'
                      ? '/restaurants'
                      : `/restaurants?cuisine=${encodeURIComponent(cat.filter)}`
                  }
                  className="card card-hover"
                  style={{
                    padding: 12,
                    display: 'flex',
                    flexDirection: 'column',
                    alignItems: 'center',
                    gap: 8,
                    textAlign: 'center',
                  }}
                >
                  <div
                    style={{
                      width: 42,
                      height: 42,
                      borderRadius: 12,
                      background: cat.bg,
                      display: 'flex',
                      alignItems: 'center',
                      justifyContent: 'center',
                    }}
                  >
                    <Icon size={20} color={cat.color} />
                  </div>
                  <span style={{ fontWeight: 700, fontSize: '0.82rem' }}>{cat.label}</span>
                </Link>
              );
            })}
          </div>
        </section>

        {/* Popular Restaurants */}
        <section>
          <div className="section-header">
            <div>
              <h2 className="section-title">Popular Partner Restaurants</h2>
              <p className="section-subtitle">
                Fetched live from <code>GET /api/restaurants</code>.
              </p>
            </div>
            <Link to="/restaurants" className="btn btn-outline btn-sm">
              See All <ArrowRight size={14} />
            </Link>
          </div>

          {loading ? (
            <div className="grid grid-4">
              {[1, 2, 3, 4].map((n) => (
                <div key={n} className="skeleton" style={{ height: 245 }} />
              ))}
            </div>
          ) : restaurants.length === 0 ? (
            <div className="card" style={{ textAlign: 'center', padding: 28, color: 'var(--muted)' }}>
              No restaurants available yet. Register as a Restaurant or start the backend with the <code>local</code> profile.
            </div>
          ) : (
            <div className="grid grid-4">
              {restaurants.map((rest) => (
                <Link
                  key={rest.id}
                  to={`/restaurants?selected=${encodeURIComponent(rest.id)}`}
                  className="food-card"
                >
                  <div className="food-card-img-wrap">
                    <img
                      src={rest.imageUrl || '/images/rest-spice.jpg'}
                      alt={rest.name}
                      className="food-card-img"
                    />
                    {rest.demoData && (
                      <span
                        className="badge badge-neutral"
                        style={{ position: 'absolute', top: 10, left: 10, background: 'rgba(255,255,255,0.92)' }}
                      >
                        Demo Kitchen
                      </span>
                    )}
                    <span
                      className="badge badge-neutral"
                      style={{ position: 'absolute', bottom: 10, right: 10, background: 'rgba(255,255,255,0.94)' }}
                    >
                      <Clock size={12} color="#16a34a" /> {rest.avgPrepMinutes} min
                    </span>
                  </div>
                  <div style={{ padding: 14, display: 'flex', flexDirection: 'column', gap: 6 }}>
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 6 }}>
                      <strong style={{ fontSize: '0.96rem', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                        {rest.name}
                      </strong>
                      <span className="rating-pill">
                        {(rest.rating ?? 4.5).toFixed(1)} <Star size={11} fill="#fff" />
                      </span>
                    </div>
                    <div style={{ fontSize: '0.8rem', color: 'var(--muted)', whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
                      {rest.cuisine || 'Multi-Cuisine'}
                    </div>
                    <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '0.78rem', color: 'var(--muted)', paddingTop: 6, borderTop: '1px solid var(--border)' }}>
                      <span>{rest.areaName || 'Bengaluru'}</span>
                      <span>₹{rest.priceForTwo ?? 400} for two</span>
                    </div>
                  </div>
                </Link>
              ))}
            </div>
          )}
        </section>

        {/* Top-Rated Dishes */}
        <section>
          <div className="section-header">
            <div>
              <h2 className="section-title">Top-Rated Dishes</h2>
              <p className="section-subtitle">
                Loaded from <code>GET /api/dishes/top</code> — add straight to your cart.
              </p>
            </div>
            <Link to="/restaurants" className="btn btn-outline btn-sm">
              Full Menus <ArrowRight size={14} />
            </Link>
          </div>

          {loading ? (
            <div className="grid grid-4">
              {[1, 2, 3, 4].map((n) => (
                <div key={n} className="skeleton" style={{ height: 245 }} />
              ))}
            </div>
          ) : topDishes.length === 0 ? (
            <div className="card" style={{ textAlign: 'center', padding: 24, color: 'var(--muted)' }}>
              No dishes listed yet.
            </div>
          ) : (
            <div className="grid grid-4">
              {topDishes.map((dish) => (
                <div key={dish.id} className="food-card">
                  <div className="food-card-img-wrap" style={{ height: 140 }}>
                    <img
                      src={dish.imageUrl || '/images/dish-paneer.jpg'}
                      alt={dish.name}
                      className="food-card-img"
                    />
                    <span
                      className="rating-pill"
                      style={{ position: 'absolute', bottom: 8, left: 8 }}
                    >
                      {dish.rating.toFixed(1)} <Star size={11} fill="#fff" />
                    </span>
                  </div>
                  <div style={{ padding: 13, flex: 1, display: 'flex', flexDirection: 'column', justifyContent: 'space-between', gap: 10 }}>
                    <div>
                      <div style={{ display: 'flex', alignItems: 'center', gap: 6, marginBottom: 4 }}>
                        <span className={dish.veg ? 'veg-dot' : 'nonveg-dot'} />
                        <span style={{ fontSize: '0.74rem', color: 'var(--muted)', fontWeight: 600 }}>
                          {dish.restaurantName}
                        </span>
                      </div>
                      <div style={{ fontWeight: 800, fontSize: '0.94rem' }}>{dish.name}</div>
                      <div style={{ fontSize: '0.78rem', color: 'var(--muted)', marginTop: 3 }}>
                        {dish.description}
                      </div>
                    </div>
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', paddingTop: 8, borderTop: '1px solid var(--border)' }}>
                      <strong style={{ fontSize: '0.98rem' }}>₹{Number(dish.price).toFixed(0)}</strong>
                      <button type="button" className="btn btn-primary btn-sm" onClick={() => handleAddTopDish(dish)}>
                        <Plus size={14} /> Add
                      </button>
                    </div>
                  </div>
                </div>
              ))}
            </div>
          )}
        </section>

        {/* Platform Highlights / Offers */}
        <section>
          <div className="section-header">
            <div>
              <h2 className="section-title">Why Choose Tomato Live</h2>
              <p className="section-subtitle">Transparent pricing &amp; real-time engineering built in.</p>
            </div>
          </div>
          <div className="grid grid-3">
            {DEMO_OFFERS.map((offer) => (
              <div
                key={offer.code}
                className="card"
                style={{
                  background: 'linear-gradient(135deg, #ffffff 0%, #fff7f7 100%)',
                  display: 'flex',
                  flexDirection: 'column',
                  gap: 8,
                }}
              >
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                  <span className="badge badge-red">
                    <Tag size={12} /> {offer.badge}
                  </span>
                  <code style={{ fontSize: '0.76rem', color: 'var(--muted)' }}>{offer.code}</code>
                </div>
                <div style={{ fontWeight: 800, fontSize: '1rem' }}>{offer.title}</div>
                <div style={{ fontSize: '0.84rem', color: 'var(--muted)' }}>{offer.desc}</div>
              </div>
            ))}
          </div>
        </section>

        {/* How It Works + Live Tracking Showcase */}
        <section className="card" style={{ padding: 22, background: '#fff' }}>
          <div className="grid grid-2" style={{ alignItems: 'center', gap: 24 }}>
            <div>
              <span className="badge badge-green" style={{ marginBottom: 8 }}>
                <Radio size={12} /> Real-Time SSE Architecture
              </span>
              <h2 className="section-title" style={{ marginBottom: 8 }}>
                How Tomato Live Dispatches &amp; Tracks Every Order
              </h2>
              <p style={{ margin: '0 0 14px', fontSize: '0.88rem', color: 'var(--muted)' }}>
                No mock timers or fake GPS loops—every status transition, rider offer, and coordinate ping comes directly from the Spring Boot backend.
              </p>
              <div style={{ display: 'flex', flexDirection: 'column', gap: 10 }}>
                {[
                  { icon: ShieldCheck, title: '1. Idempotent Checkout', desc: 'Idempotency-Key prevents duplicate orders on retries.' },
                  { icon: Truck, title: '2. Async Nearest-Rider Match', desc: 'When marked READY, background workers lock & offer the closest online rider.' },
                  { icon: Radio, title: '3. Live SSE & AI Support', desc: 'EventSource streams status, rider GPS, and Haversine ETA in real time.' },
                ].map((step) => {
                  const Icon = step.icon;
                  return (
                    <div key={step.title} style={{ display: 'flex', gap: 10, alignItems: 'flex-start' }}>
                      <div style={{ width: 32, height: 32, borderRadius: 9, background: 'var(--tomato-soft)', display: 'flex', alignItems: 'center', justifyContent: 'center', flexShrink: 0 }}>
                        <Icon size={16} color="#e23744" />
                      </div>
                      <div>
                        <div style={{ fontWeight: 700, fontSize: '0.88rem' }}>{step.title}</div>
                        <div style={{ fontSize: '0.8rem', color: 'var(--muted)' }}>{step.desc}</div>
                      </div>
                    </div>
                  );
                })}
              </div>
            </div>

            <div style={{ background: 'var(--cream)', borderRadius: 14, padding: 18, border: '1px solid var(--border)' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 12 }}>
                <strong style={{ fontSize: '0.92rem' }}>Live Tracking Preview</strong>
                <span className="badge badge-green">
                  <span className="pulse-dot" /> SSE Active
                </span>
              </div>
              <div style={{ display: 'flex', flexDirection: 'column', gap: 8, fontSize: '0.82rem' }}>
                <div style={{ background: '#fff', padding: 10, borderRadius: 10, border: '1px solid var(--border)' }}>
                  <strong>Order State Machine:</strong> PLACED → ACCEPTED → READY → PICKED_UP → DELIVERED
                </div>
                <div style={{ background: '#fff', padding: 10, borderRadius: 10, border: '1px solid var(--border)' }}>
                  <strong>Rider Telemetry:</strong> Real coordinates from <code>POST /api/riders/{'{id}'}/location</code> (60s offline timeout)
                </div>
                <div style={{ background: '#fff', padding: 10, borderRadius: 10, border: '1px solid var(--border)' }}>
                  <strong>Role Dashboards:</strong> Dedicated portals for Customer, Restaurant, Rider &amp; Admin
                </div>
              </div>
            </div>
          </div>
        </section>

        {/* Clearly Labelled Demo Testimonials */}
        <section>
          <div className="section-header">
            <div>
              <h2 className="section-title">Community Highlights</h2>
              <p className="section-subtitle">Sample feedback (clearly labelled demo showcase content).</p>
            </div>
            <span className="badge badge-neutral">Demo Reviews</span>
          </div>
          <div className="grid grid-3">
            {DEMO_REVIEWS.map((rev) => (
              <div key={rev.name} className="card" style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                  <div>
                    <div style={{ fontWeight: 700, fontSize: '0.9rem' }}>{rev.name}</div>
                    <div style={{ fontSize: '0.75rem', color: 'var(--muted)' }}>{rev.area}</div>
                  </div>
                  <span className="rating-pill">
                    {rev.rating} <Star size={11} fill="#fff" />
                  </span>
                </div>
                <p style={{ margin: 0, fontSize: '0.83rem', color: 'var(--muted)', lineHeight: 1.5 }}>
                  “{rev.text}”
                </p>
              </div>
            ))}
          </div>
        </section>
      </div>
    </div>
  );
};
