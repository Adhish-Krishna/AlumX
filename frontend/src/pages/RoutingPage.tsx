import { ArrowDown, ArrowUp, Plus, Trash2, X } from 'lucide-react'
import { useCallback, useEffect, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { accountsApi, routingApi } from '@/api/endpoints'
import { AppLoader } from '@/components/ui/app-loader'
import { Pill } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent } from '@/components/ui/dialog'
import { EmptyState } from '@/components/ui/empty-state'
import { InfoTip } from '@/components/ui/info-tip'
import type { AccountResponse, RoutingResponse } from '@/types/api'

const DEFAULT_CHAIN_NAME = 'default-routing'

function ordinalLabel(index: number): string {
  if (index === 0) return '1. Primary'
  return `${index + 1}. Backup`
}

export function RoutingPage() {
  const navigate = useNavigate()
  const [accounts, setAccounts] = useState<AccountResponse[]>([])
  const [existingRouting, setExistingRouting] = useState<RoutingResponse | null>(null)
  const [chainAccountIds, setChainAccountIds] = useState<string[]>([])
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [deleting, setDeleting] = useState(false)
  const [confirmDeleteOpen, setConfirmDeleteOpen] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [savedMsg, setSavedMsg] = useState<string | null>(null)

  const loadData = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const [accList, routings] = await Promise.all([accountsApi.list(), routingApi.list()])
      setAccounts(accList)
      const current = routings[0] ?? null
      setExistingRouting(current)
      if (current) {
        const sorted = [...current.chain].sort((a, b) => a.position - b.position)
        setChainAccountIds(sorted.map((c) => c.accountId))
      } else {
        setChainAccountIds([])
      }
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load account order.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    void loadData()
  }, [loadData])

  const accountById = useMemo(
    () => new Map(accounts.map((a) => [a.id, a])),
    [accounts],
  )

  const availableAccounts = useMemo(
    () => accounts.filter((a) => !chainAccountIds.includes(a.id)),
    [accounts, chainAccountIds],
  )

  const isDirty = useMemo(() => {
    if (!existingRouting) {
      return chainAccountIds.length > 0
    }
    const origIds = [...existingRouting.chain]
      .sort((a, b) => a.position - b.position)
      .map((c) => c.accountId)
    return (
      origIds.length !== chainAccountIds.length ||
      origIds.some((id, idx) => id !== chainAccountIds[idx])
    )
  }, [existingRouting, chainAccountIds])

  const moveItem = (index: number, delta: -1 | 1) => {
    const target = index + delta
    if (target < 0 || target >= chainAccountIds.length) return
    setChainAccountIds((prev) => {
      const copy = [...prev]
      const [moved] = copy.splice(index, 1)
      copy.splice(target, 0, moved)
      return copy
    })
    setSavedMsg(null)
  }

  const removeItem = (index: number) => {
    setChainAccountIds((prev) => prev.filter((_, i) => i !== index))
    setSavedMsg(null)
  }

  const addAccount = (accountId: string) => {
    if (!accountId || chainAccountIds.includes(accountId)) return
    setChainAccountIds((prev) => [...prev, accountId])
    setSavedMsg(null)
  }

  const handleDiscard = () => {
    if (existingRouting) {
      setChainAccountIds(
        [...existingRouting.chain]
          .sort((a, b) => a.position - b.position)
          .map((c) => c.accountId),
      )
    } else {
      setChainAccountIds([])
    }
    setError(null)
    setSavedMsg(null)
  }

  const handleSave = async () => {
    setError(null)
    setSavedMsg(null)
    if (chainAccountIds.length === 0) {
      setError('Add at least one LinkedIn account to the order.')
      return
    }

    const chainPayload = chainAccountIds.map((accountId, position) => ({
      accountId,
      position,
    }))
    const nameToSave = existingRouting?.name || DEFAULT_CHAIN_NAME

    setSaving(true)
    try {
      if (existingRouting) {
        await routingApi.edit({
          id: existingRouting.id,
          name: nameToSave,
          chain: chainPayload,
        })
      } else {
        await routingApi.create({
          name: nameToSave,
          chain: chainPayload,
        })
      }
      await loadData()
      setSavedMsg('Account order saved.')
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to save account order.')
    } finally {
      setSaving(false)
    }
  }

  const handleDelete = async () => {
    if (!existingRouting) return
    setDeleting(true)
    try {
      await routingApi.delete(existingRouting.id)
      setConfirmDeleteOpen(false)
      await loadData()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to clear account order.')
      setConfirmDeleteOpen(false)
    } finally {
      setDeleting(false)
    }
  }

  return (
    <div className="mx-auto max-w-3xl">
      <div className="mb-5 flex flex-wrap items-start justify-between gap-3">
        <div>
          <div className="flex items-center gap-1.5">
            <h1 className="text-xl font-semibold tracking-tight text-zinc-950 dark:text-[#FAFAFA]">
              Account Order
            </h1>
            <InfoTip
              text="AlumX uses your primary account first. If it hits its daily limit or gets blocked, it automatically switches to the next backup account."
              label="About Account Order"
            />
          </div>
          <p className="mt-1 text-xs text-zinc-500 dark:text-[#A1A1AA]">
            Choose which LinkedIn account runs first, and which backups take over if needed.
          </p>
        </div>
        {isDirty && <Pill variant="amber">Unsaved changes</Pill>}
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

      {!loading && accounts.length === 1 && (
        <div className="mb-4 rounded-md border border-zinc-200 bg-zinc-50 px-3.5 py-2.5 text-xs text-zinc-600 dark:border-[#27272A] dark:bg-[#111113] dark:text-[#A1A1AA]">
          Add a second LinkedIn account to enable automatic backup switching if your primary account hits its daily limit.
        </div>
      )}

      <div className="overflow-hidden rounded-lg border border-zinc-200 bg-white dark:border-[#27272A] dark:bg-[#111113]">
        {loading ? (
          <div className="py-10">
            <AppLoader size="sm" label="Loading account order..." />
          </div>
        ) : chainAccountIds.length === 0 ? (
          <div className="border-b border-zinc-200 dark:border-[#27272A]">
            <EmptyState
              illustration="routing"
              title="No account order configured"
              description={
                accounts.length === 0
                  ? 'Connect a LinkedIn account and it will automatically be placed first.'
                  : 'Select an account below to set your primary lookup account.'
              }
              action={
                accounts.length === 0 ? (
                  <Button size="sm" onClick={() => navigate('/accounts')}>
                    <Plus className="h-3.5 w-3.5" />
                    Add Account
                  </Button>
                ) : undefined
              }
            />
          </div>
        ) : (
          <div>
            {chainAccountIds.map((id, idx) => {
              const acc = accountById.get(id)
              return (
                <div
                  key={id}
                  className="flex flex-wrap items-center justify-between gap-3 border-b border-zinc-200 px-4 py-3.5 dark:border-[#27272A]"
                >
                  <div className="flex flex-wrap items-center gap-3">
                    <span
                      className={
                        idx === 0
                          ? 'min-w-[84px] text-[11px] font-semibold text-lime-700 dark:text-lime-300'
                          : 'min-w-[84px] text-[11px] font-medium text-zinc-500 dark:text-[#A1A1AA]'
                      }
                    >
                      {ordinalLabel(idx)}
                    </span>
                    <span className="font-mono text-xs font-medium text-zinc-950 dark:text-[#FAFAFA]">
                      {acc?.name ?? id}
                    </span>
                    {acc && (
                      <>
                        <Pill className="tabular-nums">
                          {acc.rateLimit} / {acc.interval.toLowerCase()}
                        </Pill>
                        {acc.blocked ? (
                          <Pill variant="amber">Needs attention</Pill>
                        ) : (
                          <span className="inline-flex items-center rounded-full border border-emerald-200 bg-emerald-50 px-2 py-0.5 text-[11px] font-medium text-emerald-700 dark:border-emerald-500/20 dark:bg-emerald-500/10 dark:text-emerald-400">
                            Active
                          </span>
                        )}
                      </>
                    )}
                  </div>

                  <div className="flex items-center gap-1">
                    <Button
                      type="button"
                      variant="outline"
                      size="icon"
                      onClick={() => moveItem(idx, -1)}
                      disabled={idx === 0 || saving}
                      aria-label={`Move ${acc?.name ?? 'account'} up`}
                    >
                      <ArrowUp className="h-3.5 w-3.5" />
                    </Button>
                    <Button
                      type="button"
                      variant="outline"
                      size="icon"
                      onClick={() => moveItem(idx, 1)}
                      disabled={idx === chainAccountIds.length - 1 || saving}
                      aria-label={`Move ${acc?.name ?? 'account'} down`}
                    >
                      <ArrowDown className="h-3.5 w-3.5" />
                    </Button>
                    <Button
                      type="button"
                      variant="outline"
                      size="icon"
                      onClick={() => removeItem(idx)}
                      disabled={saving}
                      aria-label={`Remove ${acc?.name ?? 'account'}`}
                    >
                      <X className="h-3.5 w-3.5" />
                    </Button>
                  </div>
                </div>
              )
            })}
          </div>
        )}

        <div className="p-4">
          <select
            value=""
            onChange={(e) => addAccount(e.target.value)}
            disabled={loading || saving || availableAccounts.length === 0}
            aria-label="Add backup account"
            className="h-9 w-full rounded-md border border-zinc-200 bg-zinc-50 px-3 text-xs text-zinc-700 focus:border-lime-600 focus:outline-none disabled:opacity-50 dark:border-[#27272A] dark:bg-[#18181B] dark:text-[#A1A1AA] dark:focus:border-lime-400"
          >
            <option value="">
              {availableAccounts.length === 0
                ? 'All connected accounts are already in this order'
                : '+ Add backup account...'}
            </option>
            {availableAccounts.map((acc) => (
              <option key={acc.id} value={acc.id}>
                {acc.name} ({acc.rateLimit} / {acc.interval.toLowerCase()})
              </option>
            ))}
          </select>
        </div>

        <div className="flex flex-wrap items-center justify-between gap-2 border-t border-zinc-200 px-4 py-3 dark:border-[#27272A]">
          <div>
            {existingRouting && (
              <Button
                type="button"
                variant="destructiveGhost"
                onClick={() => setConfirmDeleteOpen(true)}
                disabled={saving || deleting}
              >
                <Trash2 className="h-3.5 w-3.5" />
                Clear Order
              </Button>
            )}
          </div>
          <div className="flex items-center gap-2">
            <Button
              type="button"
              variant="outline"
              onClick={handleDiscard}
              disabled={!isDirty || saving}
            >
              Discard
            </Button>
            <Button
              type="button"
              onClick={handleSave}
              disabled={(!isDirty && Boolean(existingRouting)) || saving || chainAccountIds.length === 0}
            >
              {saving ? 'Saving...' : 'Save Order'}
            </Button>
          </div>
        </div>
      </div>

      <Dialog open={confirmDeleteOpen} onOpenChange={setConfirmDeleteOpen}>
        <DialogContent
          title="Clear Account Order"
          description="Profile lookups will pause until at least one account is placed back in the order."
        >
          <div className="flex justify-end gap-2">
            <Button variant="outline" onClick={() => setConfirmDeleteOpen(false)} disabled={deleting}>
              Cancel
            </Button>
            <Button variant="destructive" onClick={handleDelete} disabled={deleting}>
              {deleting ? 'Clearing...' : 'Clear Order'}
            </Button>
          </div>
        </DialogContent>
      </Dialog>
    </div>
  )
}
