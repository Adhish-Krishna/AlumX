import { Tooltip as TooltipPrimitive } from '@animate-ui/react/primitives/radix-ui'
import { Info } from 'lucide-react'
import { cn } from '@/lib/utils'

export const TooltipProvider = TooltipPrimitive.Provider

export function InfoTip({
  text,
  label = 'More information',
  className,
}: {
  text: string
  label?: string
  className?: string
}) {
  return (
    <TooltipPrimitive.Root delayDuration={120}>
      <TooltipPrimitive.Trigger asChild>
        <span
          role="button"
          tabIndex={0}
          aria-label={label}
          onClick={(e) => e.stopPropagation()}
          onKeyDown={(e) => {
            if (e.key === 'Enter' || e.key === ' ') e.stopPropagation()
          }}
          className={cn(
            'inline-flex h-4 w-4 shrink-0 items-center justify-center rounded-full text-zinc-400 transition-colors hover:text-zinc-700 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-lime-600/60 dark:text-[#71717A] dark:hover:text-zinc-200 dark:focus-visible:ring-lime-400/70 cursor-help',
            className,
          )}
        >
          <Info className="h-3.5 w-3.5" />
        </span>
      </TooltipPrimitive.Trigger>
      <TooltipPrimitive.Portal>
        <TooltipPrimitive.Content
          sideOffset={6}
          className="z-[60] max-w-[240px] rounded-md border border-zinc-200 bg-white px-2.5 py-2 text-[11px] leading-relaxed text-zinc-700 shadow-lg dark:border-[#27272A] dark:bg-[#18181B] dark:text-zinc-200"
        >
          {text}
          <TooltipPrimitive.Arrow className="fill-white dark:fill-[#18181B]" />
        </TooltipPrimitive.Content>
      </TooltipPrimitive.Portal>
    </TooltipPrimitive.Root>
  )
}
