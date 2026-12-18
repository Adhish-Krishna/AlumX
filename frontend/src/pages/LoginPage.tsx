import { Eye, EyeOff } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { authApi } from '@/api/endpoints'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { useAuth } from '@/context/AuthContext'

export function LoginPage() {
  const { loginSuccess } = useAuth()
  const navigate = useNavigate()
  const [userName, setUserName] = useState('')
  const [password, setPassword] = useState('')
  const [showPassword, setShowPassword] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    if (!userName.trim() || !password) {
      setError('Username and password are required.')
      return
    }

    setSubmitting(true)
    try {
      const res = await authApi.login({ userName: userName.trim(), password })
      loginSuccess(res.username ?? userName.trim())
      navigate('/profiles', { replace: true })
    } catch (err) {
      if (err instanceof ApiError) {
        if (err.status === 429) {
          setError('Too many login attempts. Please wait a minute and try again.')
        } else {
          setError(err.message)
        }
      } else {
        setError('Unable to reach server.')
      }
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="flex min-h-screen items-center justify-center bg-zinc-50 px-4 dark:bg-[#09090B]">
      <div className="w-full max-w-[380px] rounded-xl border border-zinc-200 bg-white p-6 dark:border-[#27272A] dark:bg-[#111113]">
        <h1 className="text-lg font-semibold tracking-tight text-zinc-950 dark:text-[#FAFAFA]">
          LinkedInProfileExtractor
        </h1>
        <p className="mt-1 text-xs text-zinc-500 dark:text-[#A1A1AA]">
          Sign in to admin console
        </p>

        {error && (
          <div
            role="alert"
            className="mt-4 rounded-md border border-red-200 bg-red-50 px-3 py-2 text-xs text-red-700 dark:border-red-500/25 dark:bg-red-500/10 dark:text-red-400"
          >
            {error}
          </div>
        )}

        <form onSubmit={handleSubmit} className="mt-5 space-y-4">
          <div>
            <label htmlFor="login-username" className="mb-1.5 block text-xs font-medium text-zinc-700 dark:text-zinc-300">
              Username
            </label>
            <Input
              id="login-username"
              autoComplete="username"
              value={userName}
              onChange={(e) => setUserName(e.target.value)}
              placeholder="admin"
              disabled={submitting}
            />
          </div>

          <div>
            <label htmlFor="login-password" className="mb-1.5 block text-xs font-medium text-zinc-700 dark:text-zinc-300">
              Password
            </label>
            <div className="relative">
              <Input
                id="login-password"
                type={showPassword ? 'text' : 'password'}
                autoComplete="current-password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="••••••••••••"
                className="pr-9"
                disabled={submitting}
              />
              <button
                type="button"
                onClick={() => setShowPassword((prev) => !prev)}
                aria-label={showPassword ? 'Hide password' : 'Show password'}
                className="absolute right-2.5 top-1/2 -translate-y-1/2 text-zinc-400 hover:text-zinc-700 dark:hover:text-zinc-200 cursor-pointer"
              >
                {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
              </button>
            </div>
          </div>

          <Button type="submit" size="lg" className="w-full" disabled={submitting}>
            {submitting ? 'Signing in...' : 'Sign In'}
          </Button>
        </form>

        <div className="mt-4 border-t border-zinc-200 pt-3 text-center text-xs text-zinc-500 dark:border-[#27272A] dark:text-[#71717A]">
          First-time deployment?{' '}
          <Link to="/setup" className="font-medium text-blue-600 hover:underline dark:text-blue-400">
            Create admin account
          </Link>
        </div>
      </div>
    </div>
  )
}
