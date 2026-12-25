import React from 'react';
import { OrderStatus, PaymentStatus } from '../types';

export const OrderStatusBadge: React.FC<{ status: OrderStatus }> = ({ status }) => {
  const cls =
    status === 'DELIVERED'
      ? 'badge-green'
      : status === 'CANCELLED'
        ? 'badge-red'
        : status === 'READY' || status === 'PICKED_UP'
          ? 'badge-amber'
          : 'badge-neutral';
  return <span className={`badge ${cls}`}>{status.replace('_', ' ')}</span>;
};

export const PaymentStatusBadge: React.FC<{ status: PaymentStatus }> = ({ status }) => {
  const cls =
    status === 'PAID'
      ? 'badge-green'
      : status === 'FAILED'
        ? 'badge-red'
        : 'badge-amber';
  return <span className={`badge ${cls}`}>Payment: {status}</span>;
};
