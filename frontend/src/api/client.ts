import {
  AdminOverview,
  AuthResponse,
  MenuItem,
  Order,
  OrderHistoryEntry,
  OrderStatus,
  Restaurant,
  RiderOffer,
  RiderProfile,
  Role,
  SupportAskResponse,
  TopDish,
  TrackingSnapshot,
  UserProfile,
} from '../types';

export const API_BASE = import.meta.env.VITE_API_BASE ?? '';

export class ApiError extends Error {
  status: number;
  code: string;

  constructor(status: number, code: string, message: string) {
    super(message);
    this.status = status;
    this.code = code;
  }
}

async function request<T>(
  path: string,
  options: RequestInit = {},
  token?: string | null
): Promise<T> {
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    ...((options.headers as Record<string, string>) || {}),
  };
  if (token) {
    headers['Authorization'] = `Bearer ${token}`;
  }

  let res: Response;
  try {
    res = await fetch(`${API_BASE}${path}`, {
      ...options,
      headers,
    });
  } catch {
    throw new ApiError(
      0,
      'NETWORK_ERROR',
      'Unable to connect to the Tomato Live backend. Ensure the server is running.'
    );
  }

  if (res.status === 204) {
    return undefined as T;
  }

  const text = await res.text();
  let data: Record<string, unknown> = {};
  try {
    data = text ? JSON.parse(text) : {};
  } catch {
    data = { message: text };
  }

  if (!res.ok) {
    let message = String(data.message || res.statusText || 'Request failed');
    if (data.details && typeof data.details === 'object') {
      const detailPairs = Object.entries(data.details as Record<string, string>)
        .map(([k, v]) => `${k}: ${v}`)
        .join('; ');
      if (detailPairs) {
        message = `${message} (${detailPairs})`;
      }
    }
    if (
      res.status >= 500 &&
      (!data.code || data.code === 'HTTP_500') &&
      message.trim().toLowerCase() === 'internal server error'
    ) {
      message =
        'Backend API did not respond (port 8080 may be stopped). Start Spring Boot with the local profile.';
    }
    throw new ApiError(res.status, String(data.code || `HTTP_${res.status}`), message);
  }
  return data as T;
}

export const api = {
  // Auth
  login: (username: string, password: string) =>
    request<AuthResponse>('/api/auth/login', {
      method: 'POST',
      body: JSON.stringify({ username, password }),
    }),

  register: (payload: {
    username: string;
    password: string;
    role: Role;
    name?: string;
    latitude?: number;
    longitude?: number;
    capacity?: number;
  }) =>
    request<AuthResponse>('/api/auth/register', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  // Catalog
  listRestaurants: (params?: { q?: string; cuisine?: string; sort?: string }) => {
    const sp = new URLSearchParams();
    if (params?.q) sp.set('q', params.q);
    if (params?.cuisine && params.cuisine !== 'All') sp.set('cuisine', params.cuisine);
    if (params?.sort) sp.set('sort', params.sort);
    const qs = sp.toString();
    return request<Restaurant[]>(`/api/restaurants${qs ? `?${qs}` : ''}`);
  },

  getTopDishes: (params?: { q?: string; category?: string; limit?: number }) => {
    const sp = new URLSearchParams();
    if (params?.q) sp.set('q', params.q);
    if (params?.category && params.category !== 'All') sp.set('category', params.category);
    if (params?.limit) sp.set('limit', String(params.limit));
    const qs = sp.toString();
    return request<TopDish[]>(`/api/dishes/top${qs ? `?${qs}` : ''}`);
  },

  getMenu: (restaurantId: string) =>
    request<MenuItem[]>(`/api/restaurants/${encodeURIComponent(restaurantId)}/menu`),

  addMenuItem: (
    restaurantId: string,
    payload: {
      name: string;
      description?: string;
      category?: string;
      price: number;
      veg: boolean;
      imageUrl?: string;
    },
    token: string
  ) =>
    request<MenuItem>(
      `/api/restaurants/${encodeURIComponent(restaurantId)}/menu`,
      { method: 'POST', body: JSON.stringify(payload) },
      token
    ),

  // Orders
  createOrder: (
    payload: {
      customer_id: string;
      restaurant_id: string;
      amount: number;
      delivery_latitude: number;
      delivery_longitude: number;
      items_summary: string;
    },
    idempotencyKey: string,
    token: string
  ) =>
    request<Order>(
      '/api/orders',
      {
        method: 'POST',
        headers: { 'Idempotency-Key': idempotencyKey },
        body: JSON.stringify(payload),
      },
      token
    ),

  listOrders: (token: string) => request<Order[]>('/api/orders', {}, token),

  getOrder: (orderId: string, token: string) =>
    request<Order>(`/api/orders/${encodeURIComponent(orderId)}`, {}, token),

  getOrderHistory: (orderId: string, token: string) =>
    request<OrderHistoryEntry[]>(`/api/orders/${encodeURIComponent(orderId)}/history`, {}, token),

  updateOrderStatus: (orderId: string, status: OrderStatus, token: string, reason?: string) =>
    request<Order>(
      `/api/orders/${encodeURIComponent(orderId)}/status`,
      { method: 'POST', body: JSON.stringify({ status, reason }) },
      token
    ),

  getTrackingSnapshot: (orderId: string, token: string) =>
    request<TrackingSnapshot>(`/api/orders/${encodeURIComponent(orderId)}/track/snapshot`, {}, token),

  // Riders
  getRiderProfile: (riderId: string, token: string) =>
    request<RiderProfile>(`/api/riders/${encodeURIComponent(riderId)}`, {}, token),

  updateRiderLocation: (riderId: string, latitude: number, longitude: number, token: string) =>
    request(
      `/api/riders/${encodeURIComponent(riderId)}/location`,
      { method: 'POST', body: JSON.stringify({ latitude, longitude }) },
      token
    ),

  getRiderOffers: (riderId: string, token: string) =>
    request<{ offers: RiderOffer[] }>(`/api/riders/${encodeURIComponent(riderId)}/offers`, {}, token),

  acceptOffer: (riderId: string, offerId: string, token: string) =>
    request(
      `/api/riders/${encodeURIComponent(riderId)}/offers/${encodeURIComponent(offerId)}/accept`,
      { method: 'POST', body: '{}' },
      token
    ),

  rejectOffer: (riderId: string, offerId: string, token: string) =>
    request<void>(
      `/api/riders/${encodeURIComponent(riderId)}/offers/${encodeURIComponent(offerId)}/reject`,
      { method: 'POST', body: '{}' },
      token
    ),

  // AI Support
  askSupport: (orderId: string, question: string, token: string) =>
    request<SupportAskResponse>(
      '/api/support/ask',
      { method: 'POST', body: JSON.stringify({ order_id: orderId, question }) },
      token
    ),

  // Profile & Admin
  getProfile: (token: string) => request<UserProfile>('/api/profile', {}, token),

  updateProfile: (
    payload: { name?: string; phone?: string; latitude?: number; longitude?: number },
    token: string
  ) =>
    request<UserProfile>(
      '/api/profile',
      { method: 'PUT', body: JSON.stringify(payload) },
      token
    ),

  getAdminOverview: (token: string) => request<AdminOverview>('/api/admin/overview', {}, token),

  getEvalAudit: () => request<Record<string, unknown>>('/api/eval/audit'),
};
