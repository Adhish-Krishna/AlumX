import { motion, useReducedMotion } from 'motion/react'
import { BrandLogo } from '@/components/ui/BrandLogo'
import { cn } from '@/lib/utils'

interface AppLoaderProps {
  label?: string
  size?: 'sm' | 'md' | 'lg'
  fullScreen?: boolean
  className?: string
}

export function AppLoader({
  label = 'Loading...',
  size = 'md',
  fullScreen = false,
  className,
}: AppLoaderProps) {
  const reducedMotion = useReducedMotion()
  const badgeSize = size === 'lg' ? 'h-12 w-12 rounded-xl' : size === 'sm' ? 'h-9 w-9 rounded-lg' : 'h-10 w-10 rounded-[10px]'
  const logoSize = size === 'lg' ? 'h-7 w-7' : size === 'sm' ? 'h-5 w-5' : 'h-6 w-6'
  const barWidth = size === 'lg' ? 'w-32' : size === 'sm' ? 'w-20' : 'w-28'

  const content = (
    <div
      role="status"
      aria-live="polite"
      className={cn('flex flex-col items-center justify-center gap-3.5', className)}
    >
      <div
        className={cn(
          'flex items-center justify-center border border-zinc-200 bg-zinc-50 dark:border-[#27272A] dark:bg-[#111113]',
          badgeSize,
        )}
      >
        <BrandLogo className={logoSize} />
      </div>

      <div
        aria-hidden="true"
        className={cn(
          'relative h-[2px] overflow-hidden rounded-full bg-zinc-200 dark:bg-[#27272A]',
          barWidth,
        )}
      >
        {reducedMotion ? (
          <div className="h-full w-3/5 rounded-full bg-lime-600 dark:bg-lime-400" />
        ) : (
          <motion.div
            className="absolute inset-y-0 left-0 w-2/5 rounded-full bg-lime-600 dark:bg-lime-400"
            initial={{ x: '-100%' }}
            animate={{ x: '250%' }}
            transition={{ duration: 1.15, repeat: Infinity, ease: [0.4, 0, 0.2, 1] }}
          />
        )}
      </div>

      {label && (
        <span className="text-[12px] font-medium tracking-tight text-zinc-500 dark:text-[#A1A1AA]">
          {label}
        </span>
      )}
    </div>
  )

  if (fullScreen) {
    return (
      <div className="fixed inset-0 z-50 flex items-center justify-center bg-white dark:bg-[#09090B]">
        {content}
      </div>
    )
  }

  return content
}

export function TableSkeleton({ rows = 5, cols = 6 }: { rows?: number; cols?: number }) {
  return (
    <>
      {Array.from({ length: rows }).map((_, rowIdx) => (
        <tr
          key={rowIdx}
          aria-hidden="true"
          className="border-b border-zinc-200 last:border-b-0 dark:border-[#27272A]"
        >
          {Array.from({ length: cols }).map((__, colIdx) => (
            <td key={colIdx} className="px-4 py-3.5">
              <div
                className={cn(
                  'h-3.5 rounded bg-zinc-200/80 dark:bg-[#18181B]',
                  colIdx === 0 ? 'w-4' : colIdx === 1 ? 'w-40' : 'w-20',
                )}
              >
                <motion.div
                  className="h-full w-full rounded bg-zinc-300/60 dark:bg-[#27272A]"
                  animate={{ opacity: [0.35, 0.85, 0.35] }}
                  transition={{
                    duration: 1.25,
                    repeat: Infinity,
                    ease: 'easeInOut',
                    delay: rowIdx * 0.08,
                  }}
                />
              </div>
            </td>
          ))}
        </tr>
      ))}
    </>
  )
}
