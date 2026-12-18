import { createContext, useCallback, useContext, useEffect, useState, type ReactNode } from 'react'
import { setUnauthorizedHandler } from '@/api/client'
import { authApi } from '@/api/endpoints'

interface AuthContextValue {
  username: string | null
  loading: boolean
  refreshAuth: () => Promise<void>
  loginSuccess: (username: string) => void
  logout: () => Promise<void>
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [username, setUsername] = useState<string | null>(null)
  const [loading, setLoading] = useState(true)

  const refreshAuth = useCallback(async () => {
    try {
      const res = await authApi.me()
      setUsername(res.username ?? 'admin')
    } catch {
      setUsername(null)
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    void refreshAuth()
  }, [refreshAuth])

  useEffect(() => {
    setUnauthorizedHandler(() => {
      setUsername(null)
    })
    return () => setUnauthorizedHandler(null)
  }, [])

  const loginSuccess = useCallback((user: string) => {
    setUsername(user)
  }, [])

  const logout = useCallback(async () => {
    try {
      await authApi.logout()
    } finally {
      setUsername(null)
    }
  }, [])

  return (
    <AuthContext.Provider value={{ username, loading, refreshAuth, loginSuccess, logout }}>
      {children}
    </AuthContext.Provider>
  )
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used within AuthProvider')
  return ctx
}
