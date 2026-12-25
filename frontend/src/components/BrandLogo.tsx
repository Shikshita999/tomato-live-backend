import React from 'react';

export const BrandLogo: React.FC<{ size?: number }> = ({ size = 34 }) => (
  <svg width={size} height={size} viewBox="0 0 64 64" fill="none" aria-hidden="true">
    <rect width="64" height="64" rx="16" fill="#E23744" />
    <path
      d="M32 14C34.5 9.5 40 8 43 10.5C40 13.5 36.5 14.5 32 15.5C27.5 14.5 24 13.5 21 10.5C24 8 29.5 9.5 32 14Z"
      fill="#22C55E"
    />
    <circle cx="32" cy="36" r="17" fill="#FFFFFF" />
    <circle cx="32" cy="36" r="11" fill="#E23744" fillOpacity="0.14" />
    <circle cx="32" cy="36" r="5" fill="#16A34A" />
    <path
      d="M22 36C22 30.477 26.477 26 32 26"
      stroke="#E23744"
      strokeWidth="2.8"
      strokeLinecap="round"
    />
  </svg>
);
