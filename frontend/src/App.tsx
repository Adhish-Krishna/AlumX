import { BrowserRouter, Navigate, Outlet, Route, Routes } from 'react-router-dom'
import { AppShell } from '@/components/layout/AppShell'
import { AuthProvider, useAuth } from '@/context/AuthContext'
import { ThemeProvider } from '@/context/ThemeContext'
import { AccountsPage } from '@/pages/AccountsPage'
import { IngestPage } from '@/pages/IngestPage'
import { LoginPage } from '@/pages/LoginPage'
import { NotificationsPage } from '@/pages/NotificationsPage'
import { ProfilesPage } from '@/pages/ProfilesPage'
import { RoutingPage } from '@/pages/RoutingPage'
import { SettingsPage } from '@/pages/SettingsPage'
import { SetupPage } from '@/pages/SetupPage'

function ProtectedLayout() {
  const { username, loading } = useAuth()

  if (loading) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-zinc-50 text-xs text-zinc-500 dark:bg-[#09090B] dark:text-[#71717A]">
        Checking session...
      </div>
    )
  }

  if (!username) {
    return <Navigate to="/login" replace />
  }

  return (
    <AppShell>
      <Outlet />
    </AppShell>
  )
}

function PublicAuthRoute({ children }: { children: React.ReactNode }) {
  const { username, loading } = useAuth()
  if (loading) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-zinc-50 text-xs text-zinc-500 dark:bg-[#09090B] dark:text-[#71717A]">
        Checking session...
      </div>
    )
  }
  if (username) {
    return <Navigate to="/profiles" replace />
  }
  return <>{children}</>
}

export function App() {
  return (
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
  )
}

export default App
