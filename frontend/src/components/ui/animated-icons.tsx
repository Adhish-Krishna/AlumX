import { AnimateIcon, useAnimateIconContext } from '@animate-ui/react/icons'
import {
  Check as LucideCheck,
  ChevronLeft as LucideChevronLeft,
  ChevronRight as LucideChevronRight,
  Copy as LucideCopy,
  Download as LucideDownload,
  ExternalLink as LucideExternalLink,
  Laptop as LucideLaptop,
  LogOut as LucideLogOut,
  Menu as LucideMenu,
  Moon as LucideMoon,
  Pencil as LucidePencil,
  Plus as LucidePlus,
  PlusCircle as LucidePlusCircle,
  RotateCcw as LucideRotateCcw,
  Search as LucideSearch,
  Settings as LucideSettings,
  Sun as LucideSun,
  Trash2 as LucideTrash2,
  UserCheck as LucideUserCheck,
  Users as LucideUsers,
  X as LucideX,
  type LucideIcon,
} from 'lucide-react'
import { motion, type TargetAndTransition } from 'motion/react'
import type { ComponentPropsWithoutRef } from 'react'

type MotionPreset = {
  hover: TargetAndTransition
  tap?: TargetAndTransition
}

function createAnimatedIcon(Icon: LucideIcon, preset: MotionPreset, displayName: string) {
  function Inner({ className }: { className?: string }) {
    const ctx = useAnimateIconContext()
    const isActive = ctx.active || Boolean(ctx.animate)
    return (
      <motion.span
        className="inline-flex shrink-0 items-center justify-center"
        animate={isActive ? preset.hover : { scale: 1, rotate: 0, x: 0, y: 0 }}
        whileHover={preset.hover}
        whileTap={preset.tap ?? { scale: 0.9 }}
        transition={{ type: 'spring', stiffness: 460, damping: 26, mass: 0.7 }}
      >
        <Icon className={className} />
      </motion.span>
    )
  }

  function AnimatedLucideIcon({
    className,
    animateOnHover = true,
    ...props
  }: ComponentPropsWithoutRef<'span'> & {
    className?: string
    animateOnHover?: boolean
  }) {
    return (
      <AnimateIcon animateOnHover={animateOnHover} asChild>
        <span className="inline-flex shrink-0 items-center justify-center" {...props}>
          <Inner className={className} />
        </span>
      </AnimateIcon>
    )
  }

  AnimatedLucideIcon.displayName = displayName
  return AnimatedLucideIcon
}

export const Check = createAnimatedIcon(LucideCheck, { hover: { scale: 1.15 } }, 'AnimatedCheck')
export const ChevronLeft = createAnimatedIcon(
  LucideChevronLeft,
  { hover: { x: -2 } },
  'AnimatedChevronLeft',
)
export const ChevronRight = createAnimatedIcon(
  LucideChevronRight,
  { hover: { x: 2 } },
  'AnimatedChevronRight',
)
export const Copy = createAnimatedIcon(LucideCopy, { hover: { scale: 1.1, y: -1 } }, 'AnimatedCopy')
export const Download = createAnimatedIcon(
  LucideDownload,
  { hover: { y: 2 } },
  'AnimatedDownload',
)
export const ExternalLink = createAnimatedIcon(
  LucideExternalLink,
  { hover: { x: 1.5, y: -1.5 } },
  'AnimatedExternalLink',
)
export const Laptop = createAnimatedIcon(LucideLaptop, { hover: { y: -1.5 } }, 'AnimatedLaptop')
export const LogOut = createAnimatedIcon(LucideLogOut, { hover: { x: 2 } }, 'AnimatedLogOut')
export const Menu = createAnimatedIcon(LucideMenu, { hover: { scale: 1.1 } }, 'AnimatedMenu')
export const Moon = createAnimatedIcon(LucideMoon, { hover: { rotate: -15 } }, 'AnimatedMoon')
export const Pencil = createAnimatedIcon(
  LucidePencil,
  { hover: { rotate: -12, scale: 1.08 } },
  'AnimatedPencil',
)
export const Plus = createAnimatedIcon(LucidePlus, { hover: { rotate: 90 } }, 'AnimatedPlus')
export const PlusCircle = createAnimatedIcon(
  LucidePlusCircle,
  { hover: { rotate: 90 } },
  'AnimatedPlusCircle',
)
export const RotateCcw = createAnimatedIcon(
  LucideRotateCcw,
  { hover: { rotate: -45 } },
  'AnimatedRotateCcw',
)
export const Search = createAnimatedIcon(
  LucideSearch,
  { hover: { scale: 1.12, rotate: -6 } },
  'AnimatedSearch',
)
export const Settings = createAnimatedIcon(
  LucideSettings,
  { hover: { rotate: 45 } },
  'AnimatedSettings',
)
export const Sun = createAnimatedIcon(LucideSun, { hover: { rotate: 45 } }, 'AnimatedSun')
export const Trash2 = createAnimatedIcon(
  LucideTrash2,
  { hover: { rotate: -10, scale: 1.08 } },
  'AnimatedTrash2',
)
export const UserCheck = createAnimatedIcon(
  LucideUserCheck,
  { hover: { scale: 1.1 } },
  'AnimatedUserCheck',
)
export const Users = createAnimatedIcon(LucideUsers, { hover: { scale: 1.08 } }, 'AnimatedUsers')
export const X = createAnimatedIcon(LucideX, { hover: { rotate: 90 } }, 'AnimatedX')
