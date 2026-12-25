import React, { useState } from 'react';
import { Link, NavLink, useNavigate } from 'react-router-dom';
import {
  ClipboardList,
  LayoutDashboard,
  LogOut,
  MapPin,
  Menu,
  ShoppingBag,
  Store,
  User,
  X,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { useCart } from '../context/CartContext';
import { DELIVERY_AREAS, useLocationArea } from '../context/LocationContext';
import { BrandLogo } from './BrandLogo';

export const Navbar: React.FC = () => {
  const { token, username, role, logout } = useAuth();
  const { totalItems } = useCart();
  const { area, setAreaById } = useLocationArea();
  const navigate = useNavigate();
  const [mobileOpen, setMobileOpen] = useState(false);

  const dashboardPath =
    role === 'RESTAURANT'
      ? '/dashboard/restaurant'
      : role === 'RIDER'
        ? '/dashboard/rider'
        : role === 'ADMIN'
          ? '/dashboard/admin'
          : '/dashboard/customer';

  const handleLogout = () => {
    logout();
    setMobileOpen(false);
    navigate('/auth');
  };

  return (
    <header className="navbar">
      <div className="container navbar-inner">
        <div style={{ display: 'flex', alignItems: 'center', gap: 12 }}>
          <Link to="/" className="brand" onClick={() => setMobileOpen(false)}>
            <BrandLogo size={30} />
            <span>Tomato Live</span>
            <span className="brand-pill">Live</span>
          </Link>

          <div className="location-picker" title="Select delivery neighborhood">
            <MapPin size={14} color="#e23744" />
            <select
              aria-label="Delivery location"
              value={area.id}
              onChange={(e) => setAreaById(e.target.value)}
            >
              {DELIVERY_AREAS.map((a) => (
                <option key={a.id} value={a.id}>
                  {a.label}
                </option>
              ))}
            </select>
          </div>
        </div>

        <nav className={`nav-links ${mobileOpen ? 'open' : ''}`}>
          <NavLink
            to="/restaurants"
            className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
            onClick={() => setMobileOpen(false)}
          >
            <Store size={15} /> Restaurants
          </NavLink>

          {token && (
            <>
              <NavLink
                to={dashboardPath}
                className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
                onClick={() => setMobileOpen(false)}
              >
                <LayoutDashboard size={15} /> Dashboard
              </NavLink>
              <NavLink
                to="/orders"
                className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
                onClick={() => setMobileOpen(false)}
              >
                <ClipboardList size={15} /> Orders
              </NavLink>
              <NavLink
                to="/profile"
                className={({ isActive }) => `nav-link ${isActive ? 'active' : ''}`}
                onClick={() => setMobileOpen(false)}
              >
                <User size={15} /> {username}
              </NavLink>
            </>
          )}

          <a
            href="/swagger-ui.html"
            target="_blank"
            rel="noreferrer"
            className="nav-link"
            onClick={() => setMobileOpen(false)}
          >
            API Docs
          </a>
        </nav>

        <div className="nav-actions">
          <Link
            to="/cart"
            className="btn btn-outline btn-sm"
            aria-label="Shopping Cart"
            onClick={() => setMobileOpen(false)}
          >
            <ShoppingBag size={15} />
            <span>Cart</span>
            {totalItems > 0 && <span className="badge badge-red">{totalItems}</span>}
          </Link>

          {token ? (
            <button type="button" className="btn btn-ghost btn-sm" onClick={handleLogout}>
              <LogOut size={15} /> Logout
            </button>
          ) : (
            <Link
              to="/auth"
              className="btn btn-primary btn-sm"
              onClick={() => setMobileOpen(false)}
            >
              Sign In
            </Link>
          )}

          <button
            type="button"
            className="btn btn-ghost btn-sm mobile-menu-btn"
            aria-label="Toggle Menu"
            onClick={() => setMobileOpen((o) => !o)}
          >
            {mobileOpen ? <X size={18} /> : <Menu size={18} />}
          </button>
        </div>
      </div>
    </header>
  );
};
