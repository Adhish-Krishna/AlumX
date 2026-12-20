import { useCallback, useState, type FormEvent } from 'react'
import { ApiError } from '@/api/client'
import { workersApi } from '@/api/endpoints'
import { Check, Copy, Plus, Trash2 } from '@/components/ui/animated-icons'
import { Pill } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Dialog, DialogContent } from '@/components/ui/dialog'
import { EmptyState } from '@/components/ui/empty-state'
import { InfoTip } from '@/components/ui/info-tip'
import { Input } from '@/components/ui/input'
import { ScrollArea } from '@/components/ui/scroll-area'
import { Tabs, TabsList, TabsTrigger } from '@/components/ui/tabs'
import { usePolling } from '@/hooks/usePolling'
import type { ActiveInviteSummary, InviteResponse, WorkerSummaryResponse } from '@/types/api'

type WorkerTab = 'CONNECTED' | 'DISCONNECTED' | 'REVOKED'

const WORKER_TABS: { value: WorkerTab; label: string }[] = [
  { value: 'CONNECTED', label: 'Connected' },
  { value: 'DISCONNECTED', label: 'Disconnected' },
  { value: 'REVOKED', label: 'Revoked' },
]

function formatRelative(iso: string | null): string {
  if (!iso) return 'Never'
  const diffSec = Math.max(0, Math.floor((Date.now() - new Date(iso).getTime()) / 1000))
  if (diffSec < 60) return `${diffSec}s ago`
  if (diffSec < 3600) return `${Math.floor(diffSec / 60)}m ago`
  return `${Math.floor(diffSec / 3600)}h ago`
}

