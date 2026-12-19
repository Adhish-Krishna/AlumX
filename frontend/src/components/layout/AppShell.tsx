import {
  Bell,
  GitBranch,
  LogOut,
  Menu,
  Moon,
  PlusCircle,
  Settings,
  Sun,
  UserCheck,
  Users,
  X,
} from 'lucide-react'
import { motion } from 'motion/react'
import { useCallback, useEffect, useState, type ReactNode } from 'react'
import { NavLink, useNavigate } from 'react-router-dom'
import { accountsApi, notificationsApi } from '@/api/endpoints'
import { BrandLogo } from '@/components/ui/BrandLogo'
import { BrandWordmark } from '@/components/ui/BrandWordmark'
import { Switch } from '@/components/ui/switch'
import { useAuth } from '@/context/AuthContext'
import { useTheme } from '@/context/ThemeContext'
import { cn } from '@/lib/utils'

const navItems = [
  { to: '/profiles', label: 'Profiles', icon: Users },
  { to: '/ingest', label: 'Add Profiles', icon: PlusCircle },
  { to: '/accounts', label: 'Accounts', icon: UserCheck },
  { to: '/routing', label: 'Account Order', icon: GitBranch },
  { to: '/notifications', label: 'Notifications', icon: Bell },
]

function AnimatedNavItem({
  to,
  label,
  icon: Icon,
  onClick,
  badge,
}: {
  to: string
  label: string
  icon: typeof Users
  onClick: () => void
  badge?: ReactNode
}) {
  return (
    <NavLink
      to={to}
      onClick={onClick}
      className={({ isActive }) =>
        cn(
          'relative flex items-center gap-2.5 rounded-md px-2.5 py-2 text-xs font-medium transition-colors',
          isActive
            ? 'text-zinc-950 dark:text-[#FAFAFA]'
            : 'text-zinc-600 hover:bg-zinc-200/60 hover:text-zinc-950 dark:text-[#A1A1AA] dark:hover:bg-[#18181B]/70 dark:hover:text-[#FAFAFA]',
        )
      }
    >
      {({ isActive }) => (
        <>
          {isActive && (
            <>
              <motion.span
                layoutId="sidebar-active-pill"
                aria-hidden="true"
                className="absolute inset-0 rounded-md bg-white shadow-xs dark:bg-[#18181B]"
                transition={{ type: 'spring', stiffness: 480, damping: 36, mass: 0.8 }}
              />
              <motion.span
                layoutId="sidebar-active-bar"
                aria-hidden="true"
                className="absolute left-0 top-1.5 bottom-1.5 w-[3px] rounded-full bg-lime-600 dark:bg-lime-400"
                transition={{ type: 'spring', stiffness: 480, damping: 36, mass: 0.8 }}
              />
            </>
          )}
          <Icon className="relative z-10 h-4 w-4 shrink-0" />
          <span className="relative z-10 flex-1">{label}</span>
          {badge && <span className="relative z-10">{badge}</span>}
        </>
      )}
    </NavLink>
  )
}

