import { AnimatePresence, motion, MotionConfig } from 'motion/react'
import { lazy, Suspense } from 'react'
import { BrowserRouter, Navigate, Outlet, Route, Routes, useLocation } from 'react-router-dom'
import { AppShell } from '@/components/layout/AppShell'
import { AppLoader } from '@/components/ui/app-loader'
import { TooltipProvider } from '@/components/ui/info-tip'
import { AuthProvider, useAuth } from '@/context/AuthContext'
import { ThemeProvider } from '@/context/ThemeContext'

const AccountsPage = lazy(() => import('@/pages/AccountsPage').then((m) => ({ default: m.AccountsPage })))
const IngestPage = lazy(() => import('@/pages/IngestPage').then((m) => ({ default: m.IngestPage })))
const LoginPage = lazy(() => import('@/pages/LoginPage').then((m) => ({ default: m.LoginPage })))
const NotificationsPage = lazy(() => import('@/pages/NotificationsPage').then((m) => ({ default: m.NotificationsPage })))
const ProfilesPage = lazy(() => import('@/pages/ProfilesPage').then((m) => ({ default: m.ProfilesPage })))
const RoutingPage = lazy(() => import('@/pages/RoutingPage').then((m) => ({ default: m.RoutingPage })))
const SettingsPage = lazy(() => import('@/pages/SettingsPage').then((m) => ({ default: m.SettingsPage })))
const SetupPage = lazy(() => import('@/pages/SetupPage').then((m) => ({ default: m.SetupPage })))

function PageFallback() {
  return (
    <div className="flex min-h-[calc(100vh-4rem)] w-full items-center justify-center">
      <AppLoader size="lg" label="Loading..." />
    </div>
  )
}

function ProtectedLayout() {
  const { username, loading } = useAuth()
  const location = useLocation()

  if (loading) {
    return <AppLoader fullScreen size="lg" label="Checking session..." />
  }

  if (!username) {
    return <Navigate to="/login" replace />
  }

  return (
    <AppShell>
      <Suspense fallback={<PageFallback />}>
        <AnimatePresence mode="wait" initial={false}>
          <motion.div
            key={location.pathname}
            initial={{ opacity: 0, y: 6 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -4 }}
            transition={{ duration: 0.16, ease: [0.16, 1, 0.3, 1] }}
          >
            <Outlet />
          </motion.div>
        </AnimatePresence>
      </Suspense>
    </AppShell>
  )
}

function PublicAuthRoute({ children }: { children: React.ReactNode }) {
  const { username, loading } = useAuth()
  if (loading) {
    return <AppLoader fullScreen size="lg" label="Checking session..." />
  }
  if (username) {
    return <Navigate to="/profiles" replace />
  }
  return <Suspense fallback={<AppLoader fullScreen size="md" label="Loading..." />}>{children}</Suspense>
}

export function App() {
  return (
    <MotionConfig reducedMotion="user">
      <TooltipProvider>
        <ThemeProvider>
          <AuthProvider>
            <BrowserRouter>
              <Routes>
                <Route
                  path="/login"
                  element={
                    <PublicAuthRoute>
                      <LoginPage />
                    </PublicAuthRoute>
                  }
                />
                <Route
                  path="/setup"
                  element={
                    <PublicAuthRoute>
                      <SetupPage />
                    </PublicAuthRoute>
                  }
                />
                <Route element={<ProtectedLayout />}>
                  <Route path="/profiles" element={<ProfilesPage />} />
                  <Route path="/ingest" element={<IngestPage />} />
                  <Route path="/accounts" element={<AccountsPage />} />
                  <Route path="/routing" element={<RoutingPage />} />
                  <Route path="/notifications" element={<NotificationsPage />} />
                  <Route path="/settings" element={<SettingsPage />} />
                </Route>
                <Route path="*" element={<Navigate to="/profiles" replace />} />
              </Routes>
            </BrowserRouter>
          </AuthProvider>
        </ThemeProvider>
      </TooltipProvider>
    </MotionConfig>
  )
}

export default App
