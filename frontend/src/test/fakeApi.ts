import { vi } from 'vitest'

type FakeRequest = {
  method: string
  url: URL
  body: unknown
  headers: Headers
  signal: AbortSignal | null
}
type FakeHandler = (request: FakeRequest) => Response | Promise<Response>

export function stubApi(handlers: Record<string, FakeHandler>) {
  const requests: FakeRequest[] = []
  vi.stubGlobal(
    'fetch',
    vi.fn(async (path: string, init: RequestInit = {}) => {
      const request: FakeRequest = {
        method: init.method ?? 'GET',
        url: new URL(path, 'http://localhost'),
        body: typeof init.body === 'string' ? JSON.parse(init.body) : undefined,
        headers: new Headers(init.headers),
        signal: init.signal ?? null,
      }
      requests.push(request)
      const handler = handlers[`${request.method} ${request.url.pathname}`]
      if (!handler) {
        throw new Error(`Unexpected request ${request.method} ${request.url.pathname}`)
      }
      return handler(request)
    }),
  )
  return requests
}

export function problem(status: number, code: string) {
  return Response.json({ status, code }, { status })
}

export function connectionFailure(): never {
  throw new TypeError('Failed to fetch')
}
