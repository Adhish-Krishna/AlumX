import type { ReactNode } from 'react'
import { cn } from '@/lib/utils'
import type { AlumniStatus } from '@/types/api'

const statusStyles: Record<AlumniStatus, string> = {
  FINISHED:
    'bg-emerald-50 text-emerald-700 border-emerald-200 dark:bg-emerald-500/10 dark:text-emerald-400 dark:border-emerald-500/20',
  FAILED:
    'bg-red-50 text-red-700 border-red-200 dark:bg-red-500/10 dark:text-red-400 dark:border-red-500/20',
  PROCESSING:
    'bg-blue-50 text-blue-700 border-blue-200 dark:bg-blue-500/10 dark:text-blue-400 dark:border-blue-500/20',
  SCHEDULED:
    'bg-amber-50 text-amber-700 border-amber-200 dark:bg-amber-500/10 dark:text-amber-400 dark:border-amber-500/20',
  PENDING:
    'bg-zinc-100 text-zinc-700 border-zinc-200 dark:bg-zinc-800 dark:text-zinc-300 dark:border-zinc-700',
}

const statusLabels: Record<AlumniStatus, string> = {
  FINISHED: 'Finished',
  FAILED: 'Failed',
  PROCESSING: 'Processing',
  SCHEDULED: 'Scheduled',
  PENDING: 'Pending',
}

export function StatusBadge({ status }: { status: AlumniStatus }) {
  return (
    <span
      className={cn(
        'inline-flex items-center rounded-full border px-2 py-0.5 text-[11px] font-medium leading-4',
        statusStyles[status],
      )}
    >
      {statusLabels[status]}
    </span>
  )
}

export function Pill({
  children,
  variant = 'neutral',
  className,
}: {
  children: ReactNode
  variant?: 'neutral' | 'amber' | 'blue' | 'lime'
  className?: string
}) {
  const styles = {
    neutral:
      'bg-zinc-100 text-zinc-700 border-zinc-200 dark:bg-[#18181B] dark:text-zinc-300 dark:border-[#27272A]',
    amber:
      'bg-amber-50 text-amber-700 border-amber-200 dark:bg-amber-500/10 dark:text-amber-400 dark:border-amber-500/25',
    blue:
      'bg-blue-50 text-blue-700 border-blue-200 dark:bg-blue-500/10 dark:text-blue-400 dark:border-blue-500/25',
    lime:
      'bg-lime-400/15 text-lime-800 border-lime-500/30 dark:bg-lime-400/10 dark:text-lime-300 dark:border-lime-400/25',
  }
  return (
    <span
      className={cn(
        'inline-flex items-center rounded-full border px-2 py-0.5 text-[11px] font-medium leading-4',
        styles[variant],
        className,
      )}
    >
      {children}
    </span>
  )
}
