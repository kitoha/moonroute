import { expect, test, vi } from 'vitest'
import { ApiError, ConnectionError, requestJson, requestWithoutContent } from './client'

function stubFetch(respond: () => Response) {
  const fetchStub = vi.fn(async (_path: string, _init?: RequestInit) => respond())
  vi.stubGlobal('fetch', fetchStub)
  return fetchStub
}

test('sends the body as JSON', async () => {
  const fetchStub = stubFetch(() => Response.json({ code: 'k3x9q2ab' }, { status: 201 }))
  await expect(requestJson('/api/meetings', { method: 'POST', body: { a: 1 } })).resolves.toEqual({
    code: 'k3x9q2ab',
  })
  expect(fetchStub).toHaveBeenCalledWith(
    '/api/meetings',
    expect.objectContaining({
      method: 'POST',
      body: '{"a":1}',
      headers: { 'Content-Type': 'application/json' },
    }),
  )
})

test('reads the status and code of a problem response', async () => {
  stubFetch(() => Response.json({ code: 'MEETING_EXPIRED' }, { status: 410 }))
  await expect(requestJson('/api/meetings/a')).rejects.toMatchObject({
    status: 410,
    code: 'MEETING_EXPIRED',
  })
})

test('keeps the status when the error body is not JSON', async () => {
  stubFetch(() => new Response('<html>', { status: 502 }))
  await expect(requestJson('/api/meetings/a')).rejects.toEqual(new ApiError(502, null))
})

test('reports an unreachable server as a connection error', async () => {
  vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')))
  await expect(requestJson('/api/meetings/a')).rejects.toBeInstanceOf(ConnectionError)
})

test('accepts a response without content', async () => {
  stubFetch(() => new Response(null, { status: 204 }))
  await expect(requestWithoutContent('/a', { method: 'DELETE' })).resolves.toBeUndefined()
})
