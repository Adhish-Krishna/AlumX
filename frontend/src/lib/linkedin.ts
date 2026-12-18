const SLUG_REGEX = /^[A-Za-z0-9-]+$/
const PATH_REGEX = /^\/in\/([A-Za-z0-9-]+)\/?$/

export function parseLinkedInProfileUrl(raw: string): { slug: string; canonicalUrl: string } | null {
  const trimmed = raw.trim()
  if (!trimmed) return null

  try {
    const uri = new URL(trimmed)
    if (uri.protocol !== 'https:') return null
    if (uri.username || uri.password || uri.port) return null
    if (uri.hostname !== 'www.linkedin.com' && uri.hostname !== 'linkedin.com') return null

    const match = PATH_REGEX.exec(uri.pathname)
    if (!match) return null
    const slug = match[1]
    return {
      slug,
      canonicalUrl: `https://www.linkedin.com/in/${slug}`,
    }
  } catch {
    return null
  }
}

export function extractSlugFromProfileUrl(url: string): string | null {
  const parsed = parseLinkedInProfileUrl(url)
  if (parsed) return parsed.slug
  const trimmed = url.trim()
  return SLUG_REGEX.test(trimmed) ? trimmed : null
}

export function allowHttpsUrl(url: string | null | undefined): string | null {
  if (!url) return null
  try {
    const parsed = new URL(url.trim())
    return parsed.protocol === 'https:' ? parsed.toString() : null
  } catch {
    return null
  }
}