export function WorkersPage() {
  const [workers, setWorkers] = useState<WorkerSummaryResponse[]>([])
  const [invites, setInvites] = useState<ActiveInviteSummary[]>([])
  const [label, setLabel] = useState('')
  const [createdInvite, setCreatedInvite] = useState<InviteResponse | null>(null)
  const [copied, setCopied] = useState(false)
  const [loading, setLoading] = useState(true)
  const [creating, setCreating] = useState(false)
  const [revokeTarget, setRevokeTarget] = useState<WorkerSummaryResponse | null>(null)
  const [activeTab, setActiveTab] = useState<WorkerTab>('CONNECTED')
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(async ({ background = false } = {}) => {
    try {
      const res = await workersApi.overview()
      setWorkers(res.workers)
      setInvites(res.invites)
      setError(null)
    } catch (err) {
      if (!background) {
        setError(err instanceof ApiError ? err.message : 'Failed to load workers.')
      }
    } finally {
      if (!background) {
        setLoading(false)
      }
    }
  }, [])

  usePolling(load, 10_000)

  const handleCreateInvite = async (e: FormEvent) => {
    e.preventDefault()
    if (!label.trim()) return
    setCreating(true)
    setError(null)
    try {
      const res = await workersApi.createInvite({ label: label.trim(), expiresInHours: 48 })
      setCreatedInvite(res)
      setLabel('')
      setCopied(false)
      await load()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Could not create invite code.')
    } finally {
      setCreating(false)
    }
  }

  const handleCopyCode = async () => {
    if (!createdInvite) return
    await navigator.clipboard.writeText(createdInvite.inviteCode)
    setCopied(true)
    window.setTimeout(() => setCopied(false), 1800)
  }

  const handleRevoke = async () => {
    if (!revokeTarget) return
    try {
      await workersApi.revoke(revokeTarget.id)
      setRevokeTarget(null)
      await load()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to revoke worker.')
    }
  }

  const handleDeleteInvite = async (id: string) => {
    try {
      await workersApi.deleteInvite(id)
      await load()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to remove invite.')
    }
  }

  const connectedWorkers = workers.filter(
    (w) => w.status !== 'REVOKED' && w.status !== 'DISCONNECTED',
  )
  const disconnectedWorkers = workers.filter((w) => w.status === 'DISCONNECTED')
  const revokedWorkers = workers.filter((w) => w.status === 'REVOKED')

  const tabCounts: Record<WorkerTab, number> = {
    CONNECTED: connectedWorkers.length,
    DISCONNECTED: disconnectedWorkers.length,
    REVOKED: revokedWorkers.length,
  }

  const visibleWorkers =
    activeTab === 'CONNECTED'
      ? connectedWorkers
      : activeTab === 'DISCONNECTED'
        ? disconnectedWorkers
        : revokedWorkers

  const isConnectedTab = activeTab === 'CONNECTED'

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold tracking-tight text-zinc-950 dark:text-[#FAFAFA]">
            Workers
          </h1>
          <p className="mt-1 text-xs text-zinc-500 dark:text-[#A1A1AA]">
            Pair student browser extensions with a one-time invite code. Workers join and leave anytime.
          </p>
        </div>
      </div>

      {error && (
        <div
          role="alert"
          className="rounded-md border border-red-200 bg-red-50 px-3 py-2 text-xs text-red-700 dark:border-red-500/25 dark:bg-red-500/10 dark:text-red-400"
        >
          {error}
        </div>
      )}

      <section className="rounded-lg border border-zinc-200 bg-white p-5 dark:border-[#27272A] dark:bg-[#111113]">
        <h2 className="text-sm font-semibold text-zinc-950 dark:text-[#FAFAFA]">
          Create Invite Code
        </h2>
        <form onSubmit={handleCreateInvite} className="mt-3 flex flex-col gap-2 sm:flex-row">
          <Input
            placeholder="Student name or label (e.g. Arun Laptop)"
            value={label}
            onChange={(e) => setLabel(e.target.value)}
            disabled={creating}
          />
          <Button type="submit" disabled={creating || !label.trim()} className="shrink-0">
            <Plus className="h-3.5 w-3.5" />
            {creating ? 'Creating...' : 'Generate Code'}
          </Button>
        </form>

        {createdInvite && (
          <div className="mt-4 flex flex-wrap items-center justify-between gap-3 rounded-md border border-lime-500/30 bg-lime-500/10 px-3 py-2.5 text-xs">
            <div className="min-w-0">
              <p className="font-medium text-zinc-950 dark:text-[#FAFAFA]">
                Invite for {createdInvite.label} (shown once)
              </p>
              <code className="mt-0.5 block truncate font-mono text-xs text-lime-800 dark:text-lime-300">
                {createdInvite.inviteCode}
              </code>
            </div>
            <Button type="button" variant="outline" size="sm" onClick={handleCopyCode}>
              {copied ? <Check className="h-3.5 w-3.5" /> : <Copy className="h-3.5 w-3.5" />}
              {copied ? 'Copied' : 'Copy Code'}
            </Button>
          </div>
        )}

        {invites.length > 0 && (
          <div className="mt-4 space-y-1.5 border-t border-zinc-200 pt-3 dark:border-[#27272A]">
            <p className="text-[11px] font-medium text-zinc-500 dark:text-[#71717A]">
              Unused invites ({invites.length})
            </p>
            {invites.map((invite) => (
              <div
                key={invite.id}
                className="flex items-center justify-between rounded-md bg-zinc-50 px-3 py-2 text-xs dark:bg-[#18181B]"
              >
                <span className="font-medium text-zinc-800 dark:text-zinc-200">{invite.label}</span>
                <div className="flex items-center gap-3 text-[11px] text-zinc-500 dark:text-[#71717A]">
                  <span>Expires {new Date(invite.expiresAt).toLocaleString()}</span>
                  <button
                    type="button"
                    aria-label={`Delete invite ${invite.label}`}
                    onClick={() => handleDeleteInvite(invite.id)}
                    className="text-zinc-400 hover:text-red-500 cursor-pointer"
                  >
                    <Trash2 className="h-3.5 w-3.5" />
                  </button>
                </div>
              </div>
            ))}
          </div>
        )}
      </section>

      <section className="space-y-3">
        <Tabs value={activeTab} onValueChange={(v) => setActiveTab(v as WorkerTab)}>
          <TabsList>
            {WORKER_TABS.map((tab) => (
              <TabsTrigger key={tab.value} value={tab.value}>
                <span>{tab.label}</span>
                <span className="text-[11px] text-zinc-400 tabular-nums dark:text-[#71717A]">
                  {tabCounts[tab.value]}
                </span>
              </TabsTrigger>
            ))}
          </TabsList>
        </Tabs>

        <div className="overflow-hidden rounded-lg border border-zinc-200 bg-white dark:border-[#27272A] dark:bg-[#111113]">
          {loading ? (
            <p className="px-5 py-8 text-center text-xs text-zinc-500">Loading workers...</p>
          ) : visibleWorkers.length === 0 ? (
            <EmptyState
              illustration="workers"
              title={
                activeTab === 'CONNECTED'
                  ? 'No connected workers yet'
                  : activeTab === 'DISCONNECTED'
                    ? 'No disconnected workers'
                    : 'No revoked workers'
              }
              description={
                activeTab === 'CONNECTED'
                  ? 'Generate an invite code above and paste it into the extension to start.'
                  : activeTab === 'DISCONNECTED'
                    ? 'Workers that disconnect themselves will appear here.'
                    : 'Revoked workers are kept here for history.'
              }
            />
          ) : (
            <ScrollArea orientation="horizontal">
              <table className="w-full text-left text-xs">
                <thead className="border-b border-zinc-200 bg-zinc-50 text-[11px] text-zinc-500 dark:border-[#27272A] dark:bg-[#18181B] dark:text-[#A1A1AA]">
                  <tr>
                    <th className="px-4 py-2.5 font-medium">Name</th>
                    <th className="px-4 py-2.5 font-medium">State</th>
                    <th className="px-4 py-2.5 font-medium">
                      <span className="inline-flex items-center gap-1">
                        Today (IST)
                        <InfoTip
                          text={
                            isConnectedTab
                              ? 'Profiles leased today; resets at 12:00 AM IST.'
                              : 'Profiles leased today before leaving; resets at 12:00 AM IST.'
                          }
                        />
                      </span>
                    </th>
                    <th className="px-4 py-2.5 font-medium">Last IP</th>
                    <th className="px-4 py-2.5 font-medium">Last Seen</th>
                    {isConnectedTab && (
                      <>
                        <th className="px-4 py-2.5 font-medium">Active Profile</th>
                        <th className="px-4 py-2.5 text-right font-medium">Action</th>
                      </>
                    )}
                  </tr>
                </thead>
                <tbody className="divide-y divide-zinc-200 dark:divide-[#27272A]">
                  {visibleWorkers.map((worker) => (
                    <tr key={worker.id}>
                      <td className="px-4 py-3 font-medium text-zinc-950 dark:text-[#FAFAFA]">
                        {worker.name}
                      </td>
                      <td className="px-4 py-3">
                        <Pill
                          variant={
                            worker.status === 'BLOCKED' || worker.status === 'REVOKED'
                              ? 'amber'
                              : worker.status === 'DISCONNECTED'
                                ? 'neutral'
                                : worker.online
                                  ? 'lime'
                                  : 'neutral'
                          }
                        >
                          {worker.status === 'REVOKED'
                            ? 'Revoked'
                            : worker.status === 'DISCONNECTED'
                              ? 'Disconnected'
                              : worker.status === 'BLOCKED'
                                ? 'Blocked'
                                : worker.online
                                  ? 'Online'
                                  : 'Offline'}
                        </Pill>
                      </td>
                      <td className="px-4 py-3 text-zinc-600 tabular-nums dark:text-[#A1A1AA]">
                        {worker.todayCount} / {worker.dailyLimit}
                      </td>
                      <td className="px-4 py-3 font-mono text-[11px] text-zinc-600 dark:text-[#A1A1AA]">
                        {worker.lastIp || '—'}
                      </td>
                      <td className="px-4 py-3 text-zinc-600 tabular-nums dark:text-[#A1A1AA]">
                        {formatRelative(worker.lastSeenAt)}
                      </td>
                      {isConnectedTab && (
                        <>
                          <td className="px-4 py-3 font-mono text-[11px] text-zinc-600 dark:text-[#A1A1AA]">
                            {worker.activeSlug || '—'}
                          </td>
                          <td className="px-4 py-3 text-right">
                            <Button
                              type="button"
                              variant="ghost"
                              size="sm"
                              onClick={() => setRevokeTarget(worker)}
                              className="text-red-600 hover:bg-red-500/10 hover:text-red-600 dark:text-red-400"
                            >
                              Revoke
                            </Button>
                          </td>
                        </>
                      )}
                    </tr>
                  ))}
                </tbody>
              </table>
            </ScrollArea>
          )}
        </div>
      </section>

      <Dialog open={revokeTarget !== null} onOpenChange={(open) => { if (!open) setRevokeTarget(null) }}>
        <DialogContent
          title="Revoke worker?"
          description="They will be disconnected immediately and any active profile lease will return to the queue."
        >
          <div className="space-y-3">
            <p className="text-xs text-zinc-600 dark:text-[#A1A1AA]">
              Worker: <strong>{revokeTarget?.name}</strong>
            </p>
            <div className="flex justify-end gap-2 pt-2">
              <Button variant="outline" size="sm" onClick={() => setRevokeTarget(null)}>
                Cancel
              </Button>
              <Button
                size="sm"
                onClick={handleRevoke}
                className="bg-red-600 text-white hover:bg-red-700 dark:bg-red-600 dark:text-white dark:hover:bg-red-700"
              >
                Revoke Worker
              </Button>
            </div>
          </div>
        </DialogContent>
      </Dialog>
    </div>
  )
}
