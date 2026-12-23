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
  Filter: boolean | null
  Year: number | null
  'LinkedIn URL': string
  notes: string[]
}

export interface PublicAlumniYearGroup {
  year: number | null
  profiles: PublicAlumniProfileResponse[]
}

export interface PublicProfilePageResponse {
  groups: PublicAlumniYearGroup[]
  page: number
  limit: number
  total: number
  hasNext: boolean
}

export interface PositionItem {
  companyName: string
  companyLogo: string | null
  position: string
  latest: boolean
}

export interface NoteItem {
  id: string
  note: string
  createdAt: string
}

export interface CreateNoteRequest {
  note: string
}

export interface UpdateNoteRequest {
  note: string
}

export interface DetailedProfileResponse {
  slug: string
  linkedInUrl: string
  name: string | null
  profilePic: string | null
  education: string | null
  year: number | null
  filterMatched: boolean | null
  filterManualOverride: boolean
  status: AlumniStatus
  scheduled: string | null
  error: string | null
  positions: PositionItem[]
  notes: string[]
  noteItems?: NoteItem[]
  createdAt: string
  updatedAt: string
}

export interface AdminProfileCounts {
  all: number
  scheduled: number
  pending: number
  processing: number
  finished: number
  failed: number
  needsReview: number
}

export interface AdminProfileListResponse {
  items: DetailedProfileResponse[]
  counts: AdminProfileCounts
  page: number
  limit: number
  total: number
  hasNext: boolean
}

export interface AdminListParams {
  limit?: number
  page?: number
  status?: AlumniStatus
  matched?: boolean
}

export interface ProfileSearchParams {
  q?: string
  name?: string
  company?: string
  position?: string
  education?: string
  year?: number
  matched?: boolean
  limit?: number
  page?: number
}

export interface AdminProfileSearchParams extends ProfileSearchParams {
  status?: AlumniStatus
}

export interface UpdateFilterRequest {
  filterMatched: boolean
  year?: number | null
  manualOverride?: boolean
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

export type WorkerStatus = 'ACTIVE' | 'PAUSED' | 'BLOCKED' | 'DISCONNECTED' | 'REVOKED'

export interface CreateInviteRequest {
  label: string
  expiresInHours?: number
}

export interface InviteResponse {
  id: string
  label: string
  inviteCode: string
  expiresAt: string
  createdAt: string
}

export interface ActiveInviteSummary {
  id: string
  label: string
  expiresAt: string
  createdAt: string
}

export interface WorkerSummaryResponse {
  id: string
  name: string
  status: WorkerStatus
  online: boolean
  lastIp: string | null
  lastSeenAt: string | null
  activeSlug: string | null
  todayCount: number
  dailyLimit: number
  createdAt: string
}

export interface WorkersOverviewResponse {
  workers: WorkerSummaryResponse[]
  invites: ActiveInviteSummary[]
}

export interface SettingsResponse {
  settings: Record<string, string>
}

export interface EditSettingsRequest {
  settings: Record<string, string>
}

export type FilterLogic = 'AND' | 'OR'

export type FilterField =
  | 'SCHOOL'
  | 'DEGREE'
  | 'FIELD_OF_STUDY'
  | 'EDUCATION'
  | 'COMPANY'
  | 'POSITION'
  | 'NAME'
  | 'YEAR'

export type FilterOperator =
  | 'CONTAINS'
  | 'NOT_CONTAINS'
  | 'EQUALS'
  | 'REGEX'
  | 'LTE'
  | 'GTE'
  | 'LT'
  | 'GT'
  | 'EQ'

export interface FilterCondition {
  field: FilterField
  operator: FilterOperator
  value: string
}

export interface ProfileFilter {
  logic: FilterLogic
  conditions: FilterCondition[]
}
