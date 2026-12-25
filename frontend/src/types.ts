export type Role = 'CUSTOMER' | 'RESTAURANT' | 'RIDER' | 'ADMIN';

export type OrderStatus =
  | 'PLACED'
  | 'ACCEPTED'
  | 'READY'
  | 'PICKED_UP'
  | 'DELIVERED'
  | 'CANCELLED';

export type PaymentStatus = 'PENDING' | 'PAID' | 'FAILED';

export interface AuthResponse {
  token: string;
  username: string;
  role: Role;
  actorId: string;
  expiresInMs: number;
}

export interface Restaurant {
  id: string;
  name: string;
  cuisine?: string;
  rating?: number;
  priceForTwo?: number;
  areaName?: string;
  imageUrl?: string;
  demoData?: boolean;
  latitude: number;
  longitude: number;
  avgPrepMinutes: number;
  active: boolean;
}

export interface MenuItem {
  id: string;
  restaurantId: string;
  name: string;
  description: string;
  category: string;
  price: number;
  rating?: number;
  veg: boolean;
  available: boolean;
  demoData?: boolean;
  imageUrl?: string;
}

export interface TopDish {
  id: string;
  restaurantId: string;
  restaurantName: string;
  name: string;
  description: string;
  category: string;
  price: number;
  rating: number;
  veg: boolean;
  demoData: boolean;
  imageUrl?: string;
}

export interface Order {
  id: string;
  customer_id: string;
  restaurant_id: string;
  rider_id: string | null;
  status: OrderStatus;
  payment_status: PaymentStatus;
  amount: number;
  delivery_latitude: number;
  delivery_longitude: number;
  items_summary?: string;
  estimated_prep_minutes: number;
  cancel_reason?: string;
  created_at: string;
  accepted_at?: string;
  ready_at?: string;
  assigned_at?: string;
  picked_up_at?: string;
  delivered_at?: string;
  cancelled_at?: string;
  paid_at?: string;
}

export interface OrderHistoryEntry {
  id: string;
  orderId: string;
  fromStatus: OrderStatus | null;
  toStatus: OrderStatus;
  changedBy: string;
  reason?: string;
  changedAt: string;
}

export interface TrackingSnapshot {
  order_id: string;
  status: OrderStatus;
  payment_status: PaymentStatus;
  rider_id: string | null;
  rider_latitude: number | null;
  rider_longitude: number | null;
  eta_minutes: number | null;
  eta_note: string;
  timestamp: string;
}

export interface SupportAskResponse {
  order_id: string;
  status: OrderStatus;
  payment_status: PaymentStatus;
  delay_reason:
    | 'ON_TIME'
    | 'RESTAURANT_DELAY'
    | 'RIDER_UNAVAILABLE'
    | 'PAYMENT_PENDING'
    | 'TRAFFIC_DELAY'
    | 'DELIVERED'
    | 'CANCELLED';
  answer: string;
  rider_id: string | null;
  rider_location: { latitude: number; longitude: number } | null;
  eta_minutes: number | null;
}

export interface RiderOffer {
  offer_id: string;
  order_id: string;
  expires_at: string;
  distance_km: number;
  batch_bonus: boolean;
}

export interface RiderProfile {
  id: string;
  name: string;
  status: 'ONLINE' | 'OFFLINE';
  latitude: number | null;
  longitude: number | null;
  capacity: number;
  activeOrdersCount: number;
  lastLocationAt: string | null;
}

export interface AdminUserSummary {
  id: string;
  username: string;
  role: Role;
  actorId: string;
  createdAt: string;
}

export interface AdminOrderSummary {
  id: string;
  customerId: string;
  restaurantId: string;
  riderId: string | null;
  status: OrderStatus;
  paymentStatus: PaymentStatus;
  amount: number;
  createdAt: string;
}

export interface AdminOverview {
  total_orders: number;
  total_users?: number;
  total_customers: number;
  total_restaurants: number;
  total_riders: number;
  online_riders: number;
  dispatch_queue_depth: number;
  gross_order_value: number;
  order_status_breakdown: Record<string, number>;
  riders: RiderProfile[];
  restaurants?: Restaurant[];
  users?: AdminUserSummary[];
  recent_orders?: AdminOrderSummary[];
}

export interface UserProfile {
  user_id: string;
  username: string;
  role: Role;
  actor_id: string;
  name?: string;
  phone?: string;
  latitude?: number;
  longitude?: number;
  avg_prep_minutes?: number;
  status?: string;
  capacity?: number;
  active_orders_count?: number;
}
