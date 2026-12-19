import { ChevronLeft, ChevronRight, Download, ExternalLink, Plus, RefreshCw, Search } from 'lucide-react'
import { useCallback, useEffect, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { profilesApi } from '@/api/endpoints'
import { Pill, StatusBadge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Checkbox } from '@/components/ui/checkbox'
import { Input } from '@/components/ui/input'
import { Sheet, SheetContent } from '@/components/ui/sheet'
import { Tabs, TabsList, TabsTrigger } from '@/components/ui/tabs'
import { allowHttpsUrl, extractSlugFromProfileUrl } from '@/lib/linkedin'
import { formatIst } from '@/lib/time'
import type { AlumniStatus, DetailedProfileResponse } from '@/types/api'

type StatusFilter = 'ALL' | AlumniStatus

const STATUS_TABS: { value: StatusFilter; label: string }[] = [
  { value: 'ALL', label: 'All' },
  { value: 'SCHEDULED', label: 'Scheduled' },
  { value: 'PENDING', label: 'Pending' },
  { value: 'PROCESSING', label: 'Processing' },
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

export function ProfilesPage() {
  const navigate = useNavigate()
  const [profiles, setProfiles] = useState<DetailedProfileResponse[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [statusFilter, setStatusFilter] = useState<StatusFilter>('ALL')
  const [search, setSearch] = useState('')
  const [selectedSlugs, setSelectedSlugs] = useState<Set<string>>(new Set())
  const [retryingSlug, setRetryingSlug] = useState<string | null>(null)
  const [bulkRetrying, setBulkRetrying] = useState(false)
  const [exporting, setExporting] = useState(false)
  const [activeProfile, setActiveProfile] = useState<DetailedProfileResponse | null>(null)
  const [page, setPage] = useState(1)
  const [pageSize, setPageSize] = useState<number>(25)

  const loadProfiles = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const publicList = []
      let apiPage = 0
      while (true) {
        const pageItems = await profilesApi.listPublic(100, apiPage)
        publicList.push(...pageItems)
        if (pageItems.length < 100) break
        apiPage += 1
      }
      const slugs = publicList
        .map((p) => extractSlugFromProfileUrl(p['LinkedIn URL']))
        .filter((s): s is string => s !== null)

      const detailed: DetailedProfileResponse[] = []
      const batchSize = 6
      for (let i = 0; i < slugs.length; i += batchSize) {
        const chunk = slugs.slice(i, i + batchSize)
        const settled = await Promise.allSettled(
          chunk.map((slug) => profilesApi.getDetailed(slug)),
        )
        for (const res of settled) {
          if (res.status === 'fulfilled') {
            detailed.push(res.value)
          }
        }
      }
      setProfiles(detailed)
      setSelectedSlugs(new Set())
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load profiles.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    void loadProfiles()
  }, [loadProfiles])

  const counts = useMemo(() => {
    const map: Record<StatusFilter, number> = {
      ALL: profiles.length,
      SCHEDULED: 0,
      PENDING: 0,
      PROCESSING: 0,
      FINISHED: 0,
      FAILED: 0,
    }
    for (const p of profiles) {
      map[p.status] += 1
    }
    return map
  }, [profiles])

  const filteredProfiles = useMemo(() => {
    const q = search.trim().toLowerCase()
    return profiles
      .filter((p) => {
        if (statusFilter !== 'ALL' && p.status !== statusFilter) return false
        if (!q) return true
        const latest = p.positions.find((pos) => pos.latest) ?? p.positions[0]
        return (
          p.slug.toLowerCase().includes(q) ||
          (p.name?.toLowerCase().includes(q) ?? false) ||
          (latest?.companyName.toLowerCase().includes(q) ?? false) ||
          (latest?.position.toLowerCase().includes(q) ?? false)
        )
      })
      .sort((a, b) => {
        const timeA = Date.parse(getDisplayTimeIso(a))
        const timeB = Date.parse(getDisplayTimeIso(b))
        return (Number.isNaN(timeA) ? 0 : timeA) - (Number.isNaN(timeB) ? 0 : timeB)
      })
  }, [profiles, statusFilter, search])

  const failedFiltered = useMemo(
    () => filteredProfiles.filter((p) => p.status === 'FAILED'),
    [filteredProfiles],
  )

  const totalItems = filteredProfiles.length
  const totalPages = Math.max(1, Math.ceil(totalItems / pageSize))
  const safePage = Math.min(page, totalPages)

  const paginatedProfiles = useMemo(() => {
    const start = (safePage - 1) * pageSize
    return filteredProfiles.slice(start, start + pageSize)
  }, [filteredProfiles, safePage, pageSize])

  const startItem = totalItems === 0 ? 0 : (safePage - 1) * pageSize + 1
  const endItem = Math.min(safePage * pageSize, totalItems)
  const pageNumbers = useMemo(() => getPageNumbers(safePage, totalPages), [safePage, totalPages])

  const toggleSelect = (slug: string, checked: boolean) => {
    setSelectedSlugs((prev) => {
      const next = new Set(prev)
      if (checked) next.add(slug)
      else next.delete(slug)
      return next
    })
  }

  const selectAllFailed = () => {
    setSelectedSlugs(new Set(failedFiltered.map((p) => p.slug)))
  }

  const handleRetrySingle = async (slug: string) => {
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

  const hasActiveFilter = statusFilter !== 'ALL' || search.trim().length > 0

  return (
    <div className={selectedSlugs.size > 0 ? 'mx-auto max-w-6xl pb-20' : 'mx-auto max-w-6xl'}>
      <div className="mb-4 flex flex-wrap items-start justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold tracking-tight text-zinc-950 dark:text-[#FAFAFA]">
            Alumni Profiles
          </h1>
          <p className="mt-1 text-xs text-zinc-500 dark:text-[#A1A1AA]">
            Monitor scrape status, inspect extracted experience, and retry failed profiles.
          </p>
        </div>

        <div className="flex items-center gap-2">
          <Button variant="outline" onClick={() => void loadProfiles()} disabled={loading}>
            <RefreshCw className={loading ? 'h-3.5 w-3.5 animate-spin' : 'h-3.5 w-3.5'} />
            Refresh
          </Button>
          <Button variant="outline" onClick={handleExport} disabled={exporting}>
            <Download className="h-3.5 w-3.5" />
            {exporting ? 'Exporting...' : 'Export CSV'}
          </Button>
          <Button onClick={() => navigate('/ingest')}>
            <Plus className="h-3.5 w-3.5" />
            Ingest
          </Button>
        </div>
      </div>

      <Tabs
        value={statusFilter}
        onValueChange={(v) => {
          setStatusFilter(v as StatusFilter)
          setPage(1)
        }}
      >
        <TabsList className="mb-4">
          {STATUS_TABS.map((tab) => (
            <TabsTrigger key={tab.value} value={tab.value}>
              <span>{tab.label}</span>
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
        </TabsList>
      </Tabs>

      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <div className="relative w-full max-w-sm">
          <Search className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-zinc-400" />
          <Input
            value={search}
            onChange={(e) => {
              setSearch(e.target.value)
              setPage(1)
            }}
            placeholder="Search name, slug, or company..."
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

      <div className="overflow-x-auto rounded-lg border border-zinc-200 bg-white dark:border-[#27272A] dark:bg-[#111113]">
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
              <th className="min-w-[140px] whitespace-nowrap px-4 py-2.5 text-[11px] font-medium text-zinc-500 dark:text-[#71717A]">
                Filter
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
              <th className="sticky right-0 z-10 w-24 border-l border-zinc-200 bg-white px-4 py-2.5 text-right text-[11px] font-medium text-zinc-500 dark:border-[#27272A] dark:bg-[#111113] dark:text-[#71717A]">
                Actions
              </th>
            </tr>
          </thead>
          <tbody>
            {loading ? (
              <tr>
                <td colSpan={8} className="px-4 py-10 text-center text-xs text-zinc-500 dark:text-[#71717A]">
                  Loading profiles...
                </td>
              </tr>
            ) : filteredProfiles.length === 0 ? (
              <tr>
                <td colSpan={8} className="px-4 py-12 text-center">
                  <div className="text-xs text-zinc-500 dark:text-[#71717A]">
                    {hasActiveFilter ? 'No profiles match your current filter.' : 'No profiles ingested yet.'}
                  </div>
                  <div className="mt-3">
                    {hasActiveFilter ? (
                      <Button
                        variant="outline"
                        size="sm"
                        onClick={() => {
                          setStatusFilter('ALL')
                          setSearch('')
                        }}
                      >
                        Clear filters
                      </Button>
                    ) : (
                      <Button size="sm" onClick={() => navigate('/ingest')}>
                        + Ingest Profiles
                      </Button>
                    )}
                  </div>
                </td>
              </tr>
            ) : (
              paginatedProfiles.map((profile) => {
                const latest = profile.positions.find((p) => p.latest) ?? profile.positions[0]
                const safePic = allowHttpsUrl(profile.profilePic)
                const isFailed = profile.status === 'FAILED'
                const timeIso = getDisplayTimeIso(profile)

                return (
                  <tr
                    key={profile.slug}
                    onClick={() => setActiveProfile(profile)}
                    className="group cursor-pointer border-b border-zinc-200 last:border-b-0 hover:bg-zinc-50 dark:border-[#27272A] dark:hover:bg-[#18181B]"
                  >
                    <td className="px-4 py-3" onClick={(e) => e.stopPropagation()}>
                      <Checkbox
                        disabled={!isFailed}
                        checked={selectedSlugs.has(profile.slug)}
                        onCheckedChange={(checked) => toggleSelect(profile.slug, checked === true)}
                        aria-label={`Select ${profile.slug}`}
                      />
                    </td>

                    <td className="px-4 py-3">
                      <div className="flex items-center gap-3">
                        {safePic ? (
                          <img
                            src={safePic}
                            alt={profile.name ?? profile.slug}
                            className="h-9 w-9 shrink-0 rounded-full border border-zinc-200 object-cover dark:border-[#27272A]"
                          />
                        ) : (
                          <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full border border-zinc-200 bg-zinc-100 text-[11px] font-semibold text-zinc-600 dark:border-[#27272A] dark:bg-[#18181B] dark:text-zinc-300">
                            {initialsFor(profile.name, profile.slug)}
                          </div>
                        )}
                        <div className="min-w-0">
                          <div className="truncate text-xs font-medium text-zinc-950 dark:text-[#FAFAFA]">
                            {profile.name ?? 'Pending scrape'}
                          </div>
                          <a
                            href={profile.linkedInUrl}
                            target="_blank"
                            rel="noreferrer"
                            onClick={(e) => e.stopPropagation()}
                            className="inline-flex items-center gap-1 font-mono text-[11px] text-lime-700 hover:underline dark:text-lime-400"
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
                          <div className="truncate text-xs text-zinc-900 dark:text-[#FAFAFA]">
                            {latest.position}
                          </div>
                          <div className="truncate text-[11px] text-zinc-500 dark:text-[#A1A1AA]">
                            {latest.companyName}
                          </div>
                        </div>
                      ) : (
                        <span className="text-xs text-zinc-400 dark:text-[#71717A]">—</span>
                      )}
                    </td>

                    <td className="min-w-[140px] whitespace-nowrap px-4 py-3">
                      {profile.filterMatched === true ? (
                        <Pill variant="lime" className="whitespace-nowrap tabular-nums">
                          Match{profile.year ? ` · '${String(profile.year).slice(-2)}` : ''}
                        </Pill>
                      ) : profile.filterMatched === false ? (
                        <Pill variant="neutral" className="whitespace-nowrap tabular-nums">
                          No match{profile.year ? ` · '${String(profile.year).slice(-2)}` : ''}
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
                      {isFailed ? (
                        <Button
                          variant="outline"
                          size="sm"
                          onClick={() => void handleRetrySingle(profile.slug)}
                          disabled={retryingSlug === profile.slug}
                        >
                          {retryingSlug === profile.slug ? 'Retrying...' : 'Retry'}
                        </Button>
                      ) : (
                        <span className="text-xs text-zinc-400 dark:text-[#71717A]">—</span>
                      )}
                    </td>
                  </tr>
                )
              })
            )}
          </tbody>
        </table>
      </div>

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
                className="h-7 rounded-md border border-zinc-200 bg-white px-2 text-xs text-zinc-900 outline-none focus:border-lime-500 dark:border-[#27272A] dark:bg-[#111113] dark:text-[#FAFAFA] dark:focus:border-lime-400"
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
        <div className="fixed bottom-5 left-1/2 z-30 flex -translate-x-1/2 items-center gap-4 rounded-lg border border-zinc-300 bg-white px-4 py-2.5 dark:border-[#3F3F46] dark:bg-[#1F1F23]">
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
                    <Pill variant="lime">
                      Filter: Match{activeProfile.year ? ` · ${activeProfile.year}` : ''}
                    </Pill>
                  )}
                  {activeProfile.filterMatched === false && (
                    <Pill variant="neutral">
                      Filter: No match{activeProfile.year ? ` · ${activeProfile.year}` : ''}
                    </Pill>
                  )}
                </div>
                {activeProfile.status === 'FAILED' && (
                  <Button
                    size="sm"
                    onClick={() => void handleRetrySingle(activeProfile.slug)}
                    disabled={retryingSlug === activeProfile.slug}
                  >
                    {retryingSlug === activeProfile.slug ? 'Retrying...' : 'Retry Profile'}
                  </Button>
                )}
              </div>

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

              {activeProfile.notes.length > 0 && (
                <div>
                  <div className="mb-1.5 text-[11px] font-semibold uppercase tracking-wider text-zinc-500 dark:text-[#71717A]">
                    Notes
                  </div>
                  <ul className="space-y-1 text-xs text-zinc-700 dark:text-zinc-300">
                    {activeProfile.notes.map((n, i) => (
                      <li key={i} className="rounded bg-zinc-100 px-2.5 py-1.5 dark:bg-[#18181B]">
                        {n}
                      </li>
                    ))}
                  </ul>
                </div>
              )}

              <div className="border-t border-zinc-200 pt-3 text-[11px] text-zinc-500 tabular-nums dark:border-[#27272A] dark:text-[#71717A]">
                <div>Created: {formatIst(activeProfile.createdAt)}</div>
                <div>Updated: {formatIst(activeProfile.updatedAt)}</div>
                {activeProfile.scheduled && <div>Scheduled: {formatIst(activeProfile.scheduled)}</div>}
              </div>
            </div>
          </SheetContent>
        )}
      </Sheet>
    </div>
  )
}
