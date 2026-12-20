import { Plus, Trash2 } from 'lucide-react'
import { useEffect, useState, type FormEvent } from 'react'
import { ApiError } from '@/api/client'
import { settingsApi } from '@/api/endpoints'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { NumberInput } from '@/components/ui/number-input'
import type {
  FilterCondition,
  FilterField,
  FilterLogic,
  FilterOperator,
  ProfileFilter,
} from '@/types/api'

const DEFAULT_LEASE_TIMEOUT = '300'
const DEFAULT_IP_COOLDOWN = '10'
const DEFAULT_DAILY_LIMIT = '30'
const DEFAULT_MAX_RETRIES = '1'

const FIELD_OPTIONS: { value: FilterField; label: string; numeric?: boolean }[] = [
  { value: 'SCHOOL', label: 'School' },
  { value: 'DEGREE', label: 'Degree' },
  { value: 'FIELD_OF_STUDY', label: 'Field of study' },
  { value: 'EDUCATION', label: 'Education summary' },
  { value: 'COMPANY', label: 'Company' },
  { value: 'POSITION', label: 'Position / Title' },
  { value: 'NAME', label: 'Full name' },
  { value: 'YEAR', label: 'Graduation year', numeric: true },
]

const TEXT_OPERATORS: { value: FilterOperator; label: string }[] = [
  { value: 'CONTAINS', label: 'Contains' },
  { value: 'NOT_CONTAINS', label: 'Does not contain' },
  { value: 'EQUALS', label: 'Equals' },
  { value: 'REGEX', label: 'Matches regex' },
]

const NUMERIC_OPERATORS: { value: FilterOperator; label: string }[] = [
  { value: 'LTE', label: '<=' },
  { value: 'GTE', label: '>=' },
  { value: 'LT', label: '<' },
  { value: 'GT', label: '>' },
  { value: 'EQ', label: '=' },
]

function isNumericField(field: FilterField): boolean {
  return field === 'YEAR'
}

function parseFilterJson(raw?: string): ProfileFilter {
  if (!raw || !raw.trim()) {
    return { logic: 'AND', conditions: [] }
  }
  try {
    const parsed = JSON.parse(raw) as Partial<ProfileFilter>
    const logic: FilterLogic = parsed.logic === 'OR' ? 'OR' : 'AND'
    const conditions = Array.isArray(parsed.conditions)
      ? parsed.conditions.filter(
          (c): c is FilterCondition =>
            Boolean(c && typeof c.field === 'string' && typeof c.operator === 'string' && typeof c.value === 'string'),
        )
      : []
    return { logic, conditions }
  } catch {
    return { logic: 'AND', conditions: [] }
  }
}

const selectClass =
  'h-9 rounded-md border border-zinc-200 bg-zinc-50 px-2.5 text-xs text-zinc-950 focus:border-lime-500 focus:outline-none disabled:cursor-not-allowed disabled:opacity-50 dark:border-[#27272A] dark:bg-[#18181B] dark:text-[#FAFAFA] dark:focus:border-lime-400'

