import { apiDownload, apiRequest } from './client'
import type {
  AccountResponse,
  AddAccountRequest,
  AuthResponse,
  BatchIngestRequest,
  BulkRetryRequest,
  CreateRoutingRequest,
  DetailedProfileResponse,
  EditAccountRequest,
  EditRoutingRequest,
  EditSettingsRequest,
  IngestRequest,
  IngestResponse,
  LoginRequest,
  NotificationResponse,
  PublicAlumniProfileResponse,
  RetryResponse,
  RoutingResponse,
  SettingsResponse,
  SetupRequest,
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
  listPublic: (limit = 100, page = 0) =>
    apiRequest<PublicAlumniProfileResponse[]>(`/profile?limit=${limit}&page=${page}`, {
      omitCredentials: true,
    }),
  getDetailed: (slug: string) =>
    apiRequest<DetailedProfileResponse>(`/profile/${encodeURIComponent(slug)}`),
  retrySingle: (slug: string) =>
    apiRequest<RetryResponse>(`/profile/${encodeURIComponent(slug)}/retry`, {
      method: 'POST',
    }),
  retryBulk: (body: BulkRetryRequest) =>
    apiRequest<RetryResponse>('/profile/retry', {
      method: 'POST',
      body,
    }),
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

export const accountsApi = {
  list: () => apiRequest<AccountResponse[]>('/account'),
  add: (body: AddAccountRequest) =>
    apiRequest<AccountResponse>('/account/add', { method: 'POST', body }),
  edit: (body: EditAccountRequest) =>
    apiRequest<AccountResponse>('/account/edit', { method: 'PUT', body }),
  delete: (id: string) =>
    apiRequest<void>(`/account/delete/${encodeURIComponent(id)}`, { method: 'DELETE' }),
}

export const routingApi = {
  list: () => apiRequest<RoutingResponse[]>('/routing'),
  create: (body: CreateRoutingRequest) =>
    apiRequest<RoutingResponse>('/routing/create', { method: 'POST', body }),
  edit: (body: EditRoutingRequest) =>
    apiRequest<RoutingResponse>('/routing/edit', { method: 'PUT', body }),
  delete: (id: string) =>
    apiRequest<void>(`/routing/delete/${encodeURIComponent(id)}`, { method: 'DELETE' }),
}

export const settingsApi = {
  get: () => apiRequest<SettingsResponse>('/settings'),
  edit: (body: EditSettingsRequest) =>
    apiRequest<SettingsResponse>('/settings/edit', { method: 'PUT', body }),
}

export const notificationsApi = {
  list: () => apiRequest<NotificationResponse[]>('/notifications'),
  markRead: (id: string) =>
    apiRequest<void>(`/notifications/${encodeURIComponent(id)}/read`, { method: 'POST' }),
  markAllRead: () =>
    apiRequest<void>('/notifications/read-all', { method: 'POST' }),
}
