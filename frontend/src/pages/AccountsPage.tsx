import { ChevronDown, Plus } from 'lucide-react'
import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react'
import { ApiError } from '@/api/client'
import { accountsApi, routingApi } from '@/api/endpoints'
import { TableSkeleton } from '@/components/ui/app-loader'
import { Pill } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent } from '@/components/ui/dialog'
import { EmptyState } from '@/components/ui/empty-state'
import { InfoTip } from '@/components/ui/info-tip'
import { Input, Textarea } from '@/components/ui/input'
import { NumberInput } from '@/components/ui/number-input'
import { Tabs, TabsList, TabsTrigger } from '@/components/ui/tabs'
import { formatIst } from '@/lib/time'
import type { AccountResponse, RateLimitInterval } from '@/types/api'

const INTERVALS: { value: RateLimitInterval; label: string }[] = [
  { value: 'DAY', label: 'Daily (00:00 IST)' },
  { value: 'HOUR', label: 'Hourly' },
  { value: 'MINUTE', label: 'Per minute' },
  { value: 'SECOND', label: 'Per second' },
  { value: 'MONTH', label: 'Monthly (1st, IST)' },
]

type AccountTab = 'ALL' | 'ACTIVE' | 'ATTENTION'

function notifyAccountsUpdated() {
  window.dispatchEvent(new Event('alumx:accounts-updated'))
}

