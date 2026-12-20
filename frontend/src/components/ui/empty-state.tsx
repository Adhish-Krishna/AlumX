import type { ReactNode } from 'react'
import { cn } from '@/lib/utils'

export type EmptyIllustration =
  | 'profiles'
  | 'needs-review'
  | 'failed'
  | 'search'
  | 'accounts'
  | 'routing'
  | 'notifications'
  | 'workers'

function IllustrationSvg({ kind }: { kind: EmptyIllustration }) {
  switch (kind) {
    case 'profiles':
      return (
        <svg viewBox="0 0 88 88" className="h-20 w-20 text-zinc-900 dark:text-zinc-100" fill="none" aria-hidden="true">
          <rect x="20" y="16" width="42" height="50" rx="6" className="fill-zinc-100 dark:fill-[#18181B]" stroke="currentColor" strokeWidth="1.5" />
          <rect x="14" y="24" width="42" height="50" rx="6" className="fill-white dark:fill-[#111113]" stroke="currentColor" strokeWidth="1.5" />
          <circle cx="29" cy="40" r="6" className="fill-zinc-200 dark:fill-[#27272A]" stroke="currentColor" strokeWidth="1.5" />
          <path d="M21 56c1.5-5 14.5-5 16 0" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" />
          <path d="M40 38h10M40 45h7" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" opacity="0.5" />
          <circle cx="62" cy="56" r="10" className="fill-white dark:fill-[#111113]" stroke="currentColor" strokeWidth="1.5" />
          <path d="M69.5 63.5L76 70" stroke="currentColor" strokeWidth="1.75" strokeLinecap="round" />
          <circle cx="62" cy="56" r="3" className="fill-lime-400" />
        </svg>
      )
    case 'needs-review':
      return (
        <svg viewBox="0 0 88 88" className="h-20 w-20 text-zinc-900 dark:text-zinc-100" fill="none" aria-hidden="true">
          <rect x="18" y="14" width="52" height="60" rx="8" className="fill-zinc-100 dark:fill-[#18181B]" stroke="currentColor" strokeWidth="1.5" />
          <path d="M31 32h26M31 44h18" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" opacity="0.6" />
          <circle cx="58" cy="56" r="11" className="fill-white dark:fill-[#111113]" stroke="currentColor" strokeWidth="1.5" />
          <path d="M53.5 56l3 3 6-6" className="stroke-lime-600 dark:stroke-lime-400" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" />
        </svg>
      )
    case 'failed':
      return (
        <svg viewBox="0 0 88 88" className="h-20 w-20 text-zinc-900 dark:text-zinc-100" fill="none" aria-hidden="true">
          <path d="M44 14l26 10v20c0 17-11 28-26 32-15-4-26-15-26-32V24l26-10z" className="fill-zinc-100 dark:fill-[#18181B]" stroke="currentColor" strokeWidth="1.5" strokeLinejoin="round" />
          <path d="M26 45h9l4-8 6 15 4-7h13" className="stroke-lime-600 dark:stroke-lime-400" strokeWidth="1.75" strokeLinecap="round" strokeLinejoin="round" />
        </svg>
      )
    case 'search':
      return (
        <svg viewBox="0 0 88 88" className="h-20 w-20 text-zinc-900 dark:text-zinc-100" fill="none" aria-hidden="true">
          <circle cx="40" cy="40" r="18" className="fill-zinc-100 dark:fill-[#18181B]" stroke="currentColor" strokeWidth="1.5" />
          <path d="M53 53l16 16" stroke="currentColor" strokeWidth="1.75" strokeLinecap="round" />
          <path d="M33 40h14" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" opacity="0.55" />
          <circle cx="62" cy="24" r="3" className="fill-lime-400" />
        </svg>
      )
    case 'accounts':
      return (
        <svg viewBox="0 0 88 88" className="h-20 w-20 text-zinc-900 dark:text-zinc-100" fill="none" aria-hidden="true">
          <rect x="14" y="22" width="60" height="44" rx="8" className="fill-zinc-100 dark:fill-[#18181B]" stroke="currentColor" strokeWidth="1.5" />
          <circle cx="32" cy="42" r="7" className="fill-white dark:fill-[#111113]" stroke="currentColor" strokeWidth="1.5" />
          <path d="M23 57c1.5-5 16.5-5 18 0" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" />
          <path d="M47 38h17M47 46h12" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" opacity="0.6" />
          <circle cx="66" cy="24" r="5" className="fill-lime-400 stroke-white dark:stroke-[#111113]" strokeWidth="2" />
        </svg>
      )
    case 'routing':
      return (
        <svg viewBox="0 0 88 88" className="h-20 w-20 text-zinc-900 dark:text-zinc-100" fill="none" aria-hidden="true">
          <circle cx="24" cy="44" r="10" className="fill-zinc-100 dark:fill-[#18181B]" stroke="currentColor" strokeWidth="1.5" />
          <circle cx="24" cy="44" r="3.5" className="fill-lime-400" />
          <circle cx="64" cy="44" r="10" className="fill-zinc-100 dark:fill-[#18181B]" stroke="currentColor" strokeWidth="1.5" strokeDasharray="3 3" />
          <path d="M35 38c6-7 12-7 18 0" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" />
          <path d="M49 38h4v-4" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" />
        </svg>
      )
    case 'notifications':
      return (
        <svg viewBox="0 0 88 88" className="h-20 w-20 text-zinc-900 dark:text-zinc-100" fill="none" aria-hidden="true">
          <path d="M28 54V41a16 16 0 1132 0v13l5 7H23l5-7z" className="fill-zinc-100 dark:fill-[#18181B]" stroke="currentColor" strokeWidth="1.5" strokeLinejoin="round" />
          <path d="M39 66a5 5 0 0010 0" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" />
          <path d="M18 35c-2 4-2 9 0 13M70 35c2 4 2 9 0 13" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" opacity="0.35" />
          <circle cx="58" cy="24" r="3.5" className="fill-lime-400" />
        </svg>
      )
    case 'workers':
      return (
        <svg viewBox="0 0 88 88" className="h-20 w-20 text-zinc-900 dark:text-zinc-100" fill="none" aria-hidden="true">
          <rect x="18" y="22" width="52" height="34" rx="5" className="fill-zinc-100 dark:fill-[#18181B]" stroke="currentColor" strokeWidth="1.5" />
          <path d="M12 62h64l-4 6H16l-4-6z" className="fill-white dark:fill-[#111113]" stroke="currentColor" strokeWidth="1.5" strokeLinejoin="round" />
          <path d="M34 39h20" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" opacity="0.5" />
          <circle cx="66" cy="22" r="5" className="fill-lime-400 stroke-white dark:stroke-[#111113]" strokeWidth="2" />
        </svg>
      )
  }
}

export function EmptyState({
  illustration,
  title,
  description,
  action,
  className,
}: {
  illustration: EmptyIllustration
  title: string
  description?: string
  action?: ReactNode
  className?: string
}) {
  return (
    <div className={cn('flex flex-col items-center justify-center px-4 py-12 text-center', className)}>
      <IllustrationSvg kind={illustration} />
      <p className="mt-3 text-sm font-medium text-zinc-900 dark:text-[#FAFAFA]">{title}</p>
      {description && (
        <p className="mt-1 max-w-sm text-xs text-zinc-500 dark:text-[#A1A1AA]">{description}</p>
      )}
      {action && <div className="mt-4">{action}</div>}
    </div>
  )
}
