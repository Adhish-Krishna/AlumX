import { describe, expect, it } from 'vitest'
import { allowHttpsUrl, extractSlugFromProfileUrl, parseLinkedInProfileUrl } from '@/lib/linkedin'
import { formatIst, istInputToUtcIso } from '@/lib/time'

describe('LinkedIn URL & security helpers', () => {
  it('canonicalizes valid LinkedIn profile URLs', () => {
    expect(parseLinkedInProfileUrl('https://www.linkedin.com/in/john-doe/')).toEqual({
      slug: 'john-doe',
      canonicalUrl: 'https://www.linkedin.com/in/john-doe',
    })
    expect(parseLinkedInProfileUrl('https://linkedin.com/in/jane-smith-2024')).toEqual({
      slug: 'jane-smith-2024',
      canonicalUrl: 'https://www.linkedin.com/in/jane-smith-2024',
    })
  })

  it('rejects non-https, userinfo, custom ports, and non-profile paths', () => {
    expect(parseLinkedInProfileUrl('http://www.linkedin.com/in/john-doe')).toBeNull()
    expect(parseLinkedInProfileUrl('https://user@www.linkedin.com/in/john-doe')).toBeNull()
    expect(parseLinkedInProfileUrl('https://www.linkedin.com:8443/in/john-doe')).toBeNull()
    expect(parseLinkedInProfileUrl('https://www.linkedin.com/company/acme-corp')).toBeNull()
    expect(extractSlugFromProfileUrl('https://evil.com/in/john')).toBeNull()
  })

  it('allowlists only https URLs for images', () => {
    expect(allowHttpsUrl('https://media.licdn.com/pic.jpg')).toBe('https://media.licdn.com/pic.jpg')
    expect(allowHttpsUrl('javascript:alert(1)')).toBeNull()
    expect(allowHttpsUrl('http://example.com/pic.jpg')).toBeNull()
  })

  it('converts IST datetime-local input to UTC ISO and formats in IST', () => {
    const utcIso = istInputToUtcIso('2026-12-18T14:30')
    expect(utcIso).toBe('2026-12-18T09:00:00.000Z')
    expect(formatIst(utcIso)).toContain('14:30 IST')
  })
})
