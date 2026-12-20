import { Dialog as DialogPrimitive } from '@animate-ui/react/primitives/radix-ui'
import type { ReactNode } from 'react'
import { X } from '@/components/ui/animated-icons'
import { ScrollArea } from '@/components/ui/scroll-area'

export const Sheet = DialogPrimitive.Root

export function SheetContent({
  children,
  title,
  subtitle,
}: {
  children: ReactNode
  title: string
  subtitle?: string
}) {
  return (
    <DialogPrimitive.Portal>
      <DialogPrimitive.Overlay className="fixed inset-0 z-50 bg-black/55" />
      <DialogPrimitive.Content className="fixed right-0 top-0 z-50 flex h-full w-full max-w-[480px] flex-col border-l border-zinc-200 bg-white text-zinc-950 shadow-2xl dark:border-[#27272A] dark:bg-[#111113] dark:text-[#FAFAFA]">
        <div className="flex items-start justify-between border-b border-zinc-200 px-5 py-4 dark:border-[#27272A]">
          <div className="min-w-0">
            <DialogPrimitive.Title className="truncate text-base font-semibold tracking-tight">
              {title}
            </DialogPrimitive.Title>
            {subtitle && (
              <DialogPrimitive.Description className="mt-0.5 truncate font-mono text-xs text-zinc-500 dark:text-[#A1A1AA]">
                {subtitle}
              </DialogPrimitive.Description>
            )}
          </div>
          <DialogPrimitive.Close
            aria-label="Close"
            className="rounded p-1 text-zinc-500 hover:bg-zinc-100 hover:text-zinc-900 dark:text-[#A1A1AA] dark:hover:bg-[#18181B] dark:hover:text-[#FAFAFA] cursor-pointer"
          >
            <X className="h-4 w-4" />
          </DialogPrimitive.Close>
        </div>
        <ScrollArea orientation="vertical" className="flex-1" viewportClassName="px-5 py-4">
          {children}
        </ScrollArea>
      </DialogPrimitive.Content>
    </DialogPrimitive.Portal>
  )
}
