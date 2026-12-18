import * as TabsPrimitive from '@radix-ui/react-tabs'
import type { ComponentPropsWithoutRef } from 'react'
import { cn } from '@/lib/utils'

export const Tabs = TabsPrimitive.Root

export function TabsList({
  className,
  ...props
}: ComponentPropsWithoutRef<typeof TabsPrimitive.List>) {
  return (
    <TabsPrimitive.List
      className={cn(
        'flex items-center gap-5 border-b border-zinc-200 dark:border-[#27272A] overflow-x-auto',
        className,
      )}
      {...props}
    />
  )
}

export function TabsTrigger({
  className,
  ...props
}: ComponentPropsWithoutRef<typeof TabsPrimitive.Trigger>) {
  return (
    <TabsPrimitive.Trigger
      className={cn(
        'inline-flex items-center gap-2 whitespace-nowrap border-b-2 border-transparent py-2.5 text-xs font-medium text-zinc-500 transition-colors hover:text-zinc-900 data-[state=active]:border-lime-500 data-[state=active]:text-zinc-950 dark:text-[#A1A1AA] dark:hover:text-[#FAFAFA] dark:data-[state=active]:border-lime-400 dark:data-[state=active]:text-[#FAFAFA] cursor-pointer',
        className,
      )}
      {...props}
    />
  )
}

export const TabsContent = TabsPrimitive.Content
