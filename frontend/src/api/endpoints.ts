import { apiDownload, apiRequest } from './client'
import type {
  AdminProfileListResponse,
  AuthResponse,
  BatchIngestRequest,
  BulkRetryRequest,
  CreateInviteRequest,
  CreateNoteRequest,
  DetailedProfileResponse,
  EditSettingsRequest,
  IngestRequest,
  IngestResponse,
  InviteResponse,
  LoginRequest,
  NoteItem,
  PublicProfilePageResponse,
  RetryResponse,
  SettingsResponse,
  SetupRequest,
  UpdateFilterRequest,
  UpdateNoteRequest,
  WorkersOverviewResponse,
} from '@/types/api'

export const authApi = {
  me: () => apiRequest<AuthResponse>('/auth/me', { skipUnauthorizedRedirect: true }),
  login: (body: LoginRequest) =>
    apiRequest<AuthResponse>('/auth/login', {
      method: 'POST',
      body,
      skipUnauthorizedRedirect: true,
    }),
  setup: (body: SetupRequest, bootstrapToken?: string) =>
    apiRequest<AuthResponse>('/auth/setup', {
      method: 'POST',
      body,
      headers: bootstrapToken ? { 'X-Bootstrap-Token': bootstrapToken } : undefined,
      skipUnauthorizedRedirect: true,
    }),
  logout: () => apiRequest<AuthResponse>('/auth/logout', { method: 'POST' }),
}

export const profilesApi = {
  listPublic: (limit = 25, page = 0, matched?: boolean) => {
    const params = new URLSearchParams({ limit: String(limit), page: String(page) })
    if (matched !== undefined) params.set('matched', String(matched))
    return apiRequest<PublicProfilePageResponse>(`/profile?${params.toString()}`, {
      omitCredentials: true,
    })
  },
  listAdmin: () =>
    apiRequest<AdminProfileListResponse>('/profile/admin'),
  getDetailed: (slug: string) =>
    apiRequest<DetailedProfileResponse>(`/profile/${encodeURIComponent(slug)}`),
  updateFilter: (slug: string, body: UpdateFilterRequest) =>
    apiRequest<DetailedProfileResponse>(`/profile/${encodeURIComponent(slug)}/filter`, {
      method: 'PATCH',
      body,
    }),
  delete: (slug: string) =>
    apiRequest<void>(`/profile/${encodeURIComponent(slug)}`, {
      method: 'DELETE',
    }),
  retrySingle: (slug: string) =>
    apiRequest<RetryResponse>(`/profile/${encodeURIComponent(slug)}/retry`, {
      method: 'POST',
    }),
  retryBulk: (body: BulkRetryRequest) =>
    apiRequest<RetryResponse>('/profile/retry', {
      method: 'POST',
      body,
    }),
  listNotes: (slug: string) =>
    apiRequest<NoteItem[]>(`/profile/${encodeURIComponent(slug)}/notes`),
  addNote: (slug: string, body: CreateNoteRequest) =>
    apiRequest<NoteItem>(`/profile/${encodeURIComponent(slug)}/notes`, {
      method: 'POST',
      body,
    }),
  updateNote: (slug: string, noteId: string, body: UpdateNoteRequest) =>
    apiRequest<NoteItem>(
      `/profile/${encodeURIComponent(slug)}/notes/${encodeURIComponent(noteId)}`,
      { method: 'PUT', body },
    ),
  deleteNote: (slug: string, noteId: string) =>
    apiRequest<void>(
      `/profile/${encodeURIComponent(slug)}/notes/${encodeURIComponent(noteId)}`,
      { method: 'DELETE' },
    ),
  exportCsv: () => apiDownload('/profile/export', 'alumni-export.csv'),
}

export const ingestApi = {
  single: (body: IngestRequest) =>
    apiRequest<IngestResponse>('/ingest', { method: 'POST', body }),
  batch: (body: BatchIngestRequest) =>
    apiRequest<IngestResponse>('/ingest/batch', { method: 'POST', body }),
  csv: (file: File) => {
    const formData = new FormData()
    formData.append('file', file)
    return apiRequest<IngestResponse>('/ingest/csv', {
      method: 'POST',
      formData,
    })
  },
}

export const workersApi = {
  overview: () => apiRequest<WorkersOverviewResponse>('/workers'),
  createInvite: (body: CreateInviteRequest) =>
    apiRequest<InviteResponse>('/workers/invites', { method: 'POST', body }),
  deleteInvite: (id: string) =>
    apiRequest<void>(`/workers/invites/${encodeURIComponent(id)}`, { method: 'DELETE' }),
  revoke: (id: string) =>
    apiRequest<void>(`/workers/${encodeURIComponent(id)}`, { method: 'DELETE' }),
}

export const settingsApi = {
  get: () => apiRequest<SettingsResponse>('/settings'),
  edit: (body: EditSettingsRequest) =>
    apiRequest<SettingsResponse>('/settings/edit', { method: 'PUT', body }),
}
