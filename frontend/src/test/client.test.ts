import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { apiRequest } from '@/api/client'

describe('apiRequest CSRF bootstrap', () => {
  const originalFetch = globalThis.fetch

  beforeEach(() => {
    document.cookie = 'XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/'
  })

  afterEach(() => {
    globalThis.fetch = originalFetch
    vi.restoreAllMocks()
  })

  it('fetches /auth/csrf before POST when XSRF-TOKEN cookie is missing', async () => {
    const fetchMock = vi.fn(async (input: RequestInfo | URL, _init?: RequestInit) => {
      const url = String(input)
      if (url.endsWith('/auth/csrf')) {
        document.cookie = 'XSRF-TOKEN=fresh-csrf-token; path=/'
        return new Response(null, { status: 204 })
      }
      return new Response(JSON.stringify({ retried: 1, status: 'PENDING' }), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      })
    })
    globalThis.fetch = fetchMock as unknown as typeof fetch

    await apiRequest('/profile/john-doe/retry', { method: 'POST' })

    expect(fetchMock).toHaveBeenCalledTimes(2)
    expect(String(fetchMock.mock.calls[0][0])).toMatch(/\/auth\/csrf$/)
    const retryCallInit = fetchMock.mock.calls[1][1]
    expect((retryCallInit?.headers as Record<string, string>)['X-XSRF-TOKEN']).toBe('fresh-csrf-token')
  })
})
