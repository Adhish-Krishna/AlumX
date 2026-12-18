import { useEffect, useState, type FormEvent } from 'react'
import { ApiError } from '@/api/client'
import { settingsApi } from '@/api/endpoints'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'

const DEFAULT_INTERVAL = '30'
const DEFAULT_MAX_RETRIES = '1'

export function SettingsPage() {
  const [interval, setInterval] = useState(DEFAULT_INTERVAL)
  const [maxRetries, setMaxRetries] = useState(DEFAULT_MAX_RETRIES)
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [savedMsg, setSavedMsg] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    settingsApi
      .get()
      .then((res) => {
        if (!active) return
        setInterval(res.settings.inter_request_interval_seconds ?? DEFAULT_INTERVAL)
        setMaxRetries(res.settings.max_profile_retries ?? DEFAULT_MAX_RETRIES)
      })
      .catch((err) => {
        if (!active) return
        setError(err instanceof ApiError ? err.message : 'Failed to load settings.')
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => {
      active = false
    }
  }, [])

  const validate = (): string | null => {
    const parsedInterval = Number(interval.trim())
    if (!Number.isInteger(parsedInterval) || parsedInterval < 1 || parsedInterval > 86400) {
      return 'Delay between requests must be an integer between 1 and 86,400 seconds.'
    }
    const parsedRetries = Number(maxRetries.trim())
    if (!Number.isInteger(parsedRetries) || parsedRetries < 0 || parsedRetries > 100) {
      return 'Max automatic retries must be an integer between 0 and 100.'
    }
    return null
  }

  const handleSave = async (e: FormEvent) => {
    e.preventDefault()
    setError(null)
    setSavedMsg(null)

    const validationError = validate()
    if (validationError) {
      setError(validationError)
      return
    }

    setSaving(true)
    try {
      const res = await settingsApi.edit({
        settings: {
          inter_request_interval_seconds: String(Number(interval.trim())),
          max_profile_retries: String(Number(maxRetries.trim())),
        },
      })
      setInterval(res.settings.inter_request_interval_seconds ?? interval)
      setMaxRetries(res.settings.max_profile_retries ?? maxRetries)
      setSavedMsg('Settings saved and reloaded across backend modules.')
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to save settings.')
    } finally {
      setSaving(false)
    }
  }

  const handleReset = () => {
    setInterval(DEFAULT_INTERVAL)
    setMaxRetries(DEFAULT_MAX_RETRIES)
    setError(null)
    setSavedMsg(null)
  }

  return (
    <div className="mx-auto max-w-xl">
      <div className="mb-5">
        <h1 className="text-xl font-semibold tracking-tight text-zinc-950 dark:text-[#FAFAFA]">
          Settings
        </h1>
        <p className="mt-1 text-xs text-zinc-500 dark:text-[#A1A1AA]">
          Global scraping pace and automatic retry limits.
        </p>
      </div>

      {error && (
        <div
          role="alert"
          className="mb-4 rounded-md border border-red-200 bg-red-50 px-3 py-2 text-xs text-red-700 dark:border-red-500/25 dark:bg-red-500/10 dark:text-red-400"
        >
          {error}
        </div>
      )}

      {savedMsg && (
        <div
          role="status"
          className="mb-4 rounded-md border border-emerald-200 bg-emerald-50 px-3 py-2 text-xs text-emerald-700 dark:border-emerald-500/25 dark:bg-emerald-500/10 dark:text-emerald-400"
        >
          {savedMsg}
        </div>
      )}

      <form
        onSubmit={handleSave}
        className="overflow-hidden rounded-lg border border-zinc-200 bg-white dark:border-[#27272A] dark:bg-[#111113]"
      >
        <div className="space-y-5 p-5">
          <div>
            <label
              htmlFor="setting-interval"
              className="mb-1.5 block text-xs font-medium text-zinc-700 dark:text-zinc-300"
            >
              Delay between requests (seconds)
            </label>
            <Input
              id="setting-interval"
              type="number"
              min={1}
              max={86400}
              value={interval}
              onChange={(e) => setInterval(e.target.value)}
              disabled={loading || saving}
              className="tabular-nums"
            />
            <p className="mt-1.5 text-[11px] text-zinc-500 tabular-nums dark:text-[#71717A]">
              Allowed: 1–86,400s · Default: 30s
            </p>
          </div>

          <div>
            <label
              htmlFor="setting-retries"
              className="mb-1.5 block text-xs font-medium text-zinc-700 dark:text-zinc-300"
            >
              Max automatic retries
            </label>
            <Input
              id="setting-retries"
              type="number"
              min={0}
              max={100}
              value={maxRetries}
              onChange={(e) => setMaxRetries(e.target.value)}
              disabled={loading || saving}
              className="tabular-nums"
            />
            <p className="mt-1.5 text-[11px] text-zinc-500 tabular-nums dark:text-[#71717A]">
              Allowed: 0–100 · Default: 1
            </p>
          </div>
        </div>

        <div className="flex items-center justify-between border-t border-zinc-200 px-5 py-3 dark:border-[#27272A]">
          <Button type="button" variant="outline" onClick={handleReset} disabled={loading || saving}>
            Reset to defaults
          </Button>
          <Button type="submit" disabled={loading || saving}>
            {saving ? 'Saving...' : 'Save Settings'}
          </Button>
        </div>
      </form>
    </div>
  )
}
