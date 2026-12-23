import { memo, useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { profilesApi, workersApi } from '@/api/endpoints'
import {
  Check,
  ChevronLeft,
  ChevronRight,
  Download,
  ExternalLink,
  Pencil,
  Plus,
  RotateCcw,
  Search,
  Trash2,
  UserCheck,
  X,
} from '@/components/ui/animated-icons'
import { TableSkeleton } from '@/components/ui/app-loader'
import { Pill, StatusBadge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { Dialog, DialogContent } from '@/components/ui/dialog'
import { EmptyState } from '@/components/ui/empty-state'
import { InfoTip } from '@/components/ui/info-tip'
import { Input } from '@/components/ui/input'
import { ScrollArea } from '@/components/ui/scroll-area'
import { Sheet, SheetContent } from '@/components/ui/sheet'
import { Tabs, TabsList, TabsTrigger } from '@/components/ui/tabs'
import { usePolling } from '@/hooks/usePolling'
import { allowHttpsUrl } from '@/lib/linkedin'
import { formatIst } from '@/lib/time'
import type {
  AdminProfileCounts,
  AlumniStatus,
  DetailedProfileResponse,
  NoteItem,
} from '@/types/api'

type TabFilter = 'ALL' | AlumniStatus | 'NEEDS_REVIEW'

const STATUS_TABS: { value: TabFilter; label: string; tip?: string }[] = [
  { value: 'ALL', label: 'All' },
  { value: 'SCHEDULED', label: 'Scheduled', tip: 'Waiting for its scheduled lookup time.' },
  { value: 'PROCESSING', label: 'Running', tip: 'Currently fetching profile details.' },
  { value: 'FINISHED', label: 'Finished' },
  { value: 'FAILED', label: 'Failed' },
]

const PAGE_SIZE_OPTIONS = [10, 25, 50, 100] as const

function getPageNumbers(current: number, total: number): (number | 'ellipsis')[] {
  if (total <= 7) {
    return Array.from({ length: total }, (_, i) => i + 1)
  }
  const pages: (number | 'ellipsis')[] = [1]
  if (current > 3) pages.push('ellipsis')
  const start = Math.max(2, current - 1)
  const end = Math.min(total - 1, current + 1)
  for (let p = start; p <= end; p += 1) {
    pages.push(p)
  }
  if (current < total - 2) pages.push('ellipsis')
  pages.push(total)
  return pages
}

function initialsFor(name: string | null, slug: string): string {
  const source = (name || slug).trim()
  const parts = source.split(/[\s-]+/).filter(Boolean)
  if (parts.length >= 2) return (parts[0][0] + parts[1][0]).toUpperCase()
  return source.slice(0, 2).toUpperCase()
}

function getDisplayTimeIso(profile: DetailedProfileResponse): string {
  return profile.status === 'SCHEDULED' && profile.scheduled
    ? profile.scheduled
    : profile.updatedAt
}

interface ProfileRowProps {
  profile: DetailedProfileResponse
  selected: boolean
  retrying: boolean
  approving: boolean
  onSelect: (slug: string, checked: boolean) => void
  onOpen: (profile: DetailedProfileResponse) => void
  onRetry: (slug: string) => void
  onApprove: (profile: DetailedProfileResponse) => void
  onDelete: (profile: DetailedProfileResponse) => void
}

const ProfileRow = memo(function ProfileRow({
  profile,
  selected,
  retrying,
  approving,
  onSelect,
  onOpen,
  onRetry,
  onApprove,
  onDelete,
}: ProfileRowProps) {
  const latest = profile.positions.find((p) => p.latest) ?? profile.positions[0]
  const safePic = allowHttpsUrl(profile.profilePic)
  const isFailed = profile.status === 'FAILED'
  const isFinished = profile.status === 'FINISHED'
  const canRetry = isFailed || isFinished
  const isProcessing = profile.status === 'PROCESSING'
  const isNotMatched = profile.filterMatched === false
  const timeIso = getDisplayTimeIso(profile)

  return (
    <tr
      onClick={() => onOpen(profile)}
      className="group cursor-pointer border-b border-zinc-200 last:border-b-0 hover:bg-zinc-50 dark:border-[#27272A] dark:hover:bg-[#18181B]"
    >
      <td className="px-4 py-3" onClick={(e) => e.stopPropagation()}>
        <Checkbox
          disabled={!isFailed}
          checked={selected}
          onCheckedChange={(checked) => onSelect(profile.slug, checked === true)}
          aria-label={`Select ${profile.slug}`}
        />
      </td>

      <td className="px-4 py-3">
        <div className="flex items-center gap-3">
          {safePic ? (
            <img
              src={safePic}
              alt={profile.name ?? profile.slug}
              loading="lazy"
              className="h-9 w-9 shrink-0 rounded-full border border-zinc-200 object-cover dark:border-[#27272A]"
            />
          ) : (
            <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full border border-zinc-200 bg-zinc-100 text-[11px] font-semibold text-zinc-600 dark:border-[#27272A] dark:bg-[#18181B] dark:text-zinc-300">
              {initialsFor(profile.name, profile.slug)}
            </div>
          )}
          <div className="min-w-0">
            <div className="truncate text-xs font-medium text-zinc-950 dark:text-[#FAFAFA]">
              {profile.name ?? 'Waiting for lookup'}
            </div>
            <a
              href={profile.linkedInUrl}
              target="_blank"
              rel="noreferrer"
              onClick={(e) => e.stopPropagation()}
              className="inline-flex items-center gap-1 font-mono text-[11px] text-lime-700 hover:underline dark:text-lime-300"
            >
              @{profile.slug}
              <ExternalLink className="h-2.5 w-2.5" />
            </a>
          </div>
        </div>
      </td>

      <td className="max-w-[220px] px-4 py-3">
        {latest ? (
          <div className="min-w-0">
            <div className="truncate text-xs text-zinc-900 dark:text-[#FAFAFA]">{latest.position}</div>
            <div className="truncate text-[11px] text-zinc-500 dark:text-[#A1A1AA]">{latest.companyName}</div>
          </div>
        ) : (
          <span className="text-xs text-zinc-400 dark:text-[#71717A]">—</span>
        )}
      </td>

      <td className="min-w-[160px] whitespace-nowrap px-4 py-3">
        {profile.filterMatched === true ? (
          <Pill variant="lime" className="gap-1 whitespace-nowrap tabular-nums">
            {profile.filterManualOverride && <UserCheck className="h-3 w-3" />}
            {profile.filterManualOverride ? 'Match · Manual' : 'Match'}
            {profile.year ? ` · '${String(profile.year).slice(-2)}` : ''}
          </Pill>
        ) : isNotMatched ? (
          <Pill variant="amber" className="whitespace-nowrap tabular-nums">
            Not Matched{profile.year ? ` · '${String(profile.year).slice(-2)}` : ''}
          </Pill>
        ) : (
          <span className="text-xs text-zinc-400 dark:text-[#71717A]">—</span>
        )}
      </td>

      <td className="whitespace-nowrap px-4 py-3">
        <StatusBadge status={profile.status} />
      </td>

      <td className="max-w-[180px] px-4 py-3">
        {profile.error ? (
          <span
            title={profile.error}
            className="inline-block max-w-full truncate rounded border border-red-200 bg-red-50 px-1.5 py-0.5 font-mono text-[11px] text-red-700 dark:border-red-500/25 dark:bg-red-500/10 dark:text-red-400"
          >
            {profile.error}
          </span>
        ) : (
          <span className="text-xs text-zinc-400 dark:text-[#71717A]">—</span>
        )}
      </td>

      <td
        className="whitespace-nowrap px-4 py-3 text-xs text-zinc-500 tabular-nums dark:text-[#A1A1AA]"
        title={timeIso}
      >
        {formatIst(timeIso)}
      </td>

      <td
        className="sticky right-0 z-10 border-l border-zinc-200 bg-white px-4 py-3 text-right group-hover:bg-zinc-50 dark:border-[#27272A] dark:bg-[#111113] dark:group-hover:bg-[#18181B]"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="inline-flex items-center justify-end gap-1.5">
          {!isFailed && isNotMatched ? (
            <Button
              variant="outline"
              size="sm"
              onClick={() => onApprove(profile)}
              disabled={approving}
            >
              <Check className="h-3.5 w-3.5" />
              {approving ? 'Saving...' : 'Approve'}
            </Button>
          ) : null}
          {canRetry && (
            <Button
              variant="outline"
              size="icon"
              className="h-7 w-7"
              onClick={() => onRetry(profile.slug)}
              disabled={retrying}
              aria-label={
                isFinished
                  ? `Retry ${profile.name ?? profile.slug}`
                  : `Retry ${profile.name ?? profile.slug}`
              }
              title={isFinished ? 'Re-fetch and update profile' : 'Retry failed lookup'}
            >
              <RotateCcw className={retrying ? 'h-3.5 w-3.5 animate-spin' : 'h-3.5 w-3.5'} />
            </Button>
          )}
          <Button
            variant="destructiveGhost"
            size="icon"
            className="h-7 w-7"
            onClick={() => onDelete(profile)}
            disabled={isProcessing}
            aria-label={`Delete ${profile.name ?? profile.slug}`}
            title={isProcessing ? 'Wait for lookup to finish before deleting' : 'Delete profile'}
          >
            <Trash2 className="h-3.5 w-3.5" />
          </Button>
        </div>
      </td>
    </tr>
  )
})

export function ProfilesPage() {
  const navigate = useNavigate()
  const [profiles, setProfiles] = useState<DetailedProfileResponse[]>([])
  const [serverCounts, setServerCounts] = useState<AdminProfileCounts>({
    all: 0,
    scheduled: 0,
    pending: 0,
    processing: 0,
    finished: 0,
    failed: 0,
    needsReview: 0,
  })
  const [totalItems, setTotalItems] = useState(0)
  const [hasAccount, setHasAccount] = useState<boolean | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [statusFilter, setStatusFilter] = useState<TabFilter>('ALL')
  const [search, setSearch] = useState('')
  const [debouncedSearch, setDebouncedSearch] = useState('')
  const [selectedSlugs, setSelectedSlugs] = useState<Set<string>>(new Set())
  const [retryingSlug, setRetryingSlug] = useState<string | null>(null)
  const [approvingSlug, setApprovingSlug] = useState<string | null>(null)
  const [bulkRetrying, setBulkRetrying] = useState(false)
  const [exporting, setExporting] = useState(false)
  const [activeProfile, setActiveProfile] = useState<DetailedProfileResponse | null>(null)
  const [deleteTarget, setDeleteTarget] = useState<DetailedProfileResponse | null>(null)
  const [deleting, setDeleting] = useState(false)
  const [drawerYear, setDrawerYear] = useState('')
  const [newNoteText, setNewNoteText] = useState('')
  const [savingNote, setSavingNote] = useState(false)
  const [editingNoteId, setEditingNoteId] = useState<string | null>(null)
  const [editingNoteText, setEditingNoteText] = useState('')
  const [undoToast, setUndoToast] = useState<{ slug: string; name: string; prevYear: number | null } | null>(null)
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState<number>(25)
  const reqIdRef = useRef(0)
  const didMountRef = useRef(false)

  useEffect(() => {
    const trimmed = search.trim()
    if (trimmed === debouncedSearch) return
    const timer = window.setTimeout(() => {
      setDebouncedSearch(trimmed)
      setPage(1)
    }, 300)
    return () => window.clearTimeout(timer)
  }, [search, debouncedSearch])

  const loadProfiles = useCallback(async ({ background = false } = {}) => {
    const reqId = ++reqIdRef.current
    if (!background) {
      setLoading(true)
      setError(null)
    }
    try {
      const apiPage = Math.max(0, page - 1)
      const status =
        statusFilter !== 'ALL' && statusFilter !== 'NEEDS_REVIEW'
          ? statusFilter
          : undefined
      const matched = statusFilter === 'NEEDS_REVIEW' ? false : undefined

      const profilesPromise = debouncedSearch
        ? profilesApi.searchAdmin({
            q: debouncedSearch,
            status,
            matched,
            limit: pageSize,
            page: apiPage,
          })
        : profilesApi.listAdmin({
            status,
            matched,
            limit: pageSize,
            page: apiPage,
          })

      const [res, overview] = await Promise.all([
        profilesPromise,
        workersApi.overview().catch(() => null),
      ])
      if (reqId !== reqIdRef.current) return

      setProfiles(res.items)
      setServerCounts(res.counts)
      setTotalItems(res.total)
      if (overview !== null) {
        setHasAccount(
          overview.workers.some((w) => w.status !== 'REVOKED' && w.status !== 'DISCONNECTED'),
        )
      }
      if (!background) {
        setSelectedSlugs(new Set())
      }
      setError(null)
    } catch (err) {
      if (reqId !== reqIdRef.current) return
      if (!background) {
        setError(err instanceof ApiError ? err.message : 'Failed to load profiles.')
      }
    } finally {
      if (reqId === reqIdRef.current && !background) {
        setLoading(false)
      }
    }
  }, [page, pageSize, statusFilter, debouncedSearch])

  usePolling(loadProfiles, 10_000)

  useEffect(() => {
    if (!didMountRef.current) {
      didMountRef.current = true
      return
    }
    void loadProfiles({ background: false })
  }, [loadProfiles])

  const handleOpenProfile = useCallback((profile: DetailedProfileResponse) => {
    setActiveProfile(profile)
    setDrawerYear(profile.year ? String(profile.year) : '')
    setNewNoteText('')
    setEditingNoteId(null)
    setEditingNoteText('')
  }, [])

  useEffect(() => {
    if (!undoToast) return
    const timer = window.setTimeout(() => setUndoToast(null), 6000)
    return () => window.clearTimeout(timer)
  }, [undoToast])

  const counts: Record<TabFilter, number> = useMemo(
    () => ({
      ALL: serverCounts.all,
      SCHEDULED: serverCounts.scheduled,
      PENDING: serverCounts.pending,
      PROCESSING: serverCounts.processing,
      FINISHED: serverCounts.finished,
      FAILED: serverCounts.failed,
      NEEDS_REVIEW: serverCounts.needsReview,
    }),
    [serverCounts],
  )

  const failedFiltered = useMemo(
    () => profiles.filter((p) => p.status === 'FAILED'),
    [profiles],
  )

  const totalPages = Math.max(1, Math.ceil(totalItems / pageSize))
  const safePage = Math.min(page, totalPages)
  const paginatedProfiles = profiles

  const startItem = totalItems === 0 ? 0 : (safePage - 1) * pageSize + 1
  const endItem = Math.min(safePage * pageSize, totalItems)
  const pageNumbers = useMemo(() => getPageNumbers(safePage, totalPages), [safePage, totalPages])

  const toggleSelect = useCallback((slug: string, checked: boolean) => {
    setSelectedSlugs((prev) => {
      const next = new Set(prev)
      if (checked) next.add(slug)
      else next.delete(slug)
      return next
    })
  }, [])

  const selectAllFailed = () => {
    setSelectedSlugs(new Set(failedFiltered.map((p) => p.slug)))
  }

  const handleRetrySingle = useCallback(
    async (slug: string) => {
      setRetryingSlug(slug)
      try {
        await profilesApi.retrySingle(slug)
        await loadProfiles()
        if (activeProfile?.slug === slug) {
          const refreshed = await profilesApi.getDetailed(slug)
          setActiveProfile(refreshed)
        }
      } catch (err) {
        setError(err instanceof ApiError ? err.message : 'Retry failed.')
      } finally {
        setRetryingSlug(null)
      }
    },
    [activeProfile, loadProfiles],
  )

  const applyFilterUpdate = useCallback(
    async (
      profile: DetailedProfileResponse,
      filterMatched: boolean,
      year: number | null,
      manualOverride: boolean,
      showUndo: boolean,
    ) => {
      setApprovingSlug(profile.slug)
      setError(null)
      const prevProfiles = profiles
      const prevActive = activeProfile
      const prevYear = profile.year

      setProfiles((curr) =>
        curr.map((p) =>
          p.slug === profile.slug
            ? { ...p, filterMatched, year: year ?? p.year, filterManualOverride: manualOverride }
            : p,
        ),
      )
      if (activeProfile?.slug === profile.slug) {
        setActiveProfile({
          ...activeProfile,
          filterMatched,
          year: year ?? activeProfile.year,
          filterManualOverride: manualOverride,
        })
      }

      try {
        const updated = await profilesApi.updateFilter(profile.slug, {
          filterMatched,
          year: year ?? undefined,
          manualOverride,
        })
        setProfiles((curr) => curr.map((p) => (p.slug === profile.slug ? updated : p)))
        if (activeProfile?.slug === profile.slug) {
          setActiveProfile(updated)
        }
        if (showUndo) {
          setUndoToast({ slug: profile.slug, name: profile.name ?? profile.slug, prevYear })
        }
        void loadProfiles({ background: true })
      } catch (err) {
        setProfiles(prevProfiles)
        setActiveProfile(prevActive)
        setError(err instanceof ApiError ? err.message : 'Could not update match status.')
      } finally {
        setApprovingSlug(null)
      }
    },
    [activeProfile, profiles, loadProfiles],
  )

  const handleApproveFromRow = useCallback(
    (profile: DetailedProfileResponse) => {
      void applyFilterUpdate(profile, true, profile.year, true, true)
    },
    [applyFilterUpdate],
  )

  const handleUndoApprove = () => {
    if (!undoToast) return
    const target = profiles.find((p) => p.slug === undoToast.slug)
    const { prevYear } = undoToast
    setUndoToast(null)
    if (target) {
      void applyFilterUpdate(target, false, prevYear, false, false)
    }
  }

  const handleApproveFromDrawer = () => {
    if (!activeProfile) return
    const trimmed = drawerYear.trim()
    let parsedYear: number | null = activeProfile.year
    if (trimmed) {
      const n = Number(trimmed)
      if (!Number.isInteger(n) || n < 1900 || n > 2100) {
        setError('Graduation year must be between 1900 and 2100.')
        return
      }
      parsedYear = n
    }
    void applyFilterUpdate(activeProfile, true, parsedYear, true, true)
  }

  const handleRevertFromDrawer = () => {
    if (!activeProfile) return
    void applyFilterUpdate(activeProfile, false, activeProfile.year, false, false)
  }

  const syncProfileNotes = useCallback((slug: string, items: NoteItem[]) => {
    const strings = items.map((item) => item.note)
    setProfiles((curr) =>
      curr.map((p) => (p.slug === slug ? { ...p, notes: strings, noteItems: items } : p)),
    )
    setActiveProfile((curr) =>
      curr && curr.slug === slug ? { ...curr, notes: strings, noteItems: items } : curr,
    )
  }, [])

  const handleAddNote = async () => {
    if (!activeProfile) return
    const trimmed = newNoteText.trim()
    if (!trimmed) return
    setSavingNote(true)
    setError(null)
    try {
      const created = await profilesApi.addNote(activeProfile.slug, { note: trimmed })
      const next = [...(activeProfile.noteItems ?? []), created]
      syncProfileNotes(activeProfile.slug, next)
      setNewNoteText('')
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to add note.')
    } finally {
      setSavingNote(false)
    }
  }

  const handleSaveNoteEdit = async (noteId: string) => {
    if (!activeProfile) return
    const trimmed = editingNoteText.trim()
    if (!trimmed) return
    setSavingNote(true)
    setError(null)
    try {
      const updated = await profilesApi.updateNote(activeProfile.slug, noteId, { note: trimmed })
      const next = (activeProfile.noteItems ?? []).map((item) =>
        item.id === noteId ? updated : item,
      )
      syncProfileNotes(activeProfile.slug, next)
      setEditingNoteId(null)
      setEditingNoteText('')
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to update note.')
    } finally {
      setSavingNote(false)
    }
  }

  const handleDeleteNote = async (noteId: string) => {
    if (!activeProfile) return
    setSavingNote(true)
    setError(null)
    try {
      await profilesApi.deleteNote(activeProfile.slug, noteId)
      const next = (activeProfile.noteItems ?? []).filter((item) => item.id !== noteId)
      syncProfileNotes(activeProfile.slug, next)
      if (editingNoteId === noteId) {
        setEditingNoteId(null)
        setEditingNoteText('')
      }
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to delete note.')
    } finally {
      setSavingNote(false)
    }
  }

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return
    setDeleting(true)
    setError(null)
    try {
      await profilesApi.delete(deleteTarget.slug)
      setProfiles((curr) => curr.filter((p) => p.slug !== deleteTarget.slug))
      setTotalItems((prev) => Math.max(0, prev - 1))
      setSelectedSlugs((prev) => {
        if (!prev.has(deleteTarget.slug)) return prev
        const next = new Set(prev)
        next.delete(deleteTarget.slug)
        return next
      })
      if (activeProfile?.slug === deleteTarget.slug) {
        setActiveProfile(null)
      }
      setDeleteTarget(null)
      void loadProfiles({ background: true })
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to delete profile.')
      setDeleteTarget(null)
    } finally {
      setDeleting(false)
    }
  }

  const handleBulkRetry = async () => {
    if (selectedSlugs.size === 0) return
    setBulkRetrying(true)
    try {
      await profilesApi.retryBulk({
        urls: Array.from(selectedSlugs),
        retryAllFailed: false,
      })
      await loadProfiles()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Bulk retry failed.')
    } finally {
      setBulkRetrying(false)
    }
  }

  const handleExport = async () => {
    setExporting(true)
    try {
      await profilesApi.exportCsv()
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'CSV export failed.')
    } finally {
      setExporting(false)
    }
  }

  const hasSearch = debouncedSearch.length > 0

  return (
    <div className={selectedSlugs.size > 0 || undoToast ? 'mx-auto max-w-6xl pb-20' : 'mx-auto max-w-6xl'}>
      {hasAccount === false && (
        <div className="mb-5 rounded-lg border border-lime-500/30 bg-lime-400/10 p-4 dark:border-lime-400/25 dark:bg-lime-400/5">
          <div className="flex flex-wrap items-center justify-between gap-4">
            <div>
              <h2 className="text-sm font-semibold text-zinc-950 dark:text-[#FAFAFA]">
                Get started in 2 quick steps
              </h2>
              <p className="mt-1 text-xs text-zinc-600 dark:text-[#A1A1AA]">
                1. Pair a student browser extension worker · 2. Add alumni profile links.
              </p>
            </div>
            <div className="flex items-center gap-2">
              <Button size="sm" onClick={() => navigate('/workers')}>
                Pair Worker
              </Button>
              <Button size="sm" variant="outline" onClick={() => navigate('/ingest')}>
                Add Profiles
              </Button>
            </div>
          </div>
        </div>
      )}

      <div className="mb-4 flex flex-wrap items-start justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold tracking-tight text-zinc-950 dark:text-[#FAFAFA]">
            Alumni Profiles
          </h1>
          <p className="mt-1 text-xs text-zinc-500 dark:text-[#A1A1AA]">
            Track lookup progress, review unmatched profiles, and retry failed ones.
          </p>
        </div>

        <div className="flex items-center gap-2">
          <Button variant="outline" onClick={handleExport} disabled={exporting}>
            <Download className="h-3.5 w-3.5" />
            {exporting ? 'Exporting...' : 'Export CSV'}
          </Button>
          <Button onClick={() => navigate('/ingest')}>
            <Plus className="h-3.5 w-3.5" />
            Add Profiles
          </Button>
        </div>
      </div>

      <Tabs
        value={statusFilter}
        onValueChange={(v) => {
          setStatusFilter(v as TabFilter)
          setPage(1)
        }}
      >
        <TabsList className="mb-4">
          {STATUS_TABS.map((tab) => (
            <TabsTrigger key={tab.value} value={tab.value}>
              <span>{tab.label}</span>
              {tab.tip && <InfoTip text={tab.tip} label={`About ${tab.label}`} />}
              <span
                className={
                  tab.value === 'FAILED' && counts.FAILED > 0
                    ? 'rounded-full bg-red-500/15 px-1.5 py-0.5 text-[10px] font-semibold text-red-600 tabular-nums dark:text-red-400'
                    : 'text-[11px] text-zinc-400 tabular-nums dark:text-[#71717A]'
                }
              >
                {counts[tab.value]}
              </span>
            </TabsTrigger>
          ))}

          <span className="h-4 w-px shrink-0 bg-zinc-200 dark:bg-[#27272A]" aria-hidden="true" />

          <TabsTrigger value="NEEDS_REVIEW">
            {counts.NEEDS_REVIEW > 0 && (
              <span className="h-1.5 w-1.5 rounded-full bg-amber-500" aria-hidden="true" />
            )}
            <span>Needs Review</span>
            <InfoTip
              text="Profiles marked Not Matched by your filter rule. Review them and click Approve if they belong in your list."
              label="About Needs Review"
            />
            <span
              className={
                counts.NEEDS_REVIEW > 0
                  ? 'rounded-full bg-amber-500/15 px-1.5 py-0.5 text-[10px] font-semibold text-amber-700 tabular-nums dark:text-amber-400'
                  : 'text-[11px] text-zinc-400 tabular-nums dark:text-[#71717A]'
              }
            >
              {counts.NEEDS_REVIEW}
            </span>
          </TabsTrigger>
        </TabsList>
      </Tabs>

      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <div className="relative w-full max-w-sm">
          <Search className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-zinc-400" />
          <Input
            value={search}
            onChange={(e) => {
              const next = e.target.value
              setSearch(next)
              if (next.trim() === '') {
                setDebouncedSearch('')
                setPage(1)
              }
            }}
            placeholder="Search name, company, position, education, year, or ID..."
            className="h-8 pl-8 text-xs"
          />
        </div>
        {failedFiltered.length > 0 && (
          <Button type="button" variant="outline" size="sm" onClick={selectAllFailed}>
            Select all Failed ({failedFiltered.length})
          </Button>
        )}
      </div>

      {error && (
        <div
          role="alert"
          className="mb-4 rounded-md border border-red-200 bg-red-50 px-3 py-2 text-xs text-red-700 dark:border-red-500/25 dark:bg-red-500/10 dark:text-red-400"
        >
          {error}
        </div>
      )}

      <ScrollArea
        orientation="horizontal"
        className="rounded-lg border border-zinc-200 bg-white dark:border-[#27272A] dark:bg-[#111113]"
      >
        <table className="w-full min-w-[1040px] border-collapse text-left">
          <thead>
            <tr className="border-b border-zinc-200 dark:border-[#27272A]">
              <th className="w-10 px-4 py-2.5" />
              <th className="min-w-[230px] px-4 py-2.5 text-[11px] font-medium text-zinc-500 dark:text-[#71717A]">
                Alumni
              </th>
              <th className="min-w-[200px] px-4 py-2.5 text-[11px] font-medium text-zinc-500 dark:text-[#71717A]">
                Latest Role
              </th>
              <th className="min-w-[160px] whitespace-nowrap px-4 py-2.5 text-[11px] font-medium text-zinc-500 dark:text-[#71717A]">
                <span className="inline-flex items-center gap-1">
                  Match
                  <InfoTip
                    text="Checks whether this profile matches your rule in Settings. You can manually approve unmatched profiles."
                    label="About Match column"
                  />
                </span>
              </th>
              <th className="whitespace-nowrap px-4 py-2.5 text-[11px] font-medium text-zinc-500 dark:text-[#71717A]">
                Status
              </th>
              <th className="min-w-[140px] px-4 py-2.5 text-[11px] font-medium text-zinc-500 dark:text-[#71717A]">
                Error
              </th>
              <th className="whitespace-nowrap px-4 py-2.5 text-[11px] font-medium text-zinc-500 dark:text-[#71717A]">
                Scheduled / Updated (IST)
              </th>
              <th className="sticky right-0 z-10 w-28 border-l border-zinc-200 bg-white px-4 py-2.5 text-right text-[11px] font-medium text-zinc-500 dark:border-[#27272A] dark:bg-[#111113] dark:text-[#71717A]">
                Actions
              </th>
            </tr>
          </thead>
          <tbody>
            {loading ? (
              <TableSkeleton rows={6} cols={8} />
            ) : profiles.length === 0 ? (
              <tr>
                <td colSpan={8} className="p-0">
                  {hasSearch ? (
                    <EmptyState
                      illustration="search"
                      title="No profiles match your search"
                      description="Try a different name, company, position, education, year, or ID."
                      action={
                        <Button
                          variant="outline"
                          size="sm"
                          onClick={() => {
                            setSearch('')
                            setDebouncedSearch('')
                            setPage(1)
                          }}
                        >
                          Clear search
                        </Button>
                      }
                    />
                  ) : statusFilter === 'NEEDS_REVIEW' ? (
                    <EmptyState
                      illustration="needs-review"
                      title="All caught up"
                      description="No profiles are waiting for manual review."
                    />
                  ) : statusFilter === 'FAILED' ? (
                    <EmptyState
                      illustration="failed"
                      title="No failed lookups"
                      description="Everything completed or is still in the queue."
                    />
                  ) : statusFilter !== 'ALL' ? (
                    <EmptyState
                      illustration="search"
                      title="Nothing in this tab yet"
                      description="Try switching back to All to view your other profiles."
                      action={
                        <Button variant="outline" size="sm" onClick={() => setStatusFilter('ALL')}>
                          View All
                        </Button>
                      }
                    />
                  ) : (
                    <EmptyState
                      illustration="profiles"
                      title="No alumni profiles yet"
                      description="Add LinkedIn links or upload a CSV to start collecting profiles."
                      action={
                        <Button size="sm" onClick={() => navigate('/ingest')}>
                          <Plus className="h-3.5 w-3.5" />
                          Add Profiles
                        </Button>
                      }
                    />
                  )}
                </td>
              </tr>
            ) : (
              paginatedProfiles.map((profile) => (
                <ProfileRow
                  key={profile.slug}
                  profile={profile}
                  selected={selectedSlugs.has(profile.slug)}
                  retrying={retryingSlug === profile.slug}
                  approving={approvingSlug === profile.slug}
                  onSelect={toggleSelect}
                  onOpen={handleOpenProfile}
                  onRetry={handleRetrySingle}
                  onApprove={handleApproveFromRow}
                  onDelete={setDeleteTarget}
                />
              ))
            )}
          </tbody>
        </table>
      </ScrollArea>

      {!loading && totalItems > 0 && (
        <div className="mt-3 flex flex-wrap items-center justify-between gap-3 text-xs text-zinc-500 dark:text-[#A1A1AA]">
          <div className="flex items-center gap-3">
            <span className="tabular-nums">
              Showing <span className="font-medium text-zinc-900 dark:text-[#FAFAFA]">{startItem}</span>–
              <span className="font-medium text-zinc-900 dark:text-[#FAFAFA]">{endItem}</span> of{' '}
              <span className="font-medium text-zinc-900 dark:text-[#FAFAFA]">{totalItems}</span>
            </span>
            <label className="flex items-center gap-1.5">
              <span>Rows</span>
              <select
                aria-label="Rows per page"
                value={pageSize}
                onChange={(e) => {
                  setPageSize(Number(e.target.value))
                  setPage(1)
                }}
                className="h-7 rounded-md border border-zinc-200 bg-white px-2 text-xs text-zinc-900 outline-none focus:border-lime-600 dark:border-[#27272A] dark:bg-[#111113] dark:text-[#FAFAFA] dark:focus:border-lime-400"
              >
                {PAGE_SIZE_OPTIONS.map((opt) => (
                  <option key={opt} value={opt}>
                    {opt}
                  </option>
                ))}
              </select>
            </label>
          </div>

          <div className="flex items-center gap-1">
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => setPage((p) => Math.max(1, p - 1))}
              disabled={safePage <= 1}
              aria-label="Previous page"
              className="h-7 px-2"
            >
              <ChevronLeft className="h-3.5 w-3.5" />
              Prev
            </Button>

            {pageNumbers.map((item, idx) =>
              item === 'ellipsis' ? (
                <span key={`ellipsis-${idx}`} className="px-1.5 text-zinc-400 dark:text-[#71717A]">
                  …
                </span>
              ) : (
                <Button
                  key={item}
                  type="button"
                  variant={item === safePage ? 'primary' : 'outline'}
                  size="sm"
                  onClick={() => setPage(item)}
                  aria-label={`Page ${item}`}
                  aria-current={item === safePage ? 'page' : undefined}
                  className="h-7 min-w-7 px-2 tabular-nums"
                >
                  {item}
                </Button>
              ),
            )}

            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => setPage((p) => Math.min(totalPages, p + 1))}
              disabled={safePage >= totalPages}
              aria-label="Next page"
              className="h-7 px-2"
            >
              Next
              <ChevronRight className="h-3.5 w-3.5" />
            </Button>
          </div>
        </div>
      )}

      {selectedSlugs.size > 0 && (
        <div className="fixed bottom-5 left-1/2 z-30 flex -translate-x-1/2 items-center gap-4 rounded-lg border border-zinc-300 bg-white px-4 py-2.5 shadow-lg dark:border-[#3F3F46] dark:bg-[#1F1F23]">
          <span className="text-xs font-medium text-zinc-800 tabular-nums dark:text-[#FAFAFA]">
            {selectedSlugs.size} failed {selectedSlugs.size === 1 ? 'profile' : 'profiles'} selected
          </span>
          <div className="flex items-center gap-2">
            <Button
              variant="outline"
              size="sm"
              onClick={() => setSelectedSlugs(new Set())}
              disabled={bulkRetrying}
            >
              Clear
            </Button>
            <Button size="sm" onClick={handleBulkRetry} disabled={bulkRetrying}>
              {bulkRetrying ? 'Retrying...' : `Retry Selected (${selectedSlugs.size})`}
            </Button>
          </div>
        </div>
      )}

      {undoToast && selectedSlugs.size === 0 && (
        <div
          role="status"
          className="fixed bottom-5 left-1/2 z-30 flex -translate-x-1/2 items-center gap-3 rounded-lg border border-zinc-300 bg-white px-4 py-2.5 text-xs text-zinc-800 shadow-lg dark:border-[#3F3F46] dark:bg-[#1F1F23] dark:text-[#FAFAFA]"
        >
          <span>Approved <strong>{undoToast.name}</strong> as a match.</span>
          <Button variant="outline" size="sm" onClick={handleUndoApprove}>
            <RotateCcw className="h-3 w-3" />
            Undo
          </Button>
        </div>
      )}

      <Sheet open={activeProfile !== null} onOpenChange={(open) => !open && setActiveProfile(null)}>
        {activeProfile && (
          <SheetContent
            title={activeProfile.name ?? activeProfile.slug}
            subtitle={activeProfile.linkedInUrl}
          >
            <div className="space-y-5">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex items-center gap-2">
                  <StatusBadge status={activeProfile.status} />
                  {activeProfile.filterMatched === true && (
                    <Pill variant="lime" className="gap-1">
                      {activeProfile.filterManualOverride && <UserCheck className="h-3 w-3" />}
                      {activeProfile.filterManualOverride ? 'Match · Manual' : 'Match'}
                      {activeProfile.year ? ` · ${activeProfile.year}` : ''}
                    </Pill>
                  )}
                  {activeProfile.filterMatched === false && (
                    <Pill variant="amber">
                      Not Matched{activeProfile.year ? ` · ${activeProfile.year}` : ''}
                    </Pill>
                  )}
                </div>
                {(activeProfile.status === 'FAILED' || activeProfile.status === 'FINISHED') && (
                  <Button
                    size="sm"
                    variant="outline"
                    onClick={() => void handleRetrySingle(activeProfile.slug)}
                    disabled={retryingSlug === activeProfile.slug}
                  >
                    <RotateCcw
                      className={
                        retryingSlug === activeProfile.slug
                          ? 'h-3.5 w-3.5 animate-spin'
                          : 'h-3.5 w-3.5'
                      }
                    />
                    {retryingSlug === activeProfile.slug
                      ? 'Scheduling...'
                      : activeProfile.status === 'FINISHED'
                        ? 'Re-fetch Profile'
                        : 'Retry Profile'}
                  </Button>
                )}
              </div>

              {activeProfile.filterMatched === false && (
                <div className="rounded-md border border-amber-200 bg-amber-50 p-3 dark:border-amber-500/25 dark:bg-amber-500/10">
                  <div className="text-xs font-semibold text-amber-800 dark:text-amber-300">
                    Needs review
                  </div>
                  <p className="mt-1 text-[11px] text-amber-700 dark:text-amber-400">
                    This profile did not match your automatic filter rule. Review the education details below and approve it if it belongs in your list.
                  </p>
                  <div className="mt-3 flex flex-wrap items-end gap-2">
                    <div className="w-28">
                      <label
                        htmlFor="drawer-year"
                        className="mb-1 block text-[10px] font-medium text-amber-800 dark:text-amber-300"
                      >
                        Year (optional)
                      </label>
                      <Input
                        id="drawer-year"
                        type="number"
                        min={1900}
                        max={2100}
                        value={drawerYear}
                        onChange={(e) => setDrawerYear(e.target.value)}
                        placeholder="e.g. 2024"
                        className="h-8 bg-white text-xs dark:bg-[#111113]"
                      />
                    </div>
                    <Button
                      size="sm"
                      onClick={handleApproveFromDrawer}
                      disabled={approvingSlug === activeProfile.slug}
                    >
                      <Check className="h-3.5 w-3.5" />
                      {approvingSlug === activeProfile.slug ? 'Approving...' : 'Approve as Match'}
                    </Button>
                  </div>
                </div>
              )}

              {activeProfile.filterMatched === true && activeProfile.filterManualOverride && (
                <div className="flex items-center justify-between gap-2 rounded-md border border-lime-500/30 bg-lime-400/10 px-3 py-2 text-xs text-lime-800 dark:border-lime-400/25 dark:bg-lime-400/5 dark:text-lime-300">
                  <span className="inline-flex items-center gap-1.5">
                    <UserCheck className="h-3.5 w-3.5" />
                    Manually approved as match
                  </span>
                  <button
                    type="button"
                    onClick={handleRevertFromDrawer}
                    disabled={approvingSlug === activeProfile.slug}
                    className="font-medium underline underline-offset-2 hover:opacity-80 cursor-pointer"
                  >
                    Revert
                  </button>
                </div>
              )}

              {activeProfile.error && (
                <div className="rounded-md border border-red-200 bg-red-50 p-3 text-xs text-red-700 dark:border-red-500/25 dark:bg-red-500/10 dark:text-red-400">
                  <div className="font-semibold">Error</div>
                  <div className="mt-1 font-mono text-[11px]">{activeProfile.error}</div>
                </div>
              )}

              <div>
                <div className="mb-1.5 text-[11px] font-semibold uppercase tracking-wider text-zinc-500 dark:text-[#71717A]">
                  Education
                </div>
                <div className="text-xs text-zinc-800 dark:text-zinc-200">
                  {activeProfile.education ?? '—'}
                </div>
              </div>

              <div>
                <div className="mb-2 text-[11px] font-semibold uppercase tracking-wider text-zinc-500 dark:text-[#71717A]">
                  Experience ({activeProfile.positions.length})
                </div>
                {activeProfile.positions.length === 0 ? (
                  <div className="text-xs text-zinc-500 dark:text-[#71717A]">No positions recorded.</div>
                ) : (
                  <div className="space-y-2.5">
                    {activeProfile.positions.map((pos, idx) => (
                      <div
                        key={`${pos.companyName}-${pos.position}-${idx}`}
                        className="rounded-md border border-zinc-200 bg-zinc-50 p-3 dark:border-[#27272A] dark:bg-[#18181B]"
                      >
                        <div className="flex items-center justify-between gap-2">
                          <span className="text-xs font-medium text-zinc-950 dark:text-[#FAFAFA]">
                            {pos.position}
                          </span>
                          {pos.latest && <Pill>Latest</Pill>}
                        </div>
                        <div className="mt-0.5 text-xs text-zinc-500 dark:text-[#A1A1AA]">
                          {pos.companyName}
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </div>

              <div>
                <div className="mb-2 text-[11px] font-semibold uppercase tracking-wider text-zinc-500 dark:text-[#71717A]">
                  Notes ({(activeProfile.noteItems ?? activeProfile.notes).length})
                </div>

                {(activeProfile.noteItems?.length ?? 0) > 0 ? (
                  <ul className="mb-2.5 space-y-2 text-xs text-zinc-700 dark:text-zinc-300">
                    {activeProfile.noteItems!.map((item) => (
                      <li
                        key={item.id}
                        className="rounded-md border border-zinc-200 bg-zinc-50 px-2.5 py-2 dark:border-[#27272A] dark:bg-[#18181B]"
                      >
                        {editingNoteId === item.id ? (
                          <div className="space-y-2">
                            <Input
                              value={editingNoteText}
                              onChange={(e) => setEditingNoteText(e.target.value)}
                              maxLength={2000}
                              disabled={savingNote}
                              className="h-8 bg-white text-xs dark:bg-[#111113]"
                              aria-label="Edit note"
                            />
                            <div className="flex justify-end gap-1.5">
                              <Button
                                type="button"
                                variant="outline"
                                size="sm"
                                className="h-7 px-2 text-[11px]"
                                disabled={savingNote}
                                onClick={() => {
                                  setEditingNoteId(null)
                                  setEditingNoteText('')
                                }}
                              >
                                <X className="h-3 w-3" />
                                Cancel
                              </Button>
                              <Button
                                type="button"
                                size="sm"
                                className="h-7 px-2 text-[11px]"
                                disabled={savingNote || !editingNoteText.trim()}
                                onClick={() => void handleSaveNoteEdit(item.id)}
                              >
                                <Check className="h-3 w-3" />
                                Save
                              </Button>
                            </div>
                          </div>
                        ) : (
                          <div className="flex items-start justify-between gap-2">
                            <span className="min-w-0 flex-1 whitespace-pre-wrap break-words">
                              {item.note}
                            </span>
                            <div className="flex shrink-0 items-center gap-0.5">
                              <Button
                                type="button"
                                variant="ghost"
                                size="icon"
                                className="h-6 w-6 text-zinc-500 hover:text-zinc-900 dark:text-[#A1A1AA] dark:hover:text-[#FAFAFA]"
                                aria-label="Edit note"
                                title="Edit note"
                                disabled={savingNote}
                                onClick={() => {
                                  setEditingNoteId(item.id)
                                  setEditingNoteText(item.note)
                                }}
                              >
                                <Pencil className="h-3 w-3" />
                              </Button>
                              <Button
                                type="button"
                                variant="destructiveGhost"
                                size="icon"
                                className="h-6 w-6"
                                aria-label="Delete note"
                                title="Delete note"
                                disabled={savingNote}
                                onClick={() => void handleDeleteNote(item.id)}
                              >
                                <Trash2 className="h-3 w-3" />
                              </Button>
                            </div>
                          </div>
                        )}
                      </li>
                    ))}
                  </ul>
                ) : activeProfile.notes.length > 0 ? (
                  <ul className="mb-2.5 space-y-1 text-xs text-zinc-700 dark:text-zinc-300">
                    {activeProfile.notes.map((n, i) => (
                      <li key={i} className="rounded bg-zinc-100 px-2.5 py-1.5 dark:bg-[#18181B]">
                        {n}
                      </li>
                    ))}
                  </ul>
                ) : (
                  <p className="mb-2.5 text-xs text-zinc-500 dark:text-[#71717A]">No notes yet.</p>
                )}

                <form
                  className="flex items-center gap-2"
                  onSubmit={(e) => {
                    e.preventDefault()
                    void handleAddNote()
                  }}
                >
                  <Input
                    value={newNoteText}
                    onChange={(e) => setNewNoteText(e.target.value)}
                    placeholder="Add a note..."
                    maxLength={2000}
                    disabled={savingNote}
                    className="h-8 text-xs"
                    aria-label="New note"
                  />
                  <Button
                    type="submit"
                    size="sm"
                    disabled={savingNote || !newNoteText.trim()}
                    className="h-8 shrink-0"
                  >
                    <Plus className="h-3.5 w-3.5" />
                    Add
                  </Button>
                </form>
              </div>

              <div className="flex flex-wrap items-center justify-between gap-2 border-t border-zinc-200 pt-3 dark:border-[#27272A]">
                <div className="text-[11px] text-zinc-500 tabular-nums dark:text-[#71717A]">
                  <div>Created: {formatIst(activeProfile.createdAt)}</div>
                  <div>Updated: {formatIst(activeProfile.updatedAt)}</div>
                  {activeProfile.scheduled && <div>Scheduled: {formatIst(activeProfile.scheduled)}</div>}
                </div>
                <Button
                  variant="destructiveGhost"
                  size="sm"
                  onClick={() => setDeleteTarget(activeProfile)}
                  disabled={activeProfile.status === 'PROCESSING'}
                >
                  <Trash2 className="h-3.5 w-3.5" />
                  Delete Profile
                </Button>
              </div>
            </div>
          </SheetContent>
        )}
      </Sheet>

      <Dialog open={deleteTarget !== null} onOpenChange={(open) => !open && setDeleteTarget(null)}>
        <DialogContent
          title="Delete Alumni Profile"
          description={`This permanently removes "${deleteTarget?.name ?? deleteTarget?.slug ?? ''}" along with its positions and notes from the database.`}
        >
          <div className="flex justify-end gap-2">
            <Button variant="outline" onClick={() => setDeleteTarget(null)} disabled={deleting}>
              Cancel
            </Button>
            <Button variant="destructive" onClick={() => void handleConfirmDelete()} disabled={deleting}>
              {deleting ? 'Deleting...' : 'Delete Profile'}
            </Button>
          </div>
        </DialogContent>
      </Dialog>
    </div>
  )
}
