import { CheckCheck } from 'lucide-react'
import { useCallback, useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { ApiError } from '@/api/client'
import { notificationsApi } from '@/api/endpoints'
import { AppLoader } from '@/components/ui/app-loader'
import { Pill } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { EmptyState } from '@/components/ui/empty-state'
import { Tabs, TabsContent, TabsList, TabsTrigger } from '@/components/ui/tabs'
import { formatIst } from '@/lib/time'
import type { NotificationResponse } from '@/types/api'

export function NotificationsPage() {
  const navigate = useNavigate()
  const [items, setItems] = useState<NotificationResponse[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)
  const [markingAll, setMarkingAll] = useState(false)

  const loadNotifications = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      setItems(await notificationsApi.list())
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to load notifications.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    void loadNotifications()
  }, [loadNotifications])

  const unreadItems = items.filter((n) => !n.read)
  const unreadCount = unreadItems.length

  const renderList = (list: NotificationResponse[], emptyMessage: string) => (
    <div className="overflow-hidden rounded-lg border border-zinc-200 bg-white dark:border-[#27272A] dark:bg-[#111113]">
      {loading ? (
        <div className="py-10">
          <AppLoader size="sm" label="Loading notifications..." />
        </div>
      ) : list.length === 0 ? (
        <EmptyState
          illustration="notifications"
          title={emptyMessage}
          description="Alerts appear here if LinkedIn pauses or rejects one of your accounts."
        />
      ) : (
        <div>
          {list.map((n) => (
            <div
              key={n.id}
              className="flex flex-wrap items-start justify-between gap-3 border-b border-zinc-200 px-4 py-3.5 last:border-b-0 dark:border-[#27272A]"
            >
              <div className="min-w-0 flex-1">
                <div className="flex flex-wrap items-center gap-2">
                  {!n.read && (
                    <span
                      className="h-2 w-2 rounded-full bg-lime-500 dark:bg-lime-400"
                      aria-label="Unread"
                    />
                  )}
                  <span className="font-mono text-xs font-medium text-zinc-950 dark:text-[#FAFAFA]">
                    {n.accountName}
                  </span>
                  <Pill variant="amber">{n.type}</Pill>
                  <span className="text-[11px] text-zinc-400 tabular-nums dark:text-[#71717A]">
                    {formatIst(n.createdAt)}
                  </span>
                </div>
                <p className="mt-1.5 text-xs text-zinc-700 dark:text-zinc-300">
                  {n.message}
                </p>
              </div>

              <div className="flex items-center gap-2">
                <Button
                  variant="outline"
                  size="sm"
                  onClick={() => navigate('/accounts')}
                >
                  Update Credentials
                </Button>
                {!n.read && (
                  <Button
                    variant="ghost"
                    size="sm"
                    onClick={() => void handleMarkRead(n.id)}
                  >
                    Mark read
                  </Button>
                )}
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  )

  const handleMarkRead = async (id: string) => {
    try {
      await notificationsApi.markRead(id)
      setItems((prev) => prev.map((n) => (n.id === id ? { ...n, read: true } : n)))
      window.dispatchEvent(new Event('alumx:notifications-updated'))
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to mark notification as read.')
    }
  }

  const handleMarkAllRead = async () => {
    setMarkingAll(true)
    try {
      await notificationsApi.markAllRead()
      setItems((prev) => prev.map((n) => ({ ...n, read: true })))
      window.dispatchEvent(new Event('alumx:notifications-updated'))
    } catch (err) {
      setError(err instanceof ApiError ? err.message : 'Failed to mark all as read.')
    } finally {
      setMarkingAll(false)
    }
  }

  return (
    <div className="mx-auto max-w-3xl">
      <div className="mb-5 flex flex-wrap items-start justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold tracking-tight text-zinc-950 dark:text-[#FAFAFA]">
            Notifications
          </h1>
          <p className="mt-1 text-xs text-zinc-500 dark:text-[#A1A1AA]">
            Account block alerts when LinkedIn blocks an account or rejects its session.
          </p>
        </div>
        {unreadCount > 0 && (
          <Button variant="outline" onClick={handleMarkAllRead} disabled={markingAll}>
            <CheckCheck className="h-3.5 w-3.5" />
            {markingAll ? 'Marking...' : 'Mark all read'}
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

      <Tabs defaultValue="unread">
        <TabsList className="mb-4">
          <TabsTrigger value="unread">
            Unread
            <span className="rounded-full bg-zinc-100 px-1.5 py-0.5 text-[10px] font-semibold tabular-nums text-zinc-700 dark:bg-zinc-800 dark:text-zinc-300">
              {unreadCount}
            </span>
          </TabsTrigger>
          <TabsTrigger value="all">
            All
            <span className="rounded-full bg-zinc-100 px-1.5 py-0.5 text-[10px] font-semibold tabular-nums text-zinc-700 dark:bg-zinc-800 dark:text-zinc-300">
              {items.length}
            </span>
          </TabsTrigger>
        </TabsList>

        <TabsContent value="unread">
          {renderList(unreadItems, 'No unread notifications.')}
        </TabsContent>

        <TabsContent value="all">
          {renderList(items, 'No notifications yet.')}
        </TabsContent>
      </Tabs>
    </div>
  )
}