export function AppShell({ children }: { children: ReactNode }) {
  const { theme, toggleTheme } = useTheme()
  const { logout } = useAuth()
  const navigate = useNavigate()
  const [mobileOpen, setMobileOpen] = useState(false)
  const [unreadCount, setUnreadCount] = useState(0)
  const [needsAccountSetup, setNeedsAccountSetup] = useState(false)

  const refreshUnread = useCallback(() => {
    notificationsApi
      .list()
      .then((list) => setUnreadCount(list.filter((n) => !n.read).length))
      .catch(() => {
        // Ignore transient fetch errors in nav badge
      })
  }, [])

  const refreshAccountsStatus = useCallback(() => {
    accountsApi
      .list()
      .then((list) => setNeedsAccountSetup(list.length === 0))
      .catch(() => {
        // Ignore transient fetch errors
      })
  }, [])

  useEffect(() => {
    refreshUnread()
    refreshAccountsStatus()
    window.addEventListener('alumx:notifications-updated', refreshUnread)
    window.addEventListener('alumx:accounts-updated', refreshAccountsStatus)
    return () => {
      window.removeEventListener('alumx:notifications-updated', refreshUnread)
      window.removeEventListener('alumx:accounts-updated', refreshAccountsStatus)
    }
  }, [refreshUnread, refreshAccountsStatus])

  const handleLogout = async () => {
    await logout()
    navigate('/login', { replace: true })
  }

  const sidebarContent = (
    <div className="flex h-full flex-col justify-between bg-zinc-100 px-3 py-4 dark:bg-[#111113]">
      <div>
        <div className="mb-3 flex items-center justify-between border-b border-zinc-200 px-2.5 pb-3.5 dark:border-[#27272A]">
          <div className="flex min-w-0 items-center gap-2.5">
            <BrandLogo className="h-8 w-8 shrink-0" />
            <BrandWordmark className="h-8 w-auto" />
          </div>
          <button
            type="button"
            onClick={() => setMobileOpen(false)}
            className="rounded p-1 text-zinc-500 hover:text-zinc-900 md:hidden dark:text-[#A1A1AA] dark:hover:text-[#FAFAFA]"
            aria-label="Close navigation"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <nav className="space-y-1">
          {navItems.map(({ to, label, icon }) => (
            <AnimatedNavItem
              key={to}
              to={to}
              label={label}
              icon={icon}
              onClick={() => setMobileOpen(false)}
              badge={
                to === '/accounts' && needsAccountSetup ? (
                  <span
                    className="block h-2 w-2 rounded-full bg-amber-500 dark:bg-lime-400"
                    title="Connect your first LinkedIn account"
                    aria-label="Account setup recommended"
                  />
                ) : to === '/notifications' && unreadCount > 0 ? (
                  <span className="rounded-full bg-red-500/15 px-1.5 py-0.5 text-[10px] font-semibold text-red-600 tabular-nums dark:text-red-400">
                    {unreadCount}
                  </span>
                ) : undefined
              }
            />
          ))}
        </nav>
      </div>

      <div className="space-y-1.5 border-t border-zinc-200 pt-3 dark:border-[#27272A]">
        <div className="flex items-center justify-between px-2.5 py-1">
          <span className="flex items-center gap-2 text-xs text-zinc-600 dark:text-[#A1A1AA]">
            {theme === 'dark' ? <Moon className="h-3.5 w-3.5" /> : <Sun className="h-3.5 w-3.5" />}
            <span>Dark Mode</span>
          </span>
          <Switch
            checked={theme === 'dark'}
            onCheckedChange={toggleTheme}
            aria-label="Toggle dark mode"
          />
        </div>
        <AnimatedNavItem
          to="/settings"
          label="Settings"
          icon={Settings}
          onClick={() => setMobileOpen(false)}
        />
        <button
          type="button"
          onClick={handleLogout}
          className="flex w-full items-center gap-2.5 rounded-md px-2.5 py-2 text-xs font-medium text-zinc-600 transition-colors hover:bg-zinc-200/60 hover:text-zinc-950 dark:text-[#A1A1AA] dark:hover:bg-[#18181B] dark:hover:text-[#FAFAFA] cursor-pointer"
        >
          <LogOut className="h-4 w-4 shrink-0" />
          <span>Logout</span>
        </button>
      </div>
    </div>
  )

  return (
    <div className="flex min-h-screen bg-zinc-50 text-zinc-950 dark:bg-[#09090B] dark:text-[#FAFAFA]">
      <aside className="hidden w-60 shrink-0 border-r border-zinc-200 md:block dark:border-[#27272A]">
        <div className="sticky top-0 h-screen">{sidebarContent}</div>
      </aside>

      {mobileOpen && (
        <div className="fixed inset-0 z-40 flex md:hidden">
          <div className="w-60 border-r border-zinc-200 dark:border-[#27272A]">
            {sidebarContent}
          </div>
          <div
            className="flex-1 bg-black/50"
            onClick={() => setMobileOpen(false)}
            aria-hidden="true"
          />
        </div>
      )}

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="flex h-12 items-center justify-between border-b border-zinc-200 bg-white px-4 md:hidden dark:border-[#27272A] dark:bg-[#111113]">
          <button
            type="button"
            onClick={() => setMobileOpen(true)}
            className="rounded p-1.5 text-zinc-600 hover:bg-zinc-100 dark:text-[#A1A1AA] dark:hover:bg-[#18181B]"
            aria-label="Open navigation"
          >
            <Menu className="h-4 w-4" />
          </button>
          <div className="flex items-center gap-2">
            <BrandLogo className="h-6 w-6 shrink-0" />
            <BrandWordmark className="h-6 w-auto" />
          </div>
          <div className="w-7" />
        </header>

        <main className="flex-1 px-4 py-6 sm:px-8">{children}</main>
      </div>
    </div>
  )
}
