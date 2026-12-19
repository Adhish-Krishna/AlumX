import { ChevronDown, ChevronUp } from 'lucide-react'
import { cn } from '@/lib/utils'

interface NumberInputProps {
  id?: string
  value: string
  onChange: (value: string) => void
  min?: number
  max?: number
  step?: number
  placeholder?: string
  disabled?: boolean
  showSteppers?: boolean
  className?: string
  'aria-label'?: string
}

export function NumberInput({
  id,
  value,
  onChange,
  min,
  max,
  step = 1,
  placeholder,
  disabled = false,
  showSteppers = true,
  className,
  'aria-label': ariaLabel,
}: NumberInputProps) {
  const numeric = Number(value)
  const isValid = value.trim() !== '' && Number.isFinite(numeric)

  const clamp = (n: number) => {
    let next = n
    if (min !== undefined && next < min) next = min
    if (max !== undefined && next > max) next = max
    return next
  }

  const nudge = (delta: number) => {
    if (disabled) return
    const base = isValid ? numeric : (min ?? 0)
    onChange(String(clamp(base + delta)))
  }

  const atMin = min !== undefined && isValid && numeric <= min
  const atMax = max !== undefined && isValid && numeric >= max

  return (
    <div
      className={cn(
        'flex h-9 w-full items-stretch overflow-hidden rounded-md border border-zinc-200 bg-zinc-50 transition-colors focus-within:border-lime-600 focus-within:ring-2 focus-within:ring-lime-600/20 dark:border-[#27272A] dark:bg-[#18181B] dark:focus-within:border-lime-400 dark:focus-within:ring-lime-400/20',
        disabled && 'cursor-not-allowed opacity-50',
        className,
      )}
    >
      <input
        id={id}
        type="number"
        inputMode="numeric"
        min={min}
        max={max}
        step={step}
        value={value}
        placeholder={placeholder}
        disabled={disabled}
        aria-label={ariaLabel}
        onChange={(e) => onChange(e.target.value)}
        className="w-full min-w-0 bg-transparent px-3 text-sm text-zinc-950 placeholder:text-zinc-400 focus:outline-none tabular-nums disabled:cursor-not-allowed dark:text-[#FAFAFA] dark:placeholder:text-[#71717A]"
      />
      {showSteppers && (
        <div className="flex w-7 shrink-0 flex-col border-l border-zinc-200 dark:border-[#27272A]">
          <button
            type="button"
            tabIndex={-1}
            disabled={disabled || atMax}
            onClick={() => nudge(step)}
            aria-label="Increase value"
            className="flex flex-1 items-center justify-center border-b border-zinc-200 text-zinc-500 transition-colors hover:bg-zinc-200/70 hover:text-zinc-950 disabled:cursor-not-allowed disabled:opacity-30 dark:border-[#27272A] dark:text-[#A1A1AA] dark:hover:bg-[#27272A] dark:hover:text-[#FAFAFA] cursor-pointer"
          >
            <ChevronUp className="h-3 w-3" />
          </button>
          <button
            type="button"
            tabIndex={-1}
            disabled={disabled || atMin}
            onClick={() => nudge(-step)}
            aria-label="Decrease value"
            className="flex flex-1 items-center justify-center text-zinc-500 transition-colors hover:bg-zinc-200/70 hover:text-zinc-950 disabled:cursor-not-allowed disabled:opacity-30 dark:text-[#A1A1AA] dark:hover:bg-[#27272A] dark:hover:text-[#FAFAFA] cursor-pointer"
          >
            <ChevronDown className="h-3 w-3" />
          </button>
        </div>
      )}
    </div>
  )
}
