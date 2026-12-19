import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { accountsApi, authApi, notificationsApi, profilesApi, routingApi, settingsApi } from '@/api/endpoints'
import { TooltipProvider } from '@/components/ui/info-tip'
import { AuthProvider } from '@/context/AuthContext'
import { ThemeProvider } from '@/context/ThemeContext'
import { IngestPage } from '@/pages/IngestPage'
import { LoginPage } from '@/pages/LoginPage'
import { NotificationsPage } from '@/pages/NotificationsPage'
import { ProfilesPage } from '@/pages/ProfilesPage'
import { RoutingPage } from '@/pages/RoutingPage'
import { SettingsPage } from '@/pages/SettingsPage'

function wrap(ui: React.ReactElement) {
  return (
    <TooltipProvider>
      <MemoryRouter>{ui}</MemoryRouter>
    </TooltipProvider>
  )
}

describe('Frontend pages', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    vi.spyOn(authApi, 'me').mockRejectedValue(new Error('Unauthorized'))
    vi.spyOn(accountsApi, 'list').mockResolvedValue([
      {
        id: 'acc-1',
        name: 'bot-01',
        rateLimit: 30,
        interval: 'DAY',
        blocked: false,
        consecutiveErrors: 0,
        blockedAt: null,
        blockedReason: null,
        createdAt: '2026-12-18T00:00:00Z',
        updatedAt: '2026-12-18T00:00:00Z',
      },
    ])
  })

  it('validates and submits LoginPage', async () => {
    const loginSpy = vi
      .spyOn(authApi, 'login')
      .mockResolvedValue({ username: 'admin', message: 'Logged in' })

    render(
      <MemoryRouter>
        <ThemeProvider>
          <AuthProvider>
            <LoginPage />
          </AuthProvider>
        </ThemeProvider>
      </MemoryRouter>,
    )

    fireEvent.change(screen.getByLabelText('Username'), { target: { value: 'admin' } })
    fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'SecretPass123' } })
    fireEvent.click(screen.getByRole('button', { name: 'Sign In' }))

    await waitFor(() => {
      expect(loginSpy).toHaveBeenCalledWith({ userName: 'admin', password: 'SecretPass123' })
    })
  })

  it('shows live valid and invalid line counts in IngestPage Paste List', async () => {
    render(wrap(<IngestPage />))

    const batchTab = screen.getByRole('tab', { name: 'Paste List' })
    fireEvent.mouseDown(batchTab)
    fireEvent.click(batchTab)

    const textarea = await screen.findByPlaceholderText(/arjun-kumar/i)
    fireEvent.change(textarea, {
      target: {
        value: 'https://www.linkedin.com/in/arjun-kumar\nhttp://linkedin.com/company/bad',
      },
    })

    expect(screen.getByText(/1 valid/i)).toBeInTheDocument()
    expect(screen.getByText(/1 invalid \(line 2\)/i)).toBeInTheDocument()
  })

  it('displays account order without chain name and marks unsaved changes on reorder', async () => {
    vi.spyOn(accountsApi, 'list').mockResolvedValue([
      {
        id: 'acc-1',
        name: 'bot-01',
        rateLimit: 30,
        interval: 'DAY',
        blocked: false,
        consecutiveErrors: 0,
        blockedAt: null,
        blockedReason: null,
        createdAt: '2026-12-18T00:00:00Z',
        updatedAt: '2026-12-18T00:00:00Z',
      },
      {
        id: 'acc-2',
        name: 'bot-02',
        rateLimit: 15,
        interval: 'DAY',
        blocked: false,
        consecutiveErrors: 0,
        blockedAt: null,
        blockedReason: null,
        createdAt: '2026-12-18T00:00:00Z',
        updatedAt: '2026-12-18T00:00:00Z',
      },
    ])
    vi.spyOn(routingApi, 'list').mockResolvedValue([
      {
        id: 'route-1',
        name: 'primary-chain',
        chain: [
          { accountId: 'acc-1', accountName: 'bot-01', position: 0 },
          { accountId: 'acc-2', accountName: 'bot-02', position: 1 },
        ],
        createdAt: '2026-12-18T00:00:00Z',
        updatedAt: '2026-12-18T00:00:00Z',
      },
    ])

    render(wrap(<RoutingPage />))

    expect(await screen.findByText('bot-01')).toBeInTheDocument()
    expect(screen.queryByLabelText('Chain Name')).not.toBeInTheDocument()
    expect(screen.queryByText('Unsaved changes')).not.toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Move bot-02 up' }))
    expect(screen.getByText('Unsaved changes')).toBeInTheDocument()
  })

  it('loads and resets SettingsPage defaults', async () => {
    vi.spyOn(settingsApi, 'get').mockResolvedValue({
      settings: {
        inter_request_interval_seconds: '45',
        max_profile_retries: '3',
      },
    })

    render(wrap(<SettingsPage />))

    const intervalInput = await screen.findByLabelText('Delay between requests (seconds)')
    await waitFor(() => {
      expect(intervalInput).toHaveValue(45)
    })

    fireEvent.click(screen.getByRole('button', { name: 'Reset to defaults' }))
    expect(intervalInput).toHaveValue(30)
    expect(screen.getByLabelText('Max automatic retries')).toHaveValue(1)
  })

  it('starts with no global filter and saves configured conditions', async () => {
    vi.spyOn(settingsApi, 'get').mockResolvedValue({
      settings: {
        inter_request_interval_seconds: '30',
        max_profile_retries: '1',
      },
    })
    const editSpy = vi.spyOn(settingsApi, 'edit').mockResolvedValue({
      settings: {
        inter_request_interval_seconds: '30',
        max_profile_retries: '1',
        profile_filter: JSON.stringify({
          logic: 'OR',
          conditions: [{ field: 'SCHOOL', operator: 'CONTAINS', value: 'psg' }],
        }),
      },
    })

    render(wrap(<SettingsPage />))

    expect(await screen.findByText(/No filter configured/i)).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Add condition' }))
    fireEvent.click(screen.getByRole('button', { name: 'OR' }))
    fireEvent.change(screen.getByLabelText('Condition 1 value'), { target: { value: 'psg' } })
    fireEvent.click(screen.getByRole('button', { name: 'Save Settings' }))

    await waitFor(() => {
      expect(editSpy).toHaveBeenCalledWith({
        settings: {
          inter_request_interval_seconds: '30',
          max_profile_retries: '1',
          profile_filter: JSON.stringify({
            logic: 'OR',
            conditions: [{ field: 'SCHOOL', operator: 'CONTAINS', value: 'psg' }],
          }),
        },
      })
    })
  })

  it('sorts ProfilesPage rows in ascending order of scheduled/updated time via single admin fetch', async () => {
    vi.spyOn(profilesApi, 'listAdmin').mockResolvedValue({
      items: [
        {
          slug: 'later-user',
          linkedInUrl: 'https://www.linkedin.com/in/later-user',
          name: null,
          profilePic: null,
          education: null,
          year: null,
          filterMatched: null,
          filterManualOverride: false,
          status: 'SCHEDULED',
          scheduled: '2026-12-18T18:36:00Z',
          error: null,
          positions: [],
          notes: [],
          createdAt: '2026-12-18T06:00:00Z',
          updatedAt: '2026-12-18T06:00:00Z',
        },
        {
          slug: 'earlier-user',
          linkedInUrl: 'https://www.linkedin.com/in/earlier-user',
          name: null,
          profilePic: null,
          education: null,
          year: null,
          filterMatched: null,
          filterManualOverride: false,
          status: 'SCHEDULED',
          scheduled: '2026-12-18T06:21:00Z',
          error: null,
          positions: [],
          notes: [],
          createdAt: '2026-12-18T06:00:00Z',
          updatedAt: '2026-12-18T06:00:00Z',
        },
      ],
      counts: {
        all: 2,
        scheduled: 2,
        pending: 0,
        processing: 0,
        finished: 0,
        failed: 0,
        needsReview: 0,
      },
    })

    render(wrap(<ProfilesPage />))

    await screen.findByText('@earlier-user')
    const links = screen.getAllByRole('link')
    expect(links.map((el) => el.textContent)).toEqual(['@earlier-user', '@later-user'])
  })

  it('allows manually approving an unmatched profile from Needs Review', async () => {
    const unmatched = {
      slug: 'review-me',
      linkedInUrl: 'https://www.linkedin.com/in/review-me',
      name: 'Priya Nair',
      profilePic: null,
      education: 'PSG College of Technology',
      year: 2023,
      filterMatched: false,
      filterManualOverride: false,
      status: 'FINISHED' as const,
      scheduled: null,
      error: null,
      positions: [],
      notes: [],
      createdAt: '2026-12-18T06:00:00Z',
      updatedAt: '2026-12-18T06:00:00Z',
    }
    vi.spyOn(profilesApi, 'listAdmin').mockResolvedValue({
      items: [unmatched],
      counts: {
        all: 1,
        scheduled: 0,
        pending: 0,
        processing: 0,
        finished: 1,
        failed: 0,
        needsReview: 1,
      },
    })
    const updateSpy = vi.spyOn(profilesApi, 'updateFilter').mockResolvedValue({
      ...unmatched,
      filterMatched: true,
      filterManualOverride: true,
    })

    render(wrap(<ProfilesPage />))

    await screen.findByText('Not Matched · \'23')
    fireEvent.click(screen.getByRole('button', { name: 'Approve' }))

    await waitFor(() => {
      expect(updateSpy).toHaveBeenCalledWith('review-me', {
        filterMatched: true,
        year: 2023,
        manualOverride: true,
      })
    })
    expect(await screen.findByText(/Match · Manual/i)).toBeInTheDocument()
  })

  it('deletes a profile after confirmation in ProfilesPage', async () => {
    const profile = {
      slug: 'delete-me',
      linkedInUrl: 'https://www.linkedin.com/in/delete-me',
      name: 'Delete Me',
      profilePic: null,
      education: null,
      year: 2024,
      filterMatched: true,
      filterManualOverride: false,
      status: 'FINISHED' as const,
      scheduled: null,
      error: null,
      positions: [],
      notes: [],
      createdAt: '2026-12-18T06:00:00Z',
      updatedAt: '2026-12-18T06:00:00Z',
    }
    vi.spyOn(profilesApi, 'listAdmin').mockResolvedValue({
      items: [profile],
      counts: {
        all: 1,
        scheduled: 0,
        pending: 0,
        processing: 0,
        finished: 1,
        failed: 0,
        needsReview: 0,
      },
    })
    const deleteSpy = vi.spyOn(profilesApi, 'delete').mockResolvedValue(undefined)

    render(wrap(<ProfilesPage />))

    await screen.findByText('@delete-me')
    fireEvent.click(screen.getByRole('button', { name: 'Delete Delete Me' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Delete Profile' }))

    await waitFor(() => {
      expect(deleteSpy).toHaveBeenCalledWith('delete-me')
    })
    await waitFor(() => {
      expect(screen.queryByText('@delete-me')).not.toBeInTheDocument()
    })
  })

  it('renders unread notifications by default and shows all under the All tab', async () => {
    vi.spyOn(notificationsApi, 'list').mockResolvedValue([
      {
        id: 'notif-1',
        accountId: 'acc-1',
        accountName: 'bot-01',
        type: 'ACCOUNT_BLOCKED',
        message: "Account 'bot-01' was blocked after 3 consecutive errors (LINKEDIN_BLOCKED_999).",
        read: false,
        createdAt: '2026-12-18T06:00:00Z',
      },
      {
        id: 'notif-2',
        accountId: 'acc-2',
        accountName: 'bot-02',
        type: 'ACCOUNT_BLOCKED',
        message: "Account 'bot-02' session was rejected.",
        read: true,
        createdAt: '2026-12-18T05:00:00Z',
      },
    ])
    const markReadSpy = vi.spyOn(notificationsApi, 'markRead').mockResolvedValue(undefined)

    render(wrap(<NotificationsPage />))

    expect(await screen.findByText(/Account 'bot-01' was blocked/i)).toBeInTheDocument()
    expect(screen.queryByText(/Account 'bot-02' session was rejected/i)).not.toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Mark read' }))

    await waitFor(() => {
      expect(markReadSpy).toHaveBeenCalledWith('notif-1')
    })
    expect(screen.getByText('No unread notifications.')).toBeInTheDocument()

    fireEvent.mouseDown(screen.getByRole('tab', { name: /All/i }))
    fireEvent.click(screen.getByRole('tab', { name: /All/i }))

    expect(await screen.findByText(/Account 'bot-01' was blocked/i)).toBeInTheDocument()
    expect(screen.getByText(/Account 'bot-02' session was rejected/i)).toBeInTheDocument()
  })

  it('paginates ProfilesPage rows and switches pages', async () => {
    const items = Array.from({ length: 12 }, (_, idx) => {
      const num = idx + 1
      const slug = `alumni-${String(num).padStart(2, '0')}`
      const minute = String(num).padStart(2, '0')
      return {
        slug,
        linkedInUrl: `https://www.linkedin.com/in/${slug}`,
        name: `Alumni ${String(num).padStart(2, '0')}`,
        profilePic: null,
        education: null,
        year: null,
        filterMatched: null,
        filterManualOverride: false,
        status: 'FINISHED' as const,
        scheduled: null,
        error: null,
        positions: [],
        notes: [],
        createdAt: `2026-12-18T06:${minute}:00Z`,
        updatedAt: `2026-12-18T06:${minute}:00Z`,
      }
    })
    vi.spyOn(profilesApi, 'listAdmin').mockResolvedValue({
      items,
      counts: {
        all: 12,
        scheduled: 0,
        pending: 0,
        processing: 0,
        finished: 12,
        failed: 0,
        needsReview: 0,
      },
    })

    render(wrap(<ProfilesPage />))

    await screen.findByText('@alumni-01')
    expect(screen.getByText('@alumni-12')).toBeInTheDocument()

    fireEvent.change(screen.getByLabelText('Rows per page'), { target: { value: '10' } })
    expect(screen.getByText('@alumni-10')).toBeInTheDocument()
    expect(screen.queryByText('@alumni-11')).not.toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Next page' }))
    expect(screen.getByText('@alumni-11')).toBeInTheDocument()
    expect(screen.getByText('@alumni-12')).toBeInTheDocument()
    expect(screen.queryByText('@alumni-01')).not.toBeInTheDocument()
  })
})