export function SettingsPage() {
  const [leaseTimeout, setLeaseTimeout] = useState(DEFAULT_LEASE_TIMEOUT)
  const [ipCooldown, setIpCooldown] = useState(DEFAULT_IP_COOLDOWN)
  const [dailyLimit, setDailyLimit] = useState(DEFAULT_DAILY_LIMIT)
  const [maxRetries, setMaxRetries] = useState(DEFAULT_MAX_RETRIES)
  const [filterLogic, setFilterLogic] = useState<FilterLogic>('AND')
  const [conditions, setConditions] = useState<FilterCondition[]>([])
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
        setLeaseTimeout(res.settings.worker_lease_timeout_seconds ?? DEFAULT_LEASE_TIMEOUT)
        setIpCooldown(res.settings.worker_same_ip_cooldown_seconds ?? DEFAULT_IP_COOLDOWN)
        setDailyLimit(res.settings.worker_daily_limit ?? DEFAULT_DAILY_LIMIT)
        setMaxRetries(res.settings.max_profile_retries ?? DEFAULT_MAX_RETRIES)
        const parsed = parseFilterJson(res.settings.profile_filter)
        setFilterLogic(parsed.logic)
        setConditions(parsed.conditions)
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

  const addCondition = () => {
    setConditions((prev) => [...prev, { field: 'SCHOOL', operator: 'CONTAINS', value: '' }])
  }

  const updateCondition = (index: number, patch: Partial<FilterCondition>) => {
    setConditions((prev) =>
      prev.map((item, idx) => {
        if (idx !== index) return item
        const next = { ...item, ...patch }
        if (patch.field && isNumericField(patch.field) !== isNumericField(item.field)) {
          next.operator = isNumericField(patch.field) ? 'LTE' : 'CONTAINS'
          next.value = ''
        }
        return next
      }),
    )
  }

  const removeCondition = (index: number) => {
    setConditions((prev) => prev.filter((_, idx) => idx !== index))
  }

  const clearFilter = () => {
    setConditions([])
    setFilterLogic('AND')
  }

  const validate = (): string | null => {
    const parsedLease = Number(leaseTimeout.trim())
    if (!Number.isInteger(parsedLease) || parsedLease < 30 || parsedLease > 3600) {
      return 'Lease timeout must be an integer between 30 and 3,600 seconds.'
    }
    const parsedCooldown = Number(ipCooldown.trim())
    if (!Number.isInteger(parsedCooldown) || parsedCooldown < 0 || parsedCooldown > 600) {
      return 'Same-IP cooldown must be an integer between 0 and 600 seconds.'
    }
    const parsedDailyLimit = Number(dailyLimit.trim())
    if (!Number.isInteger(parsedDailyLimit) || parsedDailyLimit < 1 || parsedDailyLimit > 500) {
      return 'Daily limit per worker must be an integer between 1 and 500.'
    }
    const parsedRetries = Number(maxRetries.trim())
    if (!Number.isInteger(parsedRetries) || parsedRetries < 0 || parsedRetries > 100) {
      return 'Max automatic retries must be an integer between 0 and 100.'
    }
    for (let i = 0; i < conditions.length; i += 1) {
      const c = conditions[i]
      const trimmed = c.value.trim()
      if (!trimmed) {
        return `Filter condition #${i + 1} value must not be blank.`
      }
      if (isNumericField(c.field)) {
        if (!/^-?\d+$/.test(trimmed)) {
          return `Filter condition #${i + 1} year must be an integer.`
        }
      } else if (c.operator === 'REGEX') {
        try {
          new RegExp(trimmed, 'i')
        } catch {
          return `Filter condition #${i + 1} has an invalid regex pattern.`
        }
      }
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

    const serializedFilter =
      conditions.length === 0
        ? ''
        : JSON.stringify({
            logic: filterLogic,
            conditions: conditions.map((c) => ({
              field: c.field,
              operator: c.operator,
              value: c.value.trim(),
            })),
          })

    setSaving(true)
    try {
      const res = await settingsApi.edit({
        settings: {
          worker_lease_timeout_seconds: String(Number(leaseTimeout.trim())),
          worker_same_ip_cooldown_seconds: String(Number(ipCooldown.trim())),
          worker_daily_limit: String(Number(dailyLimit.trim())),
          max_profile_retries: String(Number(maxRetries.trim())),
          profile_filter: serializedFilter,
        },
      })
      setLeaseTimeout(res.settings.worker_lease_timeout_seconds ?? leaseTimeout)
      setIpCooldown(res.settings.worker_same_ip_cooldown_seconds ?? ipCooldown)
      setDailyLimit(res.settings.worker_daily_limit ?? dailyLimit)
      setMaxRetries(res.settings.max_profile_retries ?? maxRetries)
      const parsed = parseFilterJson(res.settings.profile_filter)
      setFilterLogic(parsed.logic)
      setConditions(parsed.conditions)
      setSavedMsg('Settings saved and reloaded across backend modules.')
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to save settings.')
    } finally {
      setSaving(false)
    }
  }

  const handleReset = () => {
    setLeaseTimeout(DEFAULT_LEASE_TIMEOUT)
    setIpCooldown(DEFAULT_IP_COOLDOWN)
    setDailyLimit(DEFAULT_DAILY_LIMIT)
    setMaxRetries(DEFAULT_MAX_RETRIES)
    setFilterLogic('AND')
    setConditions([])
    setError(null)
    setSavedMsg(null)
  }

  return (
    <div className="mx-auto max-w-2xl">
      <div className="mb-5">
        <h1 className="text-xl font-semibold tracking-tight text-zinc-950 dark:text-[#FAFAFA]">
          Settings
        </h1>
        <p className="mt-1 text-xs text-zinc-500 dark:text-[#A1A1AA]">
          Global scraping pace, retry limits, and the optional profile filter.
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
          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label
                htmlFor="setting-daily-limit"
                className="mb-1.5 block text-xs font-medium text-zinc-700 dark:text-zinc-300"
              >
                Daily limit per worker
              </label>
              <NumberInput
                id="setting-daily-limit"
                min={1}
                max={500}
                value={dailyLimit}
                onChange={setDailyLimit}
                disabled={loading || saving}
              />
              <p className="mt-1.5 text-[11px] text-zinc-500 tabular-nums dark:text-[#71717A]">
                1–500 · Resets 12:00 AM IST · Default: 30
              </p>
            </div>

            <div>
              <label
                htmlFor="setting-lease"
                className="mb-1.5 block text-xs font-medium text-zinc-700 dark:text-zinc-300"
              >
                Lease timeout (sec)
              </label>
              <NumberInput
                id="setting-lease"
                min={30}
                max={3600}
                value={leaseTimeout}
                onChange={setLeaseTimeout}
                disabled={loading || saving}
              />
              <p className="mt-1.5 text-[11px] text-zinc-500 tabular-nums dark:text-[#71717A]">
                30–3,600s · Default: 300s
              </p>
            </div>

            <div>
              <label
                htmlFor="setting-cooldown"
                className="mb-1.5 block text-xs font-medium text-zinc-700 dark:text-zinc-300"
              >
                Same-IP cooldown (sec)
              </label>
              <NumberInput
                id="setting-cooldown"
                min={0}
                max={600}
                value={ipCooldown}
                onChange={setIpCooldown}
                disabled={loading || saving}
              />
              <p className="mt-1.5 text-[11px] text-zinc-500 tabular-nums dark:text-[#71717A]">
                0–600s · Default: 10s
              </p>
            </div>

            <div>
              <label
                htmlFor="setting-retries"
                className="mb-1.5 block text-xs font-medium text-zinc-700 dark:text-zinc-300"
              >
                Max automatic retries
              </label>
              <NumberInput
                id="setting-retries"
                min={0}
                max={100}
                value={maxRetries}
                onChange={setMaxRetries}
                disabled={loading || saving}
              />
              <p className="mt-1.5 text-[11px] text-zinc-500 tabular-nums dark:text-[#71717A]">
                Allowed: 0–100 · Default: 1
              </p>
            </div>
          </div>

          <div className="border-t border-zinc-200 pt-5 dark:border-[#27272A]">
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div>
                <h2 className="text-sm font-semibold text-zinc-950 dark:text-[#FAFAFA]">
                  Global Profile Filter
                </h2>
                <p className="mt-0.5 text-[11px] text-zinc-500 dark:text-[#71717A]">
                  Evaluated only on future scrapes and retries. Finished profiles are never changed.
                </p>
              </div>
              <div className="flex items-center gap-2">
                {conditions.length > 0 && (
                  <Button
                    type="button"
                    variant="ghost"
                    size="sm"
                    onClick={clearFilter}
                    disabled={loading || saving}
                  >
                    Clear filter
                  </Button>
                )}
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={addCondition}
                  disabled={loading || saving || conditions.length >= 25}
                >
                  <Plus className="h-3.5 w-3.5" />
                  Add condition
                </Button>
              </div>
            </div>

            {conditions.length === 0 ? (
              <div className="mt-3 rounded-md border border-dashed border-zinc-200 px-4 py-6 text-center text-xs text-zinc-500 dark:border-[#27272A] dark:text-[#71717A]">
                No filter configured. Newly scraped profiles will leave the Filter column empty.
              </div>
            ) : (
              <div className="mt-3 space-y-3">
                <div className="flex items-center gap-2">
                  <span className="text-[11px] font-medium text-zinc-500 dark:text-[#A1A1AA]">
                    Match
                  </span>
                  <div className="inline-flex overflow-hidden rounded-md border border-zinc-200 dark:border-[#27272A]">
                    {(['AND', 'OR'] as const).map((mode) => (
                      <button
                        key={mode}
                        type="button"
                        onClick={() => setFilterLogic(mode)}
                        disabled={loading || saving}
                        className={
                          filterLogic === mode
                            ? 'bg-lime-400 px-2.5 py-1 text-[11px] font-semibold text-zinc-950 cursor-pointer'
                            : 'bg-zinc-50 px-2.5 py-1 text-[11px] font-medium text-zinc-600 hover:bg-zinc-100 dark:bg-[#18181B] dark:text-zinc-400 dark:hover:bg-[#1F1F23] cursor-pointer'
                        }
                      >
                        {mode}
                      </button>
                    ))}
                  </div>
                  <span className="text-[11px] text-zinc-500 dark:text-[#71717A]">
                    {filterLogic === 'AND' ? 'of all conditions' : 'of any condition'}
                  </span>
                </div>

                <div className="space-y-2">
                  {conditions.map((condition, idx) => {
                    const ops = isNumericField(condition.field) ? NUMERIC_OPERATORS : TEXT_OPERATORS
                    return (
                      <div key={idx} className="grid grid-cols-1 gap-2 sm:grid-cols-[150px_140px_1fr_auto]">
                        <select
                          aria-label={`Condition ${idx + 1} field`}
                          className={selectClass}
                          value={condition.field}
                          onChange={(e) =>
                            updateCondition(idx, { field: e.target.value as FilterField })
                          }
                          disabled={loading || saving}
                        >
                          {FIELD_OPTIONS.map((opt) => (
                            <option key={opt.value} value={opt.value}>
                              {opt.label}
                            </option>
                          ))}
                        </select>

                        <select
                          aria-label={`Condition ${idx + 1} operator`}
                          className={selectClass}
                          value={condition.operator}
                          onChange={(e) =>
                            updateCondition(idx, { operator: e.target.value as FilterOperator })
                          }
                          disabled={loading || saving}
                        >
                          {ops.map((opt) => (
                            <option key={opt.value} value={opt.value}>
                              {opt.label}
                            </option>
                          ))}
                        </select>

                        {isNumericField(condition.field) ? (
                          <NumberInput
                            aria-label={`Condition ${idx + 1} value`}
                            placeholder="2027"
                            showSteppers={false}
                            value={condition.value}
                            onChange={(val) => updateCondition(idx, { value: val })}
                            disabled={loading || saving}
                          />
                        ) : (
                          <Input
                            aria-label={`Condition ${idx + 1} value`}
                            type="text"
                            placeholder="Value..."
                            value={condition.value}
                            onChange={(e) => updateCondition(idx, { value: e.target.value })}
                            disabled={loading || saving}
                          />
                        )}

                        <Button
                          type="button"
                          variant="ghost"
                          size="icon"
                          aria-label={`Remove condition ${idx + 1}`}
                          onClick={() => removeCondition(idx)}
                          disabled={loading || saving}
                        >
                          <Trash2 className="h-3.5 w-3.5 text-zinc-400 hover:text-red-500" />
                        </Button>
                      </div>
                    )
                  })}
                </div>
              </div>
            )}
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
