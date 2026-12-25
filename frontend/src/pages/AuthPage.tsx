import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { AlertCircle, Info, LogIn, ShieldCheck, UserPlus } from 'lucide-react';
import { ApiError } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { useLocationArea } from '../context/LocationContext';
import { Role } from '../types';

export const AuthPage: React.FC = () => {
  const { login, register } = useAuth();
  const { area } = useLocationArea();
  const navigate = useNavigate();

  const [mode, setMode] = useState<'login' | 'register'>('login');
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [role, setRole] = useState<Role>('CUSTOMER');
  const [name, setName] = useState('');
  const [latitude, setLatitude] = useState(String(area.latitude));
  const [longitude, setLongitude] = useState(String(area.longitude));
  const [capacity, setCapacity] = useState('2');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const redirectByRole = (userRole: Role) => {
    switch (userRole) {
      case 'RESTAURANT':
        navigate('/dashboard/restaurant');
        break;
      case 'RIDER':
        navigate('/dashboard/rider');
        break;
      case 'ADMIN':
        navigate('/dashboard/admin');
        break;
      default:
        navigate('/dashboard/customer');
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setSubmitting(true);
    try {
      if (mode === 'login') {
        const res = await login(username.trim(), password);
        redirectByRole(res.role);
      } else {
        const res = await register({
          username: username.trim(),
          password,
          role,
          name: name.trim() || undefined,
          latitude: Number(latitude) || area.latitude,
          longitude: Number(longitude) || area.longitude,
          capacity: role === 'RIDER' ? Number(capacity) || 2 : undefined,
        });
        redirectByRole(res.role);
      }
    } catch (err) {
      if (err instanceof ApiError) {
        setError(`${err.code}: ${err.message}`);
      } else {
        setError('Unable to reach Tomato Live backend. Ensure the server is running on port 8080.');
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="container page-enter" style={{ padding: '34px 18px 54px', maxWidth: 880 }}>
      <div className="grid grid-2" style={{ gap: 22, alignItems: 'stretch' }}>
        {/* Left Visual Card */}
        <div
          className="card"
          style={{
            padding: 0,
            overflow: 'hidden',
            display: 'flex',
            flexDirection: 'column',
            justifyContent: 'space-between',
          }}
        >
          <div style={{ height: 210, overflow: 'hidden' }}>
            <img
              src="/images/rest-spice.jpg"
              alt="Tomato Live fresh dishes"
              style={{ width: '100%', height: '100%', objectFit: 'cover' }}
            />
          </div>
          <div style={{ padding: 20, display: 'flex', flexDirection: 'column', gap: 10 }}>
            <span className="badge badge-green" style={{ alignSelf: 'flex-start' }}>
              <ShieldCheck size={13} /> Spring Security + JWT RBAC
            </span>
            <h2 style={{ margin: 0, fontSize: '1.2rem', fontWeight: 800 }}>
              One Platform. Four Real-Time Roles.
            </h2>
            <p style={{ margin: 0, fontSize: '0.84rem', color: 'var(--muted)', lineHeight: 1.55 }}>
              Sign in or register as a <strong>Customer</strong>, <strong>Restaurant</strong>, or{' '}
              <strong>Rider</strong>. Passwords are BCrypt-hashed on the backend and authenticated via HMAC-signed JWT tokens.
            </p>
            <div className="alert-info" style={{ marginTop: 4 }}>
              <Info size={16} style={{ flexShrink: 0 }} />
              <span style={{ fontSize: '0.78rem' }}>
                Running locally with <code>local</code> profile? Demo usernames <code>customer_demo</code>,{' '}
                <code>restaurant_demo</code>, <code>rider_demo</code>, and <code>admin_demo</code> are seeded (credentials documented in <code>README.md</code>).
              </span>
            </div>
          </div>
        </div>

        {/* Right Auth Form */}
        <div className="card" style={{ padding: 24 }}>
          <div style={{ display: 'flex', gap: 6, marginBottom: 18, background: '#f5f5f4', padding: 4, borderRadius: 10 }}>
            <button
              type="button"
              className={`btn btn-sm ${mode === 'login' ? 'btn-primary' : 'btn-ghost'}`}
              style={{ flex: 1 }}
              onClick={() => {
                setMode('login');
                setError(null);
              }}
            >
              <LogIn size={14} /> Sign In
            </button>
            <button
              type="button"
              className={`btn btn-sm ${mode === 'register' ? 'btn-primary' : 'btn-ghost'}`}
              style={{ flex: 1 }}
              onClick={() => {
                setMode('register');
                setError(null);
              }}
            >
              <UserPlus size={14} /> Register
            </button>
          </div>

          <h1 style={{ margin: '0 0 4px', fontSize: '1.3rem', fontWeight: 800 }}>
            {mode === 'login' ? 'Sign in to Tomato Live' : 'Create an Account'}
          </h1>
          <p style={{ margin: '0 0 16px', fontSize: '0.84rem', color: 'var(--muted)' }}>
            {mode === 'login'
              ? 'Enter your username and password to open your dashboard.'
              : 'Choose your role to register directly against /api/auth/register.'}
          </p>

          {error && (
            <div className="alert-error" style={{ marginBottom: 14 }}>
              <AlertCircle size={17} style={{ flexShrink: 0 }} />
              <span>{error}</span>
            </div>
          )}

          <form onSubmit={handleSubmit}>
            <div className="field">
              <label htmlFor="auth-username">Username</label>
              <input
                id="auth-username"
                className="input"
                required
                minLength={3}
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                placeholder="e.g. aarav_customer"
              />
            </div>

            <div className="field">
              <label htmlFor="auth-password">Password</label>
              <input
                id="auth-password"
                type="password"
                className="input"
                required
                minLength={4}
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="Minimum 4 characters"
              />
            </div>

            {mode === 'register' && (
              <>
                <div className="field">
                  <label htmlFor="auth-role">Account Role</label>
                  <select
                    id="auth-role"
                    className="select"
                    value={role}
                    onChange={(e) => setRole(e.target.value as Role)}
                  >
                    <option value="CUSTOMER">Customer (Browse, Order &amp; Track)</option>
                    <option value="RESTAURANT">Restaurant (Manage Menu &amp; Kitchen)</option>
                    <option value="RIDER">Rider (Receive Offers &amp; Deliver)</option>
                  </select>
                </div>

                <div className="field">
                  <label htmlFor="auth-name">Display Name</label>
                  <input
                    id="auth-name"
                    className="input"
                    value={name}
                    onChange={(e) => setName(e.target.value)}
                    placeholder="Full name or kitchen name"
                  />
                </div>

                <div className="grid grid-2" style={{ gap: 10 }}>
                  <div className="field">
                    <label htmlFor="auth-lat">Latitude</label>
                    <input
                      id="auth-lat"
                      type="number"
                      step="0.0001"
                      className="input"
                      value={latitude}
                      onChange={(e) => setLatitude(e.target.value)}
                    />
                  </div>
                  <div className="field">
                    <label htmlFor="auth-lon">Longitude</label>
                    <input
                      id="auth-lon"
                      type="number"
                      step="0.0001"
                      className="input"
                      value={longitude}
                      onChange={(e) => setLongitude(e.target.value)}
                    />
                  </div>
                </div>

                {role === 'RIDER' && (
                  <div className="field">
                    <label htmlFor="auth-capacity">Delivery Capacity</label>
                    <input
                      id="auth-capacity"
                      type="number"
                      min={1}
                      max={5}
                      className="input"
                      value={capacity}
                      onChange={(e) => setCapacity(e.target.value)}
                    />
                  </div>
                )}
              </>
            )}

            <button
              type="submit"
              className="btn btn-primary"
              style={{ width: '100%', marginTop: 6 }}
              disabled={submitting}
            >
              {submitting
                ? 'Authenticating...'
                : mode === 'login'
                  ? 'Sign In'
                  : 'Create Account'}
            </button>
          </form>
        </div>
      </div>
    </div>
  );
};
