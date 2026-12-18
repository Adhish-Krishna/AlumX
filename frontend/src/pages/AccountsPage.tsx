import { Plus } from 'lucide-react'
import { useCallback, useEffect, useState, type FormEvent } from 'react'
import { ApiError } from '@/api/client'
import { accountsApi, routingApi } from '@/api/endpoints'
import { Pill } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent } from '@/components/ui/dialog'
import { Input, Textarea } from '@/components/ui/input'
import { formatIst } from '@/lib/time'
import type { AccountResponse, RateLimitInterval } from '@/types/api'

const INTERVALS: RateLimitInterval[] = ['SECOND', 'MINUTE', 'HOUR', 'DAY', 'MONTH']

export function AccountsPage() {
  const [accounts, setAccounts] = useState<AccountResponse[]>([])
  const [routedIds, setRoutedIds] = useState<Set<string>>(new Set())
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const [modalMode, setModalMode] = useState<'add' | 'edit' | null>(null)
  const [editingAccount, setEditingAccount] = useState<AccountResponse | null>(null)
  const [name, setName] = useState('')
  const [cookie, setCookie] = useState('')
  const [userAgent, setUserAgent] = useState('')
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

  const openAdd = () => {
    setModalMode('add')
    setEditingAccount(null)
    setName('')
    setCookie('')
    setUserAgent('')
    setRateLimit('30')
    setInterval('DAY')
    setFormError(null)
  }

  const openEdit = (account: AccountResponse) => {
    setModalMode('edit')
    setEditingAccount(account)
    setName(account.name)
    setCookie('')
    setUserAgent('')
    setRateLimit(String(account.rateLimit))
    setInterval(account.interval)
    setFormError(null)
  }

  const handleSave = async (e: FormEvent) => {
    e.preventDefault()
    setFormError(null)

    const limitNum = Number(rateLimit)
    if (!name.trim()) {
      setFormError('Account name is required.')
      return
    }
    if (modalMode === 'add' && !cookie.trim()) {
      setFormError('LinkedIn Cookie is required.')
      return
    }
    if (!userAgent.trim()) {
      setFormError('User-Agent is required.')
      return
    }
    if (!Number.isInteger(limitNum) || limitNum < 1 || limitNum > 100000) {
      setFormError('Rate limit must be an integer between 1 and 100,000.')
      return
    }

    setSubmitting(true)
    try {
      if (modalMode === 'add') {
        await accountsApi.add({
          name: name.trim(),
          cookie: cookie.trim(),
          userAgent: userAgent.trim(),
          rateLimit: limitNum,
          interval,
        })
      } else if (modalMode === 'edit' && editingAccount) {
        await accountsApi.edit({
          id: editingAccount.id,
          name: name.trim(),
          cookie: cookie.trim() ? cookie.trim() : null,
          userAgent: userAgent.trim(),
          rateLimit: limitNum,
          interval,
        })
      }
      setModalMode(null)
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
      <div className="mb-5 flex flex-wrap items-start justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold tracking-tight text-zinc-950 dark:text-[#FAFAFA]">
            LinkedIn Accounts
          </h1>
          <p className="mt-1 text-xs text-zinc-500 dark:text-[#A1A1AA]">
            Manage scraping accounts and IST rate limits.
          </p>
        </div>
        <Button onClick={openAdd}>
          <Plus className="h-3.5 w-3.5" />
          Add Account
        </Button>
      </div>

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
              <th className="px-4 py-2.5 text-[11px] font-medium text-zinc-500 dark:text-[#71717A]">Rate Limit</th>
              <th className="px-4 py-2.5 text-[11px] font-medium text-zinc-500 dark:text-[#71717A]">Status</th>
              <th className="px-4 py-2.5 text-[11px] font-medium text-zinc-500 dark:text-[#71717A]">Cookie</th>
              <th className="px-4 py-2.5 text-[11px] font-medium text-zinc-500 dark:text-[#71717A]">Updated (IST)</th>
              <th className="px-4 py-2.5 text-right text-[11px] font-medium text-zinc-500 dark:text-[#71717A]">Actions</th>
            </tr>
          </thead>
          <tbody>
            {loading ? (
              <tr>
                <td colSpan={6} className="px-4 py-8 text-center text-xs text-zinc-500 dark:text-[#71717A]">
                  Loading accounts...
                </td>
              </tr>
            ) : accounts.length === 0 ? (
              <tr>
                <td colSpan={6} className="px-4 py-10 text-center text-xs text-zinc-500 dark:text-[#71717A]">
                  No LinkedIn accounts configured yet. Add one to start scraping.
                </td>
              </tr>
            ) : (
              accounts.map((acc) => (
                <tr
                  key={acc.id}
                  className="border-b border-zinc-200 last:border-b-0 hover:bg-zinc-50 dark:border-[#27272A] dark:hover:bg-[#18181B]/60"
                >
                  <td className="px-4 py-3 font-mono text-xs font-medium text-zinc-950 dark:text-[#FAFAFA]">
                    {acc.name}
                  </td>
                  <td className="px-4 py-3">
                    <Pill className="tabular-nums">
                      {acc.rateLimit} / {acc.interval} · IST
                    </Pill>
                  </td>
                  <td className="px-4 py-3">
                    {acc.blocked ? (
                      <span
                        title={acc.blockedReason ?? 'Blocked after 3 consecutive errors'}
                        className="inline-flex items-center rounded-full border border-red-200 bg-red-50 px-2 py-0.5 text-[11px] font-medium text-red-700 dark:border-red-500/20 dark:bg-red-500/10 dark:text-red-400"
                      >
                        Blocked ({acc.consecutiveErrors} errors)
                      </span>
                    ) : (
                      <span className="inline-flex items-center rounded-full border border-emerald-200 bg-emerald-50 px-2 py-0.5 text-[11px] font-medium text-emerald-700 dark:border-emerald-500/20 dark:bg-emerald-500/10 dark:text-emerald-400">
                        Active
                      </span>
                    )}
                  </td>
                  <td className="px-4 py-3">
                    <Pill>Stored · write-only</Pill>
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
          title={modalMode === 'edit' ? 'Edit LinkedIn Account' : 'Add LinkedIn Account'}
          description="Credentials are encrypted at rest and never returned by the API."
        >
          {modalMode === 'edit' && editingAccount?.blocked && (
            <div className="mb-3 rounded-md border border-amber-200 bg-amber-50 px-3 py-2 text-xs text-amber-800 dark:border-amber-500/25 dark:bg-amber-500/10 dark:text-amber-300">
              This account is blocked after {editingAccount.consecutiveErrors} consecutive errors
              {editingAccount.blockedReason ? ` (${editingAccount.blockedReason})` : ''}. Update
              its Cookie or User-Agent to unblock it.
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
                Account Name
              </label>
              <Input
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder="psg-alumni-bot-01"
                disabled={submitting}
              />
            </div>

            <div>
              <div className="mb-1 flex items-center justify-between">
                <label className="text-xs font-medium text-zinc-700 dark:text-zinc-300">
                  Full Cookie Header
                </label>
                {modalMode === 'edit' && <Pill>Cookie stored · write-only</Pill>}
              </div>
              <Textarea
                value={cookie}
                onChange={(e) => setCookie(e.target.value)}
                placeholder={
                  modalMode === 'edit'
                    ? 'Leave blank to keep existing cookie'
                    : 'li_at=...; JSESSIONID="ajax:..."; ...'
                }
                className="min-h-[76px] font-mono text-xs"
                disabled={submitting}
              />
            </div>

            <div>
              <label className="mb-1 block text-xs font-medium text-zinc-700 dark:text-zinc-300">
                Matching User-Agent
              </label>
              <Input
                value={userAgent}
                onChange={(e) => setUserAgent(e.target.value)}
                placeholder="Mozilla/5.0 (Windows NT 10.0; Win64; x64)..."
                className="font-mono text-xs"
                disabled={submitting}
              />
            </div>

            <div className="grid grid-cols-2 gap-3">
              <div>
                <label className="mb-1 block text-xs font-medium text-zinc-700 dark:text-zinc-300">
                  Rate Limit
                </label>
                <Input
                  type="number"
                  min={1}
                  max={100000}
                  value={rateLimit}
                  onChange={(e) => setRateLimit(e.target.value)}
                  className="tabular-nums"
                  disabled={submitting}
                />
              </div>
              <div>
                <label className="mb-1 block text-xs font-medium text-zinc-700 dark:text-zinc-300">
                  IST Reset Interval
                </label>
                <select
                  value={interval}
                  onChange={(e) => setInterval(e.target.value as RateLimitInterval)}
                  disabled={submitting}
                  className="h-9 w-full rounded-md border border-zinc-200 bg-zinc-50 px-2.5 text-sm text-zinc-950 focus:border-blue-600 focus:outline-none dark:border-[#27272A] dark:bg-[#18181B] dark:text-[#FAFAFA]"
                >
                  {INTERVALS.map((iv) => (
                    <option key={iv} value={iv}>
                      {iv}
                    </option>
                  ))}
                </select>
              </div>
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
              ? `"${deleteTarget.name}" is currently part of the active Fallback Routing chain.`
              : `This permanently removes "${deleteTarget?.name ?? ''}".`
          }
        >
          {deleteTarget && routedIds.has(deleteTarget.id) && (
            <div className="mb-4 rounded-md border border-amber-200 bg-amber-50 px-3 py-2 text-xs text-amber-800 dark:border-amber-500/25 dark:bg-amber-500/10 dark:text-amber-300">
              Warning: removing this account may affect your Fallback Routing chain.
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
