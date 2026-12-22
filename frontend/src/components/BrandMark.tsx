/**
 * 品牌标识（内联 SVG）：渐变圆角方块 + 钥匙图案。
 * 用 useId 生成唯一渐变 id，避免同页多个实例的 SVG defs id 冲突。
 */

import { useId } from 'react';

export function BrandMark({ size = 36, className }: { size?: number; className?: string }) {
  const uid = useId().replace(/:/g, '');
  const gradientId = `kf-brand-${uid}`;
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 48 48"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      className={className}
      aria-hidden="true"
    >
      <defs>
        <linearGradient id={gradientId} x1="4" y1="2" x2="44" y2="46" gradientUnits="userSpaceOnUse">
          <stop stopColor="#6366F1" />
          <stop offset="0.55" stopColor="#4F46E5" />
          <stop offset="1" stopColor="#06B6D4" />
        </linearGradient>
      </defs>
      <rect width="48" height="48" rx="14" fill={`url(#${gradientId})`} />
      <rect
        x="0.75"
        y="0.75"
        width="46.5"
        height="46.5"
        rx="13.25"
        stroke="white"
        strokeOpacity="0.24"
        strokeWidth="1.5"
      />
      <g stroke="#fff" strokeWidth="3.2" strokeLinecap="round" strokeLinejoin="round">
        <circle cx="17" cy="27" r="6.6" />
        <path d="M23.6 27H39" />
        <path d="M31 27v5.2" />
        <path d="M37 27v4.2" />
      </g>
      <path d="M35.5 8.8l1.2 3.3 3.3 1.2-3.3 1.2-1.2 3.3-1.2-3.3-3.3-1.2 3.3-1.2z" fill="#fff" />
    </svg>
  );
}
