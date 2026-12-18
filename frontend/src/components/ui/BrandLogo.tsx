import { useId } from 'react'

export function BrandLogo({ className = 'h-7 w-7 shrink-0' }: { className?: string }) {
  const gradId = useId()

  return (
    <svg
      xmlns="http://www.w3.org/2000/svg"
      viewBox="0 0 32 32"
      fill="none"
      aria-hidden="true"
      className={className}
    >
      <defs>
        <linearGradient id={gradId} x1="0" y1="0" x2="32" y2="32" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stopColor="#18181B" />
          <stop offset="100%" stopColor="#09090B" />
        </linearGradient>
      </defs>
      <rect
        x="0.75"
        y="0.75"
        width="30.5"
        height="30.5"
        rx="8"
        fill={`url(#${gradId})`}
        stroke="#27272A"
        strokeWidth="1.5"
      />
      <path
        d="M14.5 7.5H10C8.343 7.5 7 8.843 7 10.5V22C7 23.657 8.343 25 10 25H21.5C23.157 25 24.5 23.657 24.5 22V17.5"
        stroke="#4D7C0F"
        strokeWidth="2"
        strokeLinecap="round"
      />
      <circle cx="13.5" cy="14.25" r="2.25" fill="#A3E635" />
      <path
        d="M10.25 21C10.25 19.205 11.705 17.75 13.5 17.75C15.295 17.75 16.75 19.205 16.75 21"
        stroke="#A3E635"
        strokeWidth="2"
        strokeLinecap="round"
      />
      <path
        d="M18.5 13.5L25 7M25 7H20M25 7V12"
        stroke="#D9F99D"
        strokeWidth="2.4"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </svg>
  )
}
