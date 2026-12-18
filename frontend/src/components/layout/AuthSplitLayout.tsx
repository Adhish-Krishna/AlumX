import type { ReactNode } from 'react'
import { BrandLogo } from '@/components/ui/BrandLogo'
import { BrandWordmark } from '@/components/ui/BrandWordmark'

export function AuthSplitLayout({ children }: { children: ReactNode }) {
  return (
    <div className="flex min-h-screen items-center justify-center bg-zinc-50 px-4 py-6 dark:bg-[#09090B]">
      <div className="grid w-full max-w-[840px] grid-cols-1 overflow-hidden rounded-2xl border border-zinc-200 bg-white md:h-[540px] md:grid-cols-2 dark:border-[#27272A] dark:bg-[#111113]">
        <div className="flex flex-col items-center justify-center border-b border-zinc-200 bg-zinc-950 px-8 py-10 text-center md:border-b-0 md:border-r dark:border-[#27272A] dark:bg-[#0C0C0E]">
          <BrandLogo className="h-20 w-20 shrink-0" />
          <BrandWordmark onDark className="mt-5 h-9 w-auto" />
          <p className="mt-2 max-w-[250px] text-xs leading-relaxed text-zinc-400">
            Alumni LinkedIn profile scraping &amp; data collection
          </p>
        </div>

        <div className="flex min-h-0 flex-col overflow-y-auto p-6 sm:p-8">
          <div className="my-auto">{children}</div>
        </div>
      </div>
    </div>
  )
}
