import { Tabs as TabsPrimitive } from '@animate-ui/react/primitives/radix-ui'
import type { ComponentPropsWithoutRef } from 'react'
import { ScrollArea } from '@/components/ui/scroll-area'
import { cn } from '@/lib/utils'

export const Tabs = TabsPrimitive.Root

export function TabsList({
  className,
  ...props
}: ComponentPropsWithoutRef<typeof TabsPrimitive.List>) {
  return (
    <ScrollArea orientation="horizontal" className="w-full">
      <TabsPrimitive.List
        className={cn(
          'flex min-w-max items-center gap-5 border-b border-zinc-200 dark:border-[#27272A]',
          className,
        )}
        {...props}
      />
    </ScrollArea>
  )
}

export function TabsTrigger({
  className,
  ...props
}: ComponentPropsWithoutRef<typeof TabsPrimitive.Trigger>) {
  return (
    <TabsPrimitive.Trigger
      className={cn(
        'relative inline-flex items-center gap-2 whitespace-nowrap border-b-2 border-transparent py-2.5 text-xs font-medium text-zinc-500 transition-colors hover:text-zinc-900 data-[state=active]:border-lime-600 data-[state=active]:text-zinc-950 dark:text-[#A1A1AA] dark:hover:text-[#FAFAFA] dark:data-[state=active]:border-lime-400 dark:data-[state=active]:text-[#FAFAFA] cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-lime-600/50 dark:focus-visible:ring-lime-400/60',
        className,
      )}
      {...props}
    />
  )
}

export const TabsContent = TabsPrimitive.Content
