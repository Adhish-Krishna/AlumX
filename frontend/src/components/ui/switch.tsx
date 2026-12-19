import { Switch as SwitchPrimitive } from '@animate-ui/react/primitives/radix-ui'
import type { ComponentPropsWithoutRef } from 'react'
import { cn } from '@/lib/utils'

export function Switch({
  className,
  ...props
}: ComponentPropsWithoutRef<typeof SwitchPrimitive.Root>) {
  return (
    <SwitchPrimitive.Root
      className={cn(
        'peer inline-flex h-5 w-9 shrink-0 cursor-pointer items-center justify-start rounded-full border border-transparent bg-zinc-300 p-0.5 transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-lime-600/60 dark:focus-visible:ring-lime-400/70 disabled:cursor-not-allowed disabled:opacity-50 data-[state=checked]:justify-end data-[state=checked]:bg-lime-400 dark:bg-[#27272A] dark:data-[state=checked]:bg-lime-400',
        className,
      )}
      {...props}
    >
      <SwitchPrimitive.Thumb className="pointer-events-none block h-4 w-4 rounded-full bg-white shadow-sm" />
    </SwitchPrimitive.Root>
  )
}
