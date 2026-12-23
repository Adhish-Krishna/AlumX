import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { authApi, profilesApi, settingsApi, workersApi } from '@/api/endpoints'
import { TooltipProvider } from '@/components/ui/info-tip'
import { AuthProvider } from '@/context/AuthContext'
import { ThemeProvider } from '@/context/ThemeContext'
import { IngestPage } from '@/pages/IngestPage'
import { LoginPage } from '@/pages/LoginPage'
import { ProfilesPage } from '@/pages/ProfilesPage'
import { SettingsPage } from '@/pages/SettingsPage'
import { WorkersPage } from '@/pages/WorkersPage'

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
    vi.spyOn(workersApi, 'overview').mockResolvedValue({
      workers: [
        {
          id: 'w-1',
          name: 'Student Chrome',
          status: 'ACTIVE',
          online: true,
          lastIp: '203.0.113.10',
          lastSeenAt: '2026-12-20T07:00:00Z',
          activeSlug: null,
          todayCount: 6,
          dailyLimit: 30,
          createdAt: '2026-12-20T06:00:00Z',
        },
      ],
      invites: [],
    })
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

  it('displays paired workers and creates invite codes in WorkersPage', async () => {
    const inviteSpy = vi.spyOn(workersApi, 'createInvite').mockResolvedValue({
      id: 'inv-1',
      label: 'Arun Laptop',
      inviteCode: 'secret-code-123',
      expiresAt: '2026-12-22T07:00:00Z',
      createdAt: '2026-12-20T07:00:00Z',
    })

    render(wrap(<WorkersPage />))

    expect(await screen.findByText('Student Chrome')).toBeInTheDocument()
    fireEvent.change(screen.getByPlaceholderText(/Student name or label/i), {
      target: { value: 'Arun Laptop' },
    })
    fireEvent.click(screen.getByRole('button', { name: 'Generate Code' }))

    await waitFor(() => {
      expect(inviteSpy).toHaveBeenCalledWith({ label: 'Arun Laptop', expiresInHours: 48 })
    })
    expect(await screen.findByText('secret-code-123')).toBeInTheDocument()
  })

  it('loads and resets SettingsPage defaults', async () => {
    vi.spyOn(settingsApi, 'get').mockResolvedValue({
      settings: {
        worker_lease_timeout_seconds: '240',
        worker_same_ip_cooldown_seconds: '20',
        worker_daily_limit: '25',
        max_profile_retries: '3',
      },
    })

    render(wrap(<SettingsPage />))

    const leaseInput = await screen.findByLabelText('Lease timeout (sec)')
    await waitFor(() => {
      expect(leaseInput).toHaveValue(240)
    })
    expect(screen.getByLabelText('Daily limit per worker')).toHaveValue(25)

    fireEvent.click(screen.getByRole('button', { name: 'Reset to defaults' }))
    expect(leaseInput).toHaveValue(300)
    expect(screen.getByLabelText('Same-IP cooldown (sec)')).toHaveValue(10)
    expect(screen.getByLabelText('Daily limit per worker')).toHaveValue(30)
    expect(screen.getByLabelText('Max automatic retries')).toHaveValue(1)
  })

  it('starts with no global filter and saves configured conditions', async () => {
    vi.spyOn(settingsApi, 'get').mockResolvedValue({
      settings: {
        worker_lease_timeout_seconds: '300',
        worker_same_ip_cooldown_seconds: '10',
        worker_daily_limit: '30',
        max_profile_retries: '1',
      },
    })
    const editSpy = vi.spyOn(settingsApi, 'edit').mockResolvedValue({
      settings: {
        worker_lease_timeout_seconds: '300',
        worker_same_ip_cooldown_seconds: '10',
        worker_daily_limit: '30',
        max_profile_retries: '1',
        profile_filter: JSON.stringify({
          logic: 'OR',
          conditions: [{ field: 'SCHOOL', operator: 'CONTAINS', value: 'acme university' }],
        }),
      },
    })

    render(wrap(<SettingsPage />))

    expect(await screen.findByText(/No filter configured/i)).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Add condition' }))
    fireEvent.click(screen.getByRole('button', { name: 'OR' }))
    fireEvent.change(screen.getByLabelText('Condition 1 value'), { target: { value: 'acme university' } })
    fireEvent.click(screen.getByRole('button', { name: 'Save Settings' }))

    await waitFor(() => {
      expect(editSpy).toHaveBeenCalledWith({
        settings: {
          worker_lease_timeout_seconds: '300',
          worker_same_ip_cooldown_seconds: '10',
          worker_daily_limit: '30',
          max_profile_retries: '1',
          profile_filter: JSON.stringify({
            logic: 'OR',
            conditions: [{ field: 'SCHOOL', operator: 'CONTAINS', value: 'acme university' }],
          }),
        },
      })
    })
  })

  it('requests first admin page and renders rows in backend order', async () => {
    const listSpy = vi.spyOn(profilesApi, 'listAdmin').mockResolvedValue({
      items: [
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
      page: 0,
      limit: 25,
      total: 2,
      hasNext: false,
    })

    render(wrap(<ProfilesPage />))

    await screen.findByText('@earlier-user')
    expect(listSpy).toHaveBeenCalledWith({ status: undefined, matched: undefined, limit: 25, page: 0 })
    const links = screen.getAllByRole('link')
    expect(links.map((el) => el.textContent)).toEqual(['@earlier-user', '@later-user'])
  })

  it('allows manually approving an unmatched profile from Needs Review', async () => {
    const unmatched = {
      slug: 'review-me',
      linkedInUrl: 'https://www.linkedin.com/in/review-me',
      name: 'Priya Nair',
      profilePic: null,
      education: 'Acme University',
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
    vi.spyOn(profilesApi, 'listAdmin')
      .mockResolvedValueOnce({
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
        page: 0,
        limit: 25,
        total: 1,
        hasNext: false,
      })
      .mockResolvedValue({
        items: [{ ...unmatched, filterMatched: true, filterManualOverride: true }],
        counts: {
          all: 1,
          scheduled: 0,
          pending: 0,
          processing: 0,
          finished: 1,
          failed: 0,
          needsReview: 0,
        },
        page: 0,
        limit: 25,
        total: 1,
        hasNext: false,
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
    vi.spyOn(profilesApi, 'listAdmin')
      .mockResolvedValueOnce({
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
        page: 0,
        limit: 25,
        total: 1,
        hasNext: false,
      })
      .mockResolvedValue({
        items: [],
        counts: {
          all: 0,
          scheduled: 0,
          pending: 0,
          processing: 0,
          finished: 0,
          failed: 0,
          needsReview: 0,
        },
        page: 0,
        limit: 25,
        total: 0,
        hasNext: false,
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

  it('paginates ProfilesPage via backend limit and page params', async () => {
    const makeItem = (num: number) => {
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
    }
    const allItems = Array.from({ length: 12 }, (_, idx) => makeItem(idx + 1))
    const baseCounts = {
      all: 12,
      scheduled: 0,
      pending: 0,
      processing: 0,
      finished: 12,
      failed: 0,
      needsReview: 0,
    }
    const listSpy = vi.spyOn(profilesApi, 'listAdmin').mockImplementation(async (params = {}) => {
      const limit = params.limit ?? 25
      const page = params.page ?? 0
      const start = page * limit
      const slice = allItems.slice(start, start + limit)
      return {
        items: slice,
        counts: baseCounts,
        page,
        limit,
        total: allItems.length,
        hasNext: start + limit < allItems.length,
      }
    })

    render(wrap(<ProfilesPage />))

    await screen.findByText('@alumni-01')
    expect(screen.getByText('@alumni-12')).toBeInTheDocument()
    expect(listSpy).toHaveBeenCalledWith({ status: undefined, matched: undefined, limit: 25, page: 0 })

    fireEvent.change(screen.getByLabelText('Rows per page'), { target: { value: '10' } })
    await waitFor(() => {
      expect(listSpy).toHaveBeenCalledWith({ status: undefined, matched: undefined, limit: 10, page: 0 })
    })
    await screen.findByText('@alumni-10')
    expect(screen.queryByText('@alumni-11')).not.toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Next page' }))
    await waitFor(() => {
      expect(listSpy).toHaveBeenCalledWith({ status: undefined, matched: undefined, limit: 10, page: 1 })
    })
    expect(await screen.findByText('@alumni-11')).toBeInTheDocument()
    expect(screen.getByText('@alumni-12')).toBeInTheDocument()
    expect(screen.queryByText('@alumni-01')).not.toBeInTheDocument()
  })

  it('calls searchAdmin API when typing in ProfilesPage search bar', async () => {
    vi.spyOn(profilesApi, 'listAdmin').mockResolvedValue({
      items: [],
      counts: {
        all: 2,
        scheduled: 0,
        pending: 0,
        processing: 0,
        finished: 2,
        failed: 0,
        needsReview: 0,
      },
      page: 0,
      limit: 25,
      total: 2,
      hasNext: false,
    })
    const searchSpy = vi.spyOn(profilesApi, 'searchAdmin').mockResolvedValue({
      items: [
        {
          slug: 'google-alum',
          linkedInUrl: 'https://www.linkedin.com/in/google-alum',
          name: 'Google Alum',
          profilePic: null,
          education: 'IIT',
          year: 2023,
          filterMatched: true,
          filterManualOverride: false,
          status: 'FINISHED',
          scheduled: null,
          error: null,
          positions: [{ companyName: 'Google', companyLogo: null, position: 'SWE', latest: true }],
          notes: [],
          createdAt: '2026-12-18T06:00:00Z',
          updatedAt: '2026-12-18T06:00:00Z',
        },
      ],
      counts: {
        all: 2,
        scheduled: 0,
        pending: 0,
        processing: 0,
        finished: 2,
        failed: 0,
        needsReview: 0,
      },
      page: 0,
      limit: 25,
      total: 1,
      hasNext: false,
    })

    render(wrap(<ProfilesPage />))

    const input = await screen.findByPlaceholderText(/Search name, company, position/i)
    fireEvent.change(input, { target: { value: 'google 2023' } })

    await waitFor(() => {
      expect(searchSpy).toHaveBeenCalledWith({
        q: 'google 2023',
        status: undefined,
        matched: undefined,
        limit: 25,
        page: 0,
      })
    })
    expect(await screen.findByText('@google-alum')).toBeInTheDocument()
  })

  it('hides the Queued tab and shows icon-only retry for finished profiles', async () => {
    vi.spyOn(profilesApi, 'listAdmin').mockResolvedValue({
      items: [
        {
          slug: 'done-user',
          linkedInUrl: 'https://www.linkedin.com/in/done-user',
          name: 'Done User',
          profilePic: null,
          education: null,
          year: 2024,
          filterMatched: true,
          filterManualOverride: false,
          status: 'FINISHED',
          scheduled: null,
          error: null,
          positions: [],
          notes: [],
          noteItems: [],
          createdAt: '2026-12-18T06:00:00Z',
          updatedAt: '2026-12-18T06:00:00Z',
        },
      ],
      counts: {
        all: 1,
        scheduled: 0,
        pending: 0,
        processing: 0,
        finished: 1,
        failed: 0,
        needsReview: 0,
      },
      page: 0,
      limit: 25,
      total: 1,
      hasNext: false,
    })
    const retrySpy = vi.spyOn(profilesApi, 'retrySingle').mockResolvedValue({ retriedCount: 1 })

    render(wrap(<ProfilesPage />))

    await screen.findByText('@done-user')
    expect(screen.queryByRole('tab', { name: /Queued/i })).not.toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Retry Done User' }))
    await waitFor(() => {
      expect(retrySpy).toHaveBeenCalledWith('done-user')
    })
  })

  it('supports adding, editing, and deleting notes in the profile drawer', async () => {
    vi.spyOn(profilesApi, 'listAdmin').mockResolvedValue({
      items: [
        {
          slug: 'noted-user',
          linkedInUrl: 'https://www.linkedin.com/in/noted-user',
          name: 'Noted User',
          profilePic: null,
          education: null,
          year: 2024,
          filterMatched: true,
          filterManualOverride: false,
          status: 'FINISHED',
          scheduled: null,
          error: null,
          positions: [],
          notes: [],
          noteItems: [],
          createdAt: '2026-12-18T06:00:00Z',
          updatedAt: '2026-12-18T06:00:00Z',
        },
      ],
      counts: {
        all: 1,
        scheduled: 0,
        pending: 0,
        processing: 0,
        finished: 1,
        failed: 0,
        needsReview: 0,
      },
      page: 0,
      limit: 25,
      total: 1,
      hasNext: false,
    })
    const addSpy = vi.spyOn(profilesApi, 'addNote').mockResolvedValue({
      id: 'n-1',
      note: 'First note',
      createdAt: '2026-12-20T07:00:00Z',
    })
    const updateSpy = vi.spyOn(profilesApi, 'updateNote').mockResolvedValue({
      id: 'n-1',
      note: 'Updated note',
      createdAt: '2026-12-20T07:00:00Z',
    })
    const deleteSpy = vi.spyOn(profilesApi, 'deleteNote').mockResolvedValue(undefined)

    render(wrap(<ProfilesPage />))

    fireEvent.click(await screen.findByText('Noted User'))
    fireEvent.change(await screen.findByLabelText('New note'), { target: { value: 'First note' } })
    fireEvent.click(screen.getByRole('button', { name: 'Add' }))

    await waitFor(() => {
      expect(addSpy).toHaveBeenCalledWith('noted-user', { note: 'First note' })
    })
    expect(await screen.findByText('First note')).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Edit note' }))
    fireEvent.change(screen.getByLabelText('Edit note'), { target: { value: 'Updated note' } })
    fireEvent.click(screen.getByRole('button', { name: 'Save' }))

    await waitFor(() => {
      expect(updateSpy).toHaveBeenCalledWith('noted-user', 'n-1', { note: 'Updated note' })
    })
    expect(await screen.findByText('Updated note')).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: 'Delete note' }))
    await waitFor(() => {
      expect(deleteSpy).toHaveBeenCalledWith('noted-user', 'n-1')
    })
  })

  it('excludes disconnected and revoked workers from Connected Workers count', async () => {
    vi.spyOn(workersApi, 'overview').mockResolvedValue({
      workers: [
        {
          id: 'w-1',
          name: 'Active One',
          status: 'ACTIVE',
          online: true,
          lastIp: '203.0.113.10',
          lastSeenAt: '2026-12-20T07:00:00Z',
          activeSlug: null,
          todayCount: 6,
          dailyLimit: 30,
          createdAt: '2026-12-20T06:00:00Z',
        },
        {
          id: 'w-2',
          name: 'Left User',
          status: 'DISCONNECTED',
          online: false,
          lastIp: '203.0.113.11',
          lastSeenAt: '2026-12-20T06:50:00Z',
          activeSlug: null,
          todayCount: 4,
          dailyLimit: 30,
          createdAt: '2026-12-20T05:00:00Z',
        },
        {
          id: 'w-3',
          name: 'Revoked User',
          status: 'REVOKED',
          online: false,
          lastIp: '203.0.113.12',
          lastSeenAt: '2026-12-20T06:40:00Z',
          activeSlug: null,
          todayCount: 2,
          dailyLimit: 30,
          createdAt: '2026-12-20T04:00:00Z',
        },
      ],
      invites: [],
    })

    render(wrap(<WorkersPage />))

    const connectedTab = await screen.findByRole('tab', { name: /^Connected\s*1$/i })
    const disconnectedTab = screen.getByRole('tab', { name: /^Disconnected\s*1$/i })
    const revokedTab = screen.getByRole('tab', { name: /^Revoked\s*1$/i })
    expect(connectedTab).toBeInTheDocument()
    expect(disconnectedTab).toBeInTheDocument()
    expect(revokedTab).toBeInTheDocument()

    expect(screen.getByText('Active One')).toBeInTheDocument()
    expect(screen.queryByText('Left User')).not.toBeInTheDocument()
    expect(screen.queryByText('Revoked User')).not.toBeInTheDocument()

    fireEvent.mouseDown(disconnectedTab)
    fireEvent.click(disconnectedTab)
    expect(await screen.findByText('Left User')).toBeInTheDocument()
    expect(screen.queryByText('Active One')).not.toBeInTheDocument()

    fireEvent.mouseDown(revokedTab)
    fireEvent.click(revokedTab)
    expect(await screen.findByText('Revoked User')).toBeInTheDocument()
    expect(screen.queryByText('Left User')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Refresh' })).not.toBeInTheDocument()
  })

  it('shows visual empty state on WorkersPage when a tab has no workers', async () => {
    vi.spyOn(workersApi, 'overview').mockResolvedValue({
      workers: [],
      invites: [],
    })

    render(wrap(<WorkersPage />))

    expect(await screen.findByText('No connected workers yet')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Refresh' })).not.toBeInTheDocument()

    const disconnectedTab = screen.getByRole('tab', { name: /^Disconnected\s*0$/i })
    fireEvent.mouseDown(disconnectedTab)
    fireEvent.click(disconnectedTab)
    expect(await screen.findByText('No disconnected workers')).toBeInTheDocument()
  })
})
