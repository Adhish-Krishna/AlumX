import { Eye, EyeOff } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { authApi } from '@/api/endpoints'
import { Pill } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'

export function SetupPage() {
  const navigate = useNavigate()
  const [userName, setUserName] = useState('')
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [bootstrapToken, setBootstrapToken] = useState('')
  const [showPassword, setShowPassword] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)

    if (!/^[A-Za-z0-9_.-]{3,64}$/.test(userName.trim())) {
      setError('Username must be 3–64 alphanumeric, _, ., or - characters.')
      return
    }
    if (password.length < 10 || !/(?=.*[A-Za-z])(?=.*\d)/.test(password)) {
      setError('Password must be 10–128 characters with at least one letter and one digit.')
      return
    }
    if (password !== confirmPassword) {
      setError('Passwords do not match.')
      return
    }

    setSubmitting(true)
    try {
      await authApi.setup(
        { userName: userName.trim(), password },
        bootstrapToken.trim() || undefined,
      )
      navigate('/login', { replace: true })
    } catch (err) {
      if (err instanceof ApiError) {
        setError(err.message)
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
        <Pill className="mb-2.5">Initial Setup</Pill>
        <h1 className="text-lg font-semibold tracking-tight text-zinc-950 dark:text-[#FAFAFA]">
          Create Admin Account
        </h1>
        <p className="mt-1 text-xs text-zinc-500 dark:text-[#A1A1AA]">
          One-time setup for this instance
        </p>

        {error && (
          <div
            role="alert"
            className="mt-4 rounded-md border border-red-200 bg-red-50 px-3 py-2 text-xs text-red-700 dark:border-red-500/25 dark:bg-red-500/10 dark:text-red-400"
          >
            {error}
          </div>
        )}

        <form onSubmit={handleSubmit} className="mt-5 space-y-3.5">
          <div>
            <label htmlFor="setup-username" className="mb-1.5 block text-xs font-medium text-zinc-700 dark:text-zinc-300">
              Username
            </label>
            <Input
              id="setup-username"
              value={userName}
              onChange={(e) => setUserName(e.target.value)}
              placeholder="admin"
              disabled={submitting}
            />
          </div>

          <div>
            <label htmlFor="setup-password" className="mb-1.5 block text-xs font-medium text-zinc-700 dark:text-zinc-300">
              Password
            </label>
            <div className="relative">
              <Input
                id="setup-password"
                type={showPassword ? 'text' : 'password'}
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
            <p className="mt-1 text-[11px] text-zinc-500 dark:text-[#71717A]">
              Minimum 10 characters, at least one letter and one digit
            </p>
          </div>

          <div>
            <label htmlFor="setup-confirm" className="mb-1.5 block text-xs font-medium text-zinc-700 dark:text-zinc-300">
              Confirm Password
            </label>
            <Input
              id="setup-confirm"
              type={showPassword ? 'text' : 'password'}
              value={confirmPassword}
              onChange={(e) => setConfirmPassword(e.target.value)}
              placeholder="••••••••••••"
              disabled={submitting}
            />
          </div>

          <div>
            <label htmlFor="setup-token" className="mb-1.5 block text-xs font-medium text-zinc-700 dark:text-zinc-300">
              Bootstrap Token <span className="text-zinc-400">(optional)</span>
            </label>
            <Input
              id="setup-token"
              type="password"
              value={bootstrapToken}
              onChange={(e) => setBootstrapToken(e.target.value)}
              placeholder="Required only if configured on server"
              disabled={submitting}
            />
          </div>

          <Button type="submit" size="lg" className="mt-2 w-full" disabled={submitting}>
            {submitting ? 'Creating Admin...' : 'Create Admin'}
          </Button>
        </form>

        <div className="mt-4 border-t border-zinc-200 pt-3 text-center text-xs text-zinc-500 dark:border-[#27272A] dark:text-[#71717A]">
          Already configured?{' '}
          <Link to="/login" className="font-medium text-blue-600 hover:underline dark:text-blue-400">
            Sign in
          </Link>
        </div>
      </div>
    </div>
  )
}
