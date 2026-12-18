import { cva, type VariantProps } from 'class-variance-authority'
import type { ButtonHTMLAttributes } from 'react'
import { cn } from '@/lib/utils'

const buttonVariants = cva(
  'inline-flex items-center justify-center gap-1.5 rounded-md text-xs font-medium transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-lime-400 focus-visible:ring-offset-1 disabled:pointer-events-none disabled:opacity-50 cursor-pointer',
  {
    variants: {
      variant: {
        primary: 'bg-lime-400 text-zinc-950 font-semibold hover:bg-lime-300 border border-lime-400',
        outline:
          'bg-zinc-100 text-zinc-900 border border-zinc-200 hover:bg-zinc-200/70 dark:bg-[#18181B] dark:text-[#FAFAFA] dark:border-[#27272A] dark:hover:border-[#3F3F46] dark:hover:bg-[#1F1F23]',
        ghost:
          'text-zinc-600 hover:bg-zinc-100 hover:text-zinc-900 dark:text-zinc-400 dark:hover:bg-[#18181B] dark:hover:text-[#FAFAFA]',
        destructive:
          'bg-red-600 text-white hover:bg-red-700 border border-red-600',
        destructiveGhost:
          'text-red-600 hover:bg-red-50 dark:text-red-400 dark:hover:bg-red-500/10',
      },
      size: {
        sm: 'h-7 px-2.5 text-xs',
        md: 'h-8 px-3 text-xs',
        lg: 'h-9 px-4 text-sm',
        icon: 'h-7 w-7',
      },
    },
    defaultVariants: {
      variant: 'primary',
      size: 'md',
    },
  },
)

export interface ButtonProps
  extends ButtonHTMLAttributes<HTMLButtonElement>,
    VariantProps<typeof buttonVariants> {}

export function Button({ className, variant, size, ...props }: ButtonProps) {
  return <button className={cn(buttonVariants({ variant, size }), className)} {...props} />
}
