import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { accountsApi, authApi, notificationsApi, profilesApi, routingApi, settingsApi } from '@/api/endpoints'
import { AuthProvider } from '@/context/AuthContext'
import { ThemeProvider } from '@/context/ThemeContext'
import { IngestPage } from '@/pages/IngestPage'
import { LoginPage } from '@/pages/LoginPage'
import { NotificationsPage } from '@/pages/NotificationsPage'
import { ProfilesPage } from '@/pages/ProfilesPage'
import { RoutingPage } from '@/pages/RoutingPage'
import { SettingsPage } from '@/pages/SettingsPage'

describe('Frontend pages', () => {
  beforeEach(() => {
    vi.restoreAllMocks()
    vi.spyOn(authApi, 'me').mockRejectedValue(new Error('Unauthorized'))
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

  it('shows live valid and invalid line counts in IngestPage Batch URLs', async () => {
    render(
      <MemoryRouter>
        <IngestPage />
      </MemoryRouter>,
    )

    const batchTab = screen.getByRole('tab', { name: 'Batch URLs' })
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

  it('displays routing chain and marks unsaved changes on reorder', async () => {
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

    render(
      <MemoryRouter>
        <RoutingPage />
      </MemoryRouter>,
    )

    expect(await screen.findByText('bot-01')).toBeInTheDocument()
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

    render(
      <MemoryRouter>
        <SettingsPage />
      </MemoryRouter>,
    )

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

    render(
      <MemoryRouter>
        <SettingsPage />
      </MemoryRouter>,
    )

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

  it('sorts ProfilesPage rows in ascending order of scheduled/updated time', async () => {
    vi.spyOn(profilesApi, 'listPublic').mockResolvedValue([
      {
        Name: null,
        'Profile Pic': null,
        'Latest Company': null,
        'Latest Position': null,
        Education: null,
        Filter: null,
        Year: null,
        'LinkedIn URL': 'https://www.linkedin.com/in/later-user',
        notes: [],
      },
      {
        Name: null,
        'Profile Pic': null,
        'Latest Company': null,
        'Latest Position': null,
        Education: null,
        Filter: null,
        Year: null,
        'LinkedIn URL': 'https://www.linkedin.com/in/earlier-user',
        notes: [],
      },
    ])

    vi.spyOn(profilesApi, 'getDetailed').mockImplementation(async (slug: string) => ({
      slug,
      linkedInUrl: `https://www.linkedin.com/in/${slug}`,
      name: null,
      profilePic: null,
      education: null,
      year: null,
      filterMatched: null,
      status: 'SCHEDULED',
      scheduled: slug === 'earlier-user' ? '2026-12-18T06:21:00Z' : '2026-12-18T18:36:00Z',
      error: null,
      positions: [],
      notes: [],
      createdAt: '2026-12-18T06:00:00Z',
      updatedAt: '2026-12-18T06:00:00Z',
    }))

    render(
      <MemoryRouter>
        <ProfilesPage />
      </MemoryRouter>,
    )

    await screen.findByText('@earlier-user')
    const links = screen.getAllByRole('link')
    expect(links.map((el) => el.textContent)).toEqual(['@earlier-user', '@later-user'])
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

    render(
      <MemoryRouter>
        <NotificationsPage />
      </MemoryRouter>,
    )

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
    const publicRows = Array.from({ length: 12 }, (_, idx) => {
      const num = String(idx + 1).padStart(2, '0')
      return {
        Name: `Alumni ${num}`,
        'Profile Pic': null,
        'Latest Company': null,
        'Latest Position': null,
        Education: null,
        Filter: null,
        Year: null,
        'LinkedIn URL': `https://www.linkedin.com/in/alumni-${num}`,
        notes: [],
      }
    })
    vi.spyOn(profilesApi, 'listPublic').mockResolvedValue(publicRows)
    vi.spyOn(profilesApi, 'getDetailed').mockImplementation(async (slug) => {
      const num = Number(slug.replace('alumni-', ''))
      const minute = String(num).padStart(2, '0')
      return {
        slug,
        linkedInUrl: `https://www.linkedin.com/in/${slug}`,
        name: `Alumni ${String(num).padStart(2, '0')}`,
        profilePic: null,
        education: null,
        year: null,
        filterMatched: null,
        status: 'FINISHED',
        scheduled: null,
        error: null,
        positions: [],
        notes: [],
        createdAt: `2026-12-18T06:${minute}:00Z`,
        updatedAt: `2026-12-18T06:${minute}:00Z`,
      }
    })

    render(
      <MemoryRouter>
        <ProfilesPage />
      </MemoryRouter>,
    )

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
