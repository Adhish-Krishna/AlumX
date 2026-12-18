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
import { useEffect, useState, type ReactNode } from 'react'
import { NavLink, useLocation, useNavigate } from 'react-router-dom'
import { notificationsApi } from '@/api/endpoints'
import { BrandLogo } from '@/components/ui/BrandLogo'
import { BrandWordmark } from '@/components/ui/BrandWordmark'
import { Switch } from '@/components/ui/switch'
import { useAuth } from '@/context/AuthContext'
import { useTheme } from '@/context/ThemeContext'
import { cn } from '@/lib/utils'

const navItems = [
  { to: '/profiles', label: 'Profiles', icon: Users },
  { to: '/ingest', label: 'Ingest', icon: PlusCircle },
  { to: '/accounts', label: 'Accounts', icon: UserCheck },
  { to: '/routing', label: 'Fallback Routing', icon: GitBranch },
  { to: '/notifications', label: 'Notifications', icon: Bell },
]

export function AppShell({ children }: { children: ReactNode }) {
  const { theme, toggleTheme } = useTheme()
  const { username, logout } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()
  const [mobileOpen, setMobileOpen] = useState(false)
  const [unreadCount, setUnreadCount] = useState(0)

  useEffect(() => {
    let active = true
    notificationsApi
      .list()
      .then((list) => {
        if (active) {
          setUnreadCount(list.filter((n) => !n.read).length)
        }
      })
      .catch(() => {
        // Ignore transient fetch errors in nav badge
      })
    return () => {
      active = false
    }
  }, [location.pathname])

  const handleLogout = async () => {
    await logout()
    navigate('/login', { replace: true })
  }

  const handleNavigation = (route: string) => {
    navigate(route);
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
          {navItems.map(({ to, label, icon: Icon }) => (
            <NavLink
              key={to}
              to={to}
              onClick={() => setMobileOpen(false)}
              className={({ isActive }) =>
                cn(
                  'flex items-center gap-2.5 rounded-md px-2.5 py-2 text-xs font-medium transition-colors',
                  isActive
                    ? ' bg-white text-zinc-950 dark:bg-[#18181B] dark:text-[#FAFAFA]'
                    : 'border-transparent text-zinc-600 hover:bg-zinc-200/60 hover:text-zinc-950 dark:text-[#A1A1AA] dark:hover:bg-[#18181B]/70 dark:hover:text-[#FAFAFA]',
                )
              }
            >
              <Icon className="h-4 w-4 shrink-0" />
              <span className="flex-1">{label}</span>
              {to === '/notifications' && unreadCount > 0 && (
                <span className="rounded-full bg-red-500/15 px-1.5 py-0.5 text-[10px] font-semibold text-red-600 tabular-nums dark:text-red-400">
                  {unreadCount}
                </span>
              )}
            </NavLink>
          ))}
        </nav>
      </div>

      <div className="space-y-2 border-t border-zinc-200 pt-3 dark:border-[#27272A]">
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
        <button
          type="button"
          onClick={()=>handleNavigation('/settings')}
          className="flex w-full items-center gap-2.5 rounded-md px-2.5 py-2 text-xs font-medium text-zinc-600 transition-colors hover:bg-zinc-200/60 hover:text-zinc-950 dark:text-[#A1A1AA] dark:hover:bg-[#18181B] dark:hover:text-[#FAFAFA] cursor-pointer"
        >
          <Settings className="h-4 w-4 shrink-0" />
          <span>Settings</span>
        </button>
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
