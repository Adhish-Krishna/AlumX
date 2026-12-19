import type { ApiErrorResponse } from '@/types/api'

const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL as string | undefined)?.replace(/\/+$/, '') || 'http://localhost:8080'

export class ApiError extends Error {
  status: number
  code: string
  fieldErrors?: Record<string, string>

  constructor(status: number, code: string, message: string, fieldErrors?: Record<string, string>) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.fieldErrors = fieldErrors
  }
}

let unauthorizedHandler: (() => void) | null = null
let csrfPromise: Promise<string | null> | null = null

export function setUnauthorizedHandler(handler: (() => void) | null) {
  unauthorizedHandler = handler
}

function readCookie(name: string): string | null {
  if (typeof document === 'undefined') return null
  const prefix = `${encodeURIComponent(name)}=`
  for (const part of document.cookie.split(';')) {
    const trimmed = part.trim()
    if (trimmed.startsWith(prefix)) {
      return decodeURIComponent(trimmed.slice(prefix.length))
    }
  }
  return null
}

async function ensureCsrfToken(): Promise<string | null> {
  const existing = readCookie('XSRF-TOKEN')
  if (existing) return existing

  if (!csrfPromise) {
    csrfPromise = fetch(`${API_BASE_URL}/auth/csrf`, {
      method: 'GET',
      credentials: 'include',
    })
      .then(() => readCookie('XSRF-TOKEN'))
      .catch(() => null)
      .finally(() => {
        csrfPromise = null
      })
  }
  return csrfPromise
}

export interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'DELETE' | 'PATCH'
  body?: unknown
  formData?: FormData
  headers?: Record<string, string>
  omitCredentials?: boolean
  skipUnauthorizedRedirect?: boolean
}

export async function apiRequest<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const method = options.method ?? 'GET'
  const headers: Record<string, string> = {
    Accept: 'application/json',
    ...options.headers,
  }

  let body: BodyInit | undefined
  if (options.formData) {
    body = options.formData
  } else if (options.body !== undefined) {
    headers['Content-Type'] = 'application/json'
    body = JSON.stringify(options.body)
  }

  if (method !== 'GET' && !options.omitCredentials) {
    const xsrfToken =
      path === '/auth/login' || path === '/auth/setup'
        ? readCookie('XSRF-TOKEN')
        : await ensureCsrfToken()
    if (xsrfToken) {
      headers['X-XSRF-TOKEN'] = xsrfToken
    }
  }

  const response = await fetch(`${API_BASE_URL}${path}`, {
    method,
    headers,
    body,
    credentials: options.omitCredentials ? 'omit' : 'include',
  })

  if (response.status === 401 && !options.skipUnauthorizedRedirect && unauthorizedHandler) {
    unauthorizedHandler()
  }

  if (!response.ok) {
    let payload: ApiErrorResponse | null = null
    try {
      payload = (await response.json()) as ApiErrorResponse
    } catch {
      payload = null
    }
    throw new ApiError(
      response.status,
      payload?.error ?? 'HTTP_ERROR',
      payload?.message ?? `Request failed with status ${response.status}`,
      payload?.fieldErrors,
    )
  }

  if (response.status === 204) {
    return undefined as T
  }

  return (await response.json()) as T
}

export async function apiDownload(path: string, filename: string): Promise<void> {
  const response = await fetch(`${API_BASE_URL}${path}`, {
    method: 'GET',
    credentials: 'include',
  })

  if (response.status === 401 && unauthorizedHandler) {
    unauthorizedHandler()
  }

  if (!response.ok) {
    throw new ApiError(response.status, 'EXPORT_FAILED', `Export failed with status ${response.status}`)
  }

  const blob = await response.blob()
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  document.body.appendChild(link)
  link.click()
  link.remove()
  URL.revokeObjectURL(url)
}