export function AccountsPage() {
  const [accounts, setAccounts] = useState<AccountResponse[]>([])
  const [routedIds, setRoutedIds] = useState<Set<string>>(new Set())
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [tab, setTab] = useState<AccountTab>('ALL')

  const [modalMode, setModalMode] = useState<'add' | 'edit' | null>(null)
  const [editingAccount, setEditingAccount] = useState<AccountResponse | null>(null)
  const [name, setName] = useState('')
  const [cookie, setCookie] = useState('')
  const [userAgent, setUserAgent] = useState('')
  const [showAdvanced, setShowAdvanced] = useState(false)
  const [rateLimit, setRateLimit] = useState('30')
  const [interval, setInterval] = useState<RateLimitInterval>('DAY')
  const [formError, setFormError] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)

  const [deleteTarget, setDeleteTarget] = useState<AccountResponse | null>(null)
  const [deleting, setDeleting] = useState(false)

  const loadData = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const [accList, routingList] = await Promise.all([accountsApi.list(), routingApi.list()])
      setAccounts(accList)
      const activeIds = new Set<string>()
      for (const r of routingList) {
        for (const item of r.chain) {
          activeIds.add(item.accountId)
        }
      }
      setRoutedIds(activeIds)
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load accounts.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    void loadData()
  }, [loadData])

  const counts = useMemo(() => {
    const attention = accounts.filter((a) => a.blocked).length
    return {
      ALL: accounts.length,
      ACTIVE: accounts.length - attention,
      ATTENTION: attention,
    }
  }, [accounts])

  const visibleAccounts = useMemo(() => {
    if (tab === 'ACTIVE') return accounts.filter((a) => !a.blocked)
    if (tab === 'ATTENTION') return accounts.filter((a) => a.blocked)
    return accounts
  }, [accounts, tab])

  const openAdd = () => {
    setModalMode('add')
    setEditingAccount(null)
    setName('')
    setCookie('')
    setUserAgent(typeof navigator !== 'undefined' ? navigator.userAgent : '')
    setShowAdvanced(false)
    setRateLimit('30')
    setInterval('DAY')
    setFormError(null)
  }

  const openEdit = (account: AccountResponse) => {
    setModalMode('edit')
    setEditingAccount(account)
    setName(account.name)
    setCookie('')
    setUserAgent(typeof navigator !== 'undefined' ? navigator.userAgent : '')
    setShowAdvanced(false)
    setRateLimit(String(account.rateLimit))
    setInterval(account.interval)
    setFormError(null)
  }

  const handleSave = async (e: FormEvent) => {
    e.preventDefault()
    setFormError(null)

    const limitNum = Number(rateLimit)
    const resolvedUa = userAgent.trim() || (typeof navigator !== 'undefined' ? navigator.userAgent : '')
    if (!name.trim()) {
      setFormError('Account name is required.')
      return
    }
    if (modalMode === 'add' && !cookie.trim()) {
      setFormError('Session key (cookie) is required.')
      return
    }
    if (!resolvedUa) {
      setFormError('Browser signature (User-Agent) is required.')
      setShowAdvanced(true)
      return
    }
    if (!Number.isInteger(limitNum) || limitNum < 1 || limitNum > 100000) {
      setFormError('Daily limit must be a whole number between 1 and 100,000.')
      return
    }

    setSubmitting(true)
    try {
      if (modalMode === 'add') {
        await accountsApi.add({
          name: name.trim(),
          cookie: cookie.trim(),
          userAgent: resolvedUa,
          rateLimit: limitNum,
          interval,
        })
      } else if (modalMode === 'edit' && editingAccount) {
        await accountsApi.edit({
          id: editingAccount.id,
          name: name.trim(),
          cookie: cookie.trim() ? cookie.trim() : null,
          userAgent: resolvedUa,
          rateLimit: limitNum,
          interval,
        })
      }
      setModalMode(null)
      notifyAccountsUpdated()
      await loadData()
    } catch (err) {
      setFormError(err instanceof ApiError ? err.message : 'Failed to save account.')
    } finally {
      setSubmitting(false)
    }
  }

  const handleDelete = async () => {
    if (!deleteTarget) return
    setDeleting(true)
    try {
      await accountsApi.delete(deleteTarget.id)
      setDeleteTarget(null)
      notifyAccountsUpdated()
      await loadData()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to delete account.')
      setDeleteTarget(null)
    } finally {
      setDeleting(false)
    }
  }

  return (
    <div className="mx-auto max-w-5xl">
      <div className="mb-4 flex flex-wrap items-start justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold tracking-tight text-zinc-950 dark:text-[#FAFAFA]">
            LinkedIn Accounts
          </h1>
          <p className="mt-1 text-xs text-zinc-500 dark:text-[#A1A1AA]">
            Connect accounts for lookups. New accounts are automatically added to your Account Order.
          </p>
        </div>
        <Button onClick={openAdd}>
          <Plus className="h-3.5 w-3.5" />
          Add Account
        </Button>
      </div>

      <Tabs value={tab} onValueChange={(v) => setTab(v as AccountTab)}>
        <TabsList className="mb-4">
          <TabsTrigger value="ALL">
            <span>All</span>
            <span className="text-[11px] text-zinc-400 tabular-nums dark:text-[#71717A]">
              {counts.ALL}
            </span>
          </TabsTrigger>
          <TabsTrigger value="ACTIVE">
            <span>Active</span>
            <span className="text-[11px] text-zinc-400 tabular-nums dark:text-[#71717A]">
              {counts.ACTIVE}
            </span>
          </TabsTrigger>
          <TabsTrigger value="ATTENTION">
            <span>Needs Attention</span>
            <span
              className={
                counts.ATTENTION > 0
                  ? 'rounded-full bg-red-500/15 px-1.5 py-0.5 text-[10px] font-semibold text-red-600 tabular-nums dark:text-red-400'
                  : 'text-[11px] text-zinc-400 tabular-nums dark:text-[#71717A]'
              }
            >
              {counts.ATTENTION}
            </span>
          </TabsTrigger>
        </TabsList>
      </Tabs>

      {error && (
        <div
          role="alert"
          className="mb-4 rounded-md border border-red-200 bg-red-50 px-3 py-2 text-xs text-red-700 dark:border-red-500/25 dark:bg-red-500/10 dark:text-red-400"
        >
          {error}
        </div>
      )}

      <div className="overflow-x-auto rounded-lg border border-zinc-200 bg-white dark:border-[#27272A] dark:bg-[#111113]">
        <table className="w-full border-collapse text-left">
          <thead>
            <tr className="border-b border-zinc-200 dark:border-[#27272A]">
              <th className="px-4 py-2.5 text-[11px] font-medium text-zinc-500 dark:text-[#71717A]">Name</th>
              <th className="px-4 py-2.5 text-[11px] font-medium text-zinc-500 dark:text-[#71717A]">
                <span className="inline-flex items-center gap-1">
                  Daily Limit
                  <InfoTip
                    text="Maximum profiles this account checks per window (resets midnight IST) to stay safe."
                    label="About Daily Limit"
                  />
                </span>
              </th>
              <th className="px-4 py-2.5 text-[11px] font-medium text-zinc-500 dark:text-[#71717A]">Status</th>
              <th className="px-4 py-2.5 text-[11px] font-medium text-zinc-500 dark:text-[#71717A]">
                <span className="inline-flex items-center gap-1">
                  Session Key
                  <InfoTip
                    text="Your encrypted LinkedIn session cookie. Never displayed again after saving."
                    label="About Session Key"
                  />
                </span>
              </th>
              <th className="px-4 py-2.5 text-[11px] font-medium text-zinc-500 dark:text-[#71717A]">Updated (IST)</th>
              <th className="px-4 py-2.5 text-right text-[11px] font-medium text-zinc-500 dark:text-[#71717A]">Actions</th>
            </tr>
          </thead>
          <tbody>
            {loading ? (
              <TableSkeleton rows={4} cols={6} />
            ) : visibleAccounts.length === 0 ? (
              <tr>
                <td colSpan={6} className="p-0">
                  <EmptyState
                    illustration="accounts"
                    title={
                      tab === 'ATTENTION'
                        ? 'No accounts need attention'
                        : 'No LinkedIn accounts connected'
                    }
                    description={
                      tab === 'ATTENTION'
                        ? 'All connected accounts are healthy and ready.'
                        : 'Add your first account to start looking up alumni profiles.'
                    }
                    action={
                      tab !== 'ATTENTION' ? (
                        <Button size="sm" onClick={openAdd}>
                          <Plus className="h-3.5 w-3.5" />
                          Add Account
                        </Button>
                      ) : undefined
                    }
                  />
                </td>
              </tr>
            ) : (
              visibleAccounts.map((acc) => (
                <tr
                  key={acc.id}
                  className="border-b border-zinc-200 last:border-b-0 hover:bg-zinc-50 dark:border-[#27272A] dark:hover:bg-[#18181B]/60"
                >
                  <td className="px-4 py-3 font-mono text-xs font-medium text-zinc-950 dark:text-[#FAFAFA]">
                    {acc.name}
                  </td>
                  <td className="px-4 py-3">
                    <Pill className="tabular-nums">
                      {acc.rateLimit} / {acc.interval.toLowerCase()}
                    </Pill>
                  </td>
                  <td className="px-4 py-3">
                    {acc.blocked ? (
                      <span
                        title={acc.blockedReason ?? 'Account blocked'}
                        className="inline-flex items-center rounded-full border border-red-200 bg-red-50 px-2 py-0.5 text-[11px] font-medium text-red-700 dark:border-red-500/20 dark:bg-red-500/10 dark:text-red-400"
                      >
                        Needs attention{acc.blockedReason ? ` · ${acc.blockedReason}` : ''}
                      </span>
                    ) : (
                      <span className="inline-flex items-center rounded-full border border-emerald-200 bg-emerald-50 px-2 py-0.5 text-[11px] font-medium text-emerald-700 dark:border-emerald-500/20 dark:bg-emerald-500/10 dark:text-emerald-400">
                        Active
                      </span>
                    )}
                  </td>
                  <td className="px-4 py-3">
                    <Pill>Saved securely</Pill>
                  </td>
                  <td className="px-4 py-3 text-xs text-zinc-500 tabular-nums dark:text-[#A1A1AA]">
                    {formatIst(acc.updatedAt)}
                  </td>
                  <td className="px-4 py-3 text-right">
                    <div className="inline-flex items-center gap-1.5">
                      <Button variant="outline" size="sm" onClick={() => openEdit(acc)}>
                        Edit
                      </Button>
                      <Button
                        variant="destructiveGhost"
                        size="sm"
                        onClick={() => setDeleteTarget(acc)}
                      >
                        Delete
                      </Button>
                    </div>
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>

      <Dialog open={modalMode !== null} onOpenChange={(open) => !open && setModalMode(null)}>
        <DialogContent
          title={modalMode === 'edit' ? 'Edit LinkedIn Account' : 'Connect LinkedIn Account'}
          description="Your session key is encrypted at rest and never shown again after saving."
        >
          {modalMode === 'edit' && editingAccount?.blocked && (
            <div className="mb-3 rounded-md border border-amber-200 bg-amber-50 px-3 py-2 text-xs text-amber-800 dark:border-amber-500/25 dark:bg-amber-500/10 dark:text-amber-300">
              This account needs attention
              {editingAccount.blockedReason ? ` (${editingAccount.blockedReason})` : ''}. Update
              its session key to reactivate it.
            </div>
          )}

          {formError && (
            <div className="mb-3 rounded-md border border-red-200 bg-red-50 px-3 py-2 text-xs text-red-700 dark:border-red-500/25 dark:bg-red-500/10 dark:text-red-400">
              {formError}
            </div>
          )}

          <form onSubmit={handleSave} className="space-y-3.5">
            <div>
              <label className="mb-1 block text-xs font-medium text-zinc-700 dark:text-zinc-300">
                Account Label
              </label>
              <Input
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder="primary-account"
                disabled={submitting}
              />
            </div>

            <div>
              <div className="mb-1 flex items-center justify-between">
                <label className="inline-flex items-center gap-1 text-xs font-medium text-zinc-700 dark:text-zinc-300">
                  Session Key (Cookie)
                  <InfoTip
                    text="Paste the full Cookie header from your signed-in LinkedIn tab (must include li_at and JSESSIONID)."
                    label="About Session Key"
                  />
                </label>
                {modalMode === 'edit' && <Pill>Saved securely</Pill>}
              </div>
              <Textarea
                value={cookie}
                onChange={(e) => setCookie(e.target.value)}
                placeholder={
                  modalMode === 'edit'
                    ? 'Leave blank to keep the current session key'
                    : 'li_at=...; JSESSIONID="ajax:..."; ...'
                }
                className="min-h-[76px] font-mono text-xs"
                disabled={submitting}
              />
            </div>

            <div className="grid grid-cols-2 gap-3">
              <div>
                <label className="mb-1 inline-flex items-center gap-1 text-xs font-medium text-zinc-700 dark:text-zinc-300">
                  Limit
                  <InfoTip
                    text="Max profiles checked per reset window to avoid LinkedIn limits."
                    label="About Limit"
                  />
                </label>
                <NumberInput
                  min={1}
                  max={100000}
                  value={rateLimit}
                  onChange={setRateLimit}
                  disabled={submitting}
                />
              </div>
              <div>
                <label className="mb-1 block text-xs font-medium text-zinc-700 dark:text-zinc-300">
                  Reset Window
                </label>
                <select
                  value={interval}
                  onChange={(e) => setInterval(e.target.value as RateLimitInterval)}
                  disabled={submitting}
                  className="h-9 w-full rounded-md border border-zinc-200 bg-zinc-50 px-2.5 text-xs text-zinc-950 focus:border-lime-600 focus:outline-none dark:border-[#27272A] dark:bg-[#18181B] dark:text-[#FAFAFA] dark:focus:border-lime-400"
                >
                  {INTERVALS.map((iv) => (
                    <option key={iv.value} value={iv.value}>
                      {iv.label}
                    </option>
                  ))}
                </select>
              </div>
            </div>

            <div className="rounded-md border border-zinc-200 dark:border-[#27272A]">
              <button
                type="button"
                onClick={() => setShowAdvanced((v) => !v)}
                className="flex w-full items-center justify-between px-3 py-2 text-xs font-medium text-zinc-600 hover:text-zinc-900 dark:text-[#A1A1AA] dark:hover:text-[#FAFAFA] cursor-pointer"
              >
                <span className="inline-flex items-center gap-1">
                  Advanced (Browser Signature)
                  <InfoTip
                    text="Automatically filled from your current browser so it matches your session key. Change only if pasting a cookie from a different browser."
                    label="About Browser Signature"
                  />
                </span>
                <ChevronDown
                  className={
                    showAdvanced ? 'h-3.5 w-3.5 rotate-180 transition-transform' : 'h-3.5 w-3.5 transition-transform'
                  }
                />
              </button>
              {showAdvanced && (
                <div className="border-t border-zinc-200 p-3 dark:border-[#27272A]">
                  <Input
                    value={userAgent}
                    onChange={(e) => setUserAgent(e.target.value)}
                    placeholder="Mozilla/5.0 ..."
                    className="font-mono text-xs"
                    disabled={submitting}
                  />
                  <button
                    type="button"
                    onClick={() => setUserAgent(navigator.userAgent)}
                    className="mt-1.5 text-[11px] font-medium text-lime-700 hover:underline dark:text-lime-300 cursor-pointer"
                  >
                    Use current browser signature
                  </button>
                </div>
              )}
            </div>

            <div className="flex justify-end gap-2 pt-2">
              <Button type="button" variant="outline" onClick={() => setModalMode(null)}>
                Cancel
              </Button>
              <Button type="submit" disabled={submitting}>
                {submitting ? 'Saving...' : 'Save Account'}
              </Button>
            </div>
          </form>
        </DialogContent>
      </Dialog>

      <Dialog open={deleteTarget !== null} onOpenChange={(open) => !open && setDeleteTarget(null)}>
        <DialogContent
          title="Delete LinkedIn Account"
          description={
            deleteTarget && routedIds.has(deleteTarget.id)
              ? `"${deleteTarget.name}" is currently part of your Account Order.`
              : `This permanently removes "${deleteTarget?.name ?? ''}".`
          }
        >
          {deleteTarget && routedIds.has(deleteTarget.id) && (
            <div className="mb-4 rounded-md border border-amber-200 bg-amber-50 px-3 py-2 text-xs text-amber-800 dark:border-amber-500/25 dark:bg-amber-500/10 dark:text-amber-300">
              Removing this account will also remove it from your Account Order.
            </div>
          )}
          <div className="flex justify-end gap-2">
            <Button variant="outline" onClick={() => setDeleteTarget(null)} disabled={deleting}>
              Cancel
            </Button>
            <Button variant="destructive" onClick={handleDelete} disabled={deleting}>
              {deleting ? 'Deleting...' : 'Delete Account'}
            </Button>
          </div>
        </DialogContent>
      </Dialog>
    </div>
  )
}
