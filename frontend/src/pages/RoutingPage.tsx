import { ArrowDown, ArrowUp, Trash2, X } from 'lucide-react'
import { useCallback, useEffect, useMemo, useState } from 'react'
import { ApiError } from '@/api/client'
import { accountsApi, routingApi } from '@/api/endpoints'
import { Pill } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent } from '@/components/ui/dialog'
import { Input } from '@/components/ui/input'
import type { AccountResponse, RoutingResponse } from '@/types/api'

function ordinalLabel(index: number): string {
  if (index === 0) return '1st · Primary'
  if (index === 1) return '2nd · Fallback'
  if (index === 2) return '3rd · Fallback'
  return `${index + 1}th · Fallback`
}

export function RoutingPage() {
  const [accounts, setAccounts] = useState<AccountResponse[]>([])
  const [existingRouting, setExistingRouting] = useState<RoutingResponse | null>(null)
  const [chainName, setChainName] = useState('default-routing')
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
        setChainName(current.name)
        const sorted = [...current.chain].sort((a, b) => a.position - b.position)
        setChainAccountIds(sorted.map((c) => c.accountId))
      } else {
        setChainName('default-routing')
        setChainAccountIds([])
      }
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load routing configuration.')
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
      return chainAccountIds.length > 0 || chainName !== 'default-routing'
    }
    const origIds = [...existingRouting.chain]
      .sort((a, b) => a.position - b.position)
      .map((c) => c.accountId)
    return (
      chainName.trim() !== existingRouting.name ||
      origIds.length !== chainAccountIds.length ||
      origIds.some((id, idx) => id !== chainAccountIds[idx])
    )
  }, [existingRouting, chainName, chainAccountIds])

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
      setChainName(existingRouting.name)
      setChainAccountIds(
        [...existingRouting.chain]
          .sort((a, b) => a.position - b.position)
          .map((c) => c.accountId),
      )
    } else {
      setChainName('default-routing')
      setChainAccountIds([])
    }
    setError(null)
    setSavedMsg(null)
  }

  const handleSave = async () => {
    setError(null)
    setSavedMsg(null)
    if (!chainName.trim()) {
      setError('Routing name is required.')
      return
    }
    if (chainAccountIds.length === 0) {
      setError('Add at least one LinkedIn account to the fallback chain.')
      return
    }

    const chainPayload = chainAccountIds.map((accountId, position) => ({
      accountId,
      position,
    }))

    setSaving(true)
    try {
      if (existingRouting) {
        await routingApi.edit({
          id: existingRouting.id,
          name: chainName.trim(),
          chain: chainPayload,
        })
      } else {
        await routingApi.create({
          name: chainName.trim(),
          chain: chainPayload,
        })
      }
      await loadData()
      setSavedMsg('Fallback routing chain saved.')
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to save routing chain.')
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
      setError(err instanceof ApiError ? err.message : 'Failed to delete routing chain.')
      setConfirmDeleteOpen(false)
    } finally {
      setDeleting(false)
    }
  }

  return (
    <div className="mx-auto max-w-3xl">
      <div className="mb-5 flex flex-wrap items-start justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold tracking-tight text-zinc-950 dark:text-[#FAFAFA]">
            Fallback Routing
          </h1>
          <p className="mt-1 text-xs text-zinc-500 dark:text-[#A1A1AA]">
            Single active chain; fails over sequentially when an account hits a rate limit or block.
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

      <div className="overflow-hidden rounded-lg border border-zinc-200 bg-white dark:border-[#27272A] dark:bg-[#111113]">
        <div className="border-b border-zinc-200 px-4 py-3 dark:border-[#27272A]">
          <label
            htmlFor="routing-name"
            className="mb-1 block text-[11px] font-medium text-zinc-500 dark:text-[#71717A]"
          >
            Chain Name
          </label>
          <Input
            id="routing-name"
            value={chainName}
            onChange={(e) => {
              setChainName(e.target.value)
              setSavedMsg(null)
            }}
            disabled={loading || saving}
            className="max-w-xs"
          />
        </div>

        {loading ? (
          <div className="px-4 py-8 text-center text-xs text-zinc-500 dark:text-[#71717A]">
            Loading routing chain...
          </div>
        ) : chainAccountIds.length === 0 ? (
          <div className="border-b border-zinc-200 px-4 py-8 text-center text-xs text-zinc-500 dark:border-[#27272A] dark:text-[#71717A]">
            No accounts in the fallback chain yet. Select an account below to begin.
          </div>
        ) : (
          <div>
            {chainAccountIds.map((id, idx) => {
              const acc = accountById.get(id)
              return (
                <div
                  key={id}
                  className="flex flex-wrap items-center justify-between gap-3 border-b border-zinc-200 px-4 py-3 dark:border-[#27272A]"
                >
                  <div className="flex flex-wrap items-center gap-3">
                    <span
                      className={
                        idx === 0
                          ? 'min-w-[92px] text-[11px] font-semibold text-lime-700 dark:text-lime-400'
                          : 'min-w-[92px] text-[11px] font-medium text-zinc-500 dark:text-[#A1A1AA]'
                      }
                    >
                      {ordinalLabel(idx)}
                    </span>
                    <span className="font-mono text-xs font-medium text-zinc-950 dark:text-[#FAFAFA]">
                      {acc?.name ?? id}
                    </span>
                    {acc && (
                      <Pill className="tabular-nums">
                        {acc.rateLimit} / {acc.interval} · IST
                      </Pill>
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
            aria-label="Add account to chain"
            className="h-9 w-full rounded-md border border-zinc-200 bg-zinc-50 px-3 text-xs text-zinc-700 focus:border-lime-500 focus:outline-none disabled:opacity-50 dark:border-[#27272A] dark:bg-[#18181B] dark:text-[#A1A1AA] dark:focus:border-lime-400"
          >
            <option value="">
              {availableAccounts.length === 0
                ? 'All accounts are already in the chain'
                : '+ Add account to chain...'}
            </option>
            {availableAccounts.map((acc) => (
              <option key={acc.id} value={acc.id}>
                {acc.name} ({acc.rateLimit} / {acc.interval} · IST)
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
                Delete Chain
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
              {saving ? 'Saving...' : 'Save Chain'}
            </Button>
          </div>
        </div>
      </div>

      <Dialog open={confirmDeleteOpen} onOpenChange={setConfirmDeleteOpen}>
        <DialogContent
          title="Delete Fallback Chain"
          description="Scraping will pause until a new routing chain is created."
        >
          <div className="flex justify-end gap-2">
            <Button variant="outline" onClick={() => setConfirmDeleteOpen(false)} disabled={deleting}>
              Cancel
            </Button>
            <Button variant="destructive" onClick={handleDelete} disabled={deleting}>
              {deleting ? 'Deleting...' : 'Delete Chain'}
            </Button>
          </div>
        </DialogContent>
      </Dialog>
    </div>
  )
}
