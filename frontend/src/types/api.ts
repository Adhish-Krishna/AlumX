export type AlumniStatus = 'PENDING' | 'PROCESSING' | 'FINISHED' | 'FAILED' | 'SCHEDULED'

export type RateLimitInterval = 'SECOND' | 'MINUTE' | 'HOUR' | 'DAY' | 'MONTH'

export interface ApiErrorResponse {
  error: string
  message: string
  fieldErrors?: Record<string, string>
  timestamp?: string
}

export interface SetupRequest {
  userName: string
  password: string
}

export interface LoginRequest {
  userName: string
  password: string
}

export interface AuthResponse {
  username: string | null
  message: string
}

export interface PublicAlumniProfileResponse {
  Name: string | null
  'Profile Pic': string | null
  'Latest Company': string | null
  'Latest Position': string | null
  Education: string | null
  'PSG CSE': boolean | null
  'PSG Year': number | null
  'LinkedIn URL': string
  notes: string[]
}

export interface PositionItem {
  companyName: string
  companyLogo: string | null
  position: string
  latest: boolean
}

export interface DetailedProfileResponse {
  slug: string
  linkedInUrl: string
  name: string | null
  profilePic: string | null
  education: string | null
  year: number | null
  psgCse: boolean | null
  status: AlumniStatus
  scheduled: string | null
  error: string | null
  positions: PositionItem[]
  notes: string[]
  createdAt: string
  updatedAt: string
}

export interface BulkRetryRequest {
  urls?: string[]
  retryAllFailed: boolean
}

export interface RetryResponse {
  retriedCount: number
}

export interface IngestRequest {
  url: string
  scheduled?: string | null
  notes?: string[]
}

export interface BatchIngestRequest {
  profiles: IngestRequest[]
}

export interface IngestItemResult {
  slug: string
  linkedInUrl: string
  status: string
  duplicate: boolean
}

export interface IngestResponse {
  results: IngestItemResult[]
  createdCount: number
  duplicateCount: number
}

export interface AddAccountRequest {
  name: string
  cookie: string
  userAgent: string
  rateLimit: number
  interval: RateLimitInterval
}

export interface EditAccountRequest {
  id: string
  name: string
  cookie?: string | null
  userAgent: string
  rateLimit: number
  interval: RateLimitInterval
}

export interface AccountResponse {
  id: string
  name: string
  rateLimit: number
  interval: RateLimitInterval
  blocked: boolean
  consecutiveErrors: number
  blockedAt: string | null
  blockedReason: string | null
  createdAt: string
  updatedAt: string
}

export interface NotificationResponse {
  id: string
  accountId: string
  accountName: string
  type: string
  message: string
  read: boolean
  createdAt: string
}

export interface RoutingChainItemRequest {
  accountId: string
  position: number
}

export interface CreateRoutingRequest {
  name: string
  chain: RoutingChainItemRequest[]
}

export interface EditRoutingRequest {
  id: string
  name: string
  chain: RoutingChainItemRequest[]
}

export interface RoutingChainItemResponse {
  accountId: string
  accountName: string
  position: number
}

export interface RoutingResponse {
  id: string
  name: string
  chain: RoutingChainItemResponse[]
  createdAt: string
  updatedAt: string
}

export interface SettingsResponse {
  settings: Record<string, string>
}

export interface EditSettingsRequest {
  settings: Record<string, string>
}
