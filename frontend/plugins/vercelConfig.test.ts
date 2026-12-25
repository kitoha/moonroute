import { readFileSync } from 'node:fs'
import { expect, test } from 'vitest'

type HeaderRule = { source: string; headers: { key: string; value: string }[] }
type VercelConfig = {
  rewrites: { source: string; destination: string }[]
  headers: HeaderRule[]
}

const config: VercelConfig = JSON.parse(readFileSync('vercel.json', 'utf8'))

function matches(source: string, path: string) {
  return new RegExp(`^${source}$`).test(path)
}

function rewriteOf(path: string) {
  return config.rewrites.find(({ source }) => matches(source, path))?.destination
}

function headersOf(path: string) {
  return Object.fromEntries(
    config.headers
      .filter(({ source }) => matches(source, path))
      .flatMap(({ headers }) => headers.map(({ key, value }) => [key, value])),
  )
}

test.each([
  '/',
  '/new',
  '/privacy',
  '/how-it-works',
  '/m/k3x9q2ab',
  '/m/k3x9q2ab/',
  '/m/k3x9q2ab.',
  '/m/k3x9q2ab/join',
  '/m/k3x9q2ab/share',
  '/unknown',
])('opens the app at %s', (path) => {
  expect(rewriteOf(path)).toBe('/index.html')
})

test.each([
  '/assets/index-old.js',
  '/assets/missing',
  '/missing.png',
  '/robots.txt',
  '/.well-known/security.txt',
  '/api/meetings/k3x9q2ab',
])('does not answer %s with the app', (path) => {
  expect(rewriteOf(path)).toBeUndefined()
})

test('keeps only hashed assets in the cache for a long time', () => {
  expect(headersOf('/assets/index-abc.js')['Cache-Control']).toContain('immutable')
  expect(headersOf('/m/k3x9q2ab')).not.toHaveProperty('Cache-Control')
  expect(headersOf('/og-image.png')).not.toHaveProperty('Cache-Control')
})

test('protects every page and keeps the meeting address private', () => {
  const headers = headersOf('/m/k3x9q2ab')
  expect(headers['Referrer-Policy']).toBe('no-referrer')
  expect(headers['X-Content-Type-Options']).toBe('nosniff')
  expect(headers['X-Frame-Options']).toBe('DENY')
  expect(headers['Content-Security-Policy']).toContain("frame-ancestors 'none'")
  expect(headers['Content-Security-Policy']).not.toMatch(/unsafe-/)
})

test('does not restrict sharing and copying', () => {
  const policy = headersOf('/m/k3x9q2ab')['Permissions-Policy']
  expect(policy).toContain('geolocation=()')
  expect(policy).not.toMatch(/web-share|clipboard-write/)
})
