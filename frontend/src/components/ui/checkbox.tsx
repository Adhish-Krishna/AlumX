import { Checkbox as CheckboxPrimitive } from '@animate-ui/react/primitives/radix-ui'
import { Check } from 'lucide-react'
import type { ComponentPropsWithoutRef } from 'react'
import { cn } from '@/lib/utils'

export function Checkbox({
  className,
  ...props
}: ComponentPropsWithoutRef<typeof CheckboxPrimitive.Root>) {
  return (
    <CheckboxPrimitive.Root
      className={cn(
        'peer h-4 w-4 shrink-0 rounded-[4px] border border-zinc-300 bg-white transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-lime-600/60 dark:focus-visible:ring-lime-400/70 disabled:cursor-not-allowed disabled:opacity-35 data-[state=checked]:border-lime-500 data-[state=checked]:bg-lime-300 data-[state=checked]:text-zinc-950 dark:border-[#3F3F46] dark:bg-[#18181B] dark:data-[state=checked]:border-lime-400 dark:data-[state=checked]:bg-lime-400 dark:data-[state=checked]:text-zinc-950 cursor-pointer',
        className,
      )}
      {...props}
    >
      <CheckboxPrimitive.Indicator className="flex items-center justify-center text-current">
        <Check className="h-3 w-3 stroke-[2.5]" />
      </CheckboxPrimitive.Indicator>
    </CheckboxPrimitive.Root>
  )
}
