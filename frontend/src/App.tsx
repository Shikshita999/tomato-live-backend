import React from 'react';
import { BrowserRouter, Link, Navigate, Route, Routes } from 'react-router-dom';
import { Navbar } from './components/Navbar';
import { AuthProvider } from './context/AuthContext';
import { CartProvider } from './context/CartContext';
import { LocationProvider } from './context/LocationContext';
import { AdminDashboard } from './pages/AdminDashboard';
import { AuthPage } from './pages/AuthPage';
import { CartPage } from './pages/CartPage';
import { CheckoutPage } from './pages/CheckoutPage';
import { CustomerDashboard } from './pages/CustomerDashboard';
import { LandingPage } from './pages/LandingPage';
import { OrderHistoryPage } from './pages/OrderHistoryPage';
import { OrderTrackingPage } from './pages/OrderTrackingPage';
import { ProfilePage } from './pages/ProfilePage';
import { RestaurantDashboard } from './pages/RestaurantDashboard';
import { RestaurantsPage } from './pages/RestaurantsPage';
import { RiderDashboard } from './pages/RiderDashboard';

export const App: React.FC = () => {
  return (
    <AuthProvider>
      <LocationProvider>
        <CartProvider>
          <BrowserRouter>
            <div style={{ minHeight: '100vh', display: 'flex', flexDirection: 'column' }}>
              <Navbar />
              <main style={{ flex: 1 }}>
                <Routes>
                  <Route path="/" element={<LandingPage />} />
                  <Route path="/auth" element={<AuthPage />} />
                  <Route path="/restaurants" element={<RestaurantsPage />} />
                  <Route path="/cart" element={<CartPage />} />
                  <Route path="/checkout" element={<CheckoutPage />} />
                  <Route path="/orders" element={<OrderHistoryPage />} />
                  <Route path="/orders/:id/track" element={<OrderTrackingPage />} />
                  <Route path="/profile" element={<ProfilePage />} />
                  <Route path="/dashboard/customer" element={<CustomerDashboard />} />
                  <Route path="/dashboard/restaurant" element={<RestaurantDashboard />} />
                  <Route path="/dashboard/rider" element={<RiderDashboard />} />
                  <Route path="/dashboard/admin" element={<AdminDashboard />} />
                  <Route path="*" element={<Navigate to="/" replace />} />
                </Routes>
              </main>
              <footer
                style={{
                  borderTop: '1px solid var(--border)',
                  background: '#fff',
                  padding: '22px 0',
                  fontSize: '0.82rem',
                  color: 'var(--muted)',
                }}
              >
                <div
                  className="container"
                  style={{
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'center',
                    flexWrap: 'wrap',
                    gap: 12,
                  }}
                >
                  <div>
                    <strong style={{ color: 'var(--ink)' }}>Tomato Live</strong> — Smart Food Delivery &amp; Real-Time SSE Tracking
                  </div>
                  <div style={{ display: 'flex', gap: 16, flexWrap: 'wrap' }}>
                    <Link to="/restaurants">Restaurants</Link>
                    <Link to="/cart">Cart</Link>
                    <Link to="/orders">Orders</Link>
                    <Link to="/auth">Sign In</Link>
                    <a href="/swagger-ui.html" target="_blank" rel="noreferrer">
                      Swagger API Docs
                    </a>
                  </div>
                </div>
              </footer>
            </div>
          </BrowserRouter>
        </CartProvider>
      </LocationProvider>
    </AuthProvider>
  );
};

export default App;
