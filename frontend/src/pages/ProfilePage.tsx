import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { AlertCircle, CheckCircle2, Save, User } from 'lucide-react';
import { api, ApiError } from '../api/client';
import { useAuth } from '../context/AuthContext';

export const ProfilePage: React.FC = () => {
  const { token, profile, refreshProfile } = useAuth();
  const [name, setName] = useState('');
  const [phone, setPhone] = useState('');
  const [latitude, setLatitude] = useState('');
  const [longitude, setLongitude] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);

  useEffect(() => {
    if (profile) {
      setName(profile.name || '');
      setPhone(profile.phone || '');
      setLatitude(profile.latitude != null ? String(profile.latitude) : '');
      setLongitude(profile.longitude != null ? String(profile.longitude) : '');
    }
  }, [profile]);

  if (!token || !profile) {
    return (
      <div className="container page-enter" style={{ padding: '60px 20px', maxWidth: 520 }}>
        <div className="card" style={{ textAlign: 'center', padding: 40 }}>
          <h1 style={{ margin: '0 0 10px' }}>Profile</h1>
          <p style={{ color: 'var(--muted)', marginBottom: 18 }}>Sign in to view and manage your profile.</p>
          <Link to="/auth" className="btn btn-primary">Sign In</Link>
        </div>
      </div>
    );
  }

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    setError(null);
    setSuccess(null);
    try {
      await api.updateProfile(
        {
          name: name.trim() || undefined,
          phone: phone.trim() || undefined,
          latitude: latitude ? Number(latitude) : undefined,
          longitude: longitude ? Number(longitude) : undefined,
        },
        token
      );
      await refreshProfile();
      setSuccess('Profile updated in backend database.');
    } catch (err) {
      setError(err instanceof ApiError ? `${err.code}: ${err.message}` : 'Failed to update profile.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="container page-enter" style={{ padding: '26px 18px 54px', maxWidth: 680 }}>
      <div className="section-header">
        <div>
          <h1 className="section-title">Account Profile</h1>
          <p className="section-subtitle">
            Manage your actor details synced with <code>/api/profile</code>.
          </p>
        </div>
      </div>

      {error && (
        <div className="alert-error" style={{ marginBottom: 18 }}>
          <AlertCircle size={18} /> <span>{error}</span>
        </div>
      )}
      {success && (
        <div className="alert-success" style={{ marginBottom: 18 }}>
          <CheckCircle2 size={18} /> <span>{success}</span>
        </div>
      )}

      <div className="card">
        <div style={{ display: 'flex', alignItems: 'center', gap: 14, marginBottom: 22, paddingBottom: 18, borderBottom: '1px solid var(--border)' }}>
          <div style={{ width: 52, height: 52, borderRadius: 14, background: 'var(--tomato-soft)', display: 'flex', alignItems: 'center', justifyContent: 'center' }}>
            <User size={26} color="#e23744" />
          </div>
          <div>
            <div style={{ fontWeight: 800, fontSize: '1.15rem' }}>{profile.name || profile.username}</div>
            <div style={{ fontSize: '0.86rem', color: 'var(--muted)' }}>
              Username: <code>{profile.username}</code> · Role: <span className="badge badge-green">{profile.role}</span> · Actor ID: <code>{profile.actor_id}</code>
            </div>
          </div>
        </div>

        <form onSubmit={handleSave}>
          <div className="field">
            <label htmlFor="prof-name">Display Name</label>
            <input id="prof-name" className="input" value={name} onChange={(e) => setName(e.target.value)} />
          </div>

          {profile.role === 'CUSTOMER' && (
            <div className="field">
              <label htmlFor="prof-phone">Phone Number</label>
              <input id="prof-phone" className="input" value={phone} onChange={(e) => setPhone(e.target.value)} placeholder="+91-9876543210" />
            </div>
          )}

          {(profile.role === 'CUSTOMER' || profile.role === 'RESTAURANT') && (
            <div className="grid grid-2" style={{ gap: 12 }}>
              <div className="field">
                <label htmlFor="prof-lat">Default Latitude</label>
                <input id="prof-lat" type="number" step="0.0001" className="input" value={latitude} onChange={(e) => setLatitude(e.target.value)} />
              </div>
              <div className="field">
                <label htmlFor="prof-lon">Default Longitude</label>
                <input id="prof-lon" type="number" step="0.0001" className="input" value={longitude} onChange={(e) => setLongitude(e.target.value)} />
              </div>
            </div>
          )}

          {profile.role === 'RIDER' && (
            <div style={{ padding: 14, borderRadius: 12, background: '#faf9f7', marginBottom: 16, fontSize: '0.9rem' }}>
              Rider Status: <strong>{profile.status}</strong> · Capacity: <strong>{profile.active_orders_count}/{profile.capacity}</strong>
            </div>
          )}

          <button type="submit" className="btn btn-primary" disabled={saving}>
            <Save size={16} /> {saving ? 'Saving...' : 'Save Changes'}
          </button>
        </form>
      </div>
    </div>
  );
};
