export class ApiError extends Error {
  readonly status: number
  readonly code: string | null

  constructor(status: number, code: string | null) {
    super(`Request failed with status ${status}`)
    this.name = 'ApiError'
    this.status = status
    this.code = code
  }
}

export function isTooManyRequests(error: unknown) {
  return error instanceof ApiError && error.status === 429
}

export class ConnectionError extends Error {
  constructor(cause: unknown) {
    super('Request did not reach the server', { cause })
    this.name = 'ConnectionError'
  }
}

type RequestOptions = {
  method?: 'GET' | 'POST' | 'PATCH' | 'DELETE'
  body?: unknown
  headers?: Record<string, string>
  signal?: AbortSignal
}

export async function requestJson<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const response = await send(path, options)
  try {
    return await response.json()
  } catch (error) {
    if (options.signal?.aborted) {
      throw error
    }
    throw new ConnectionError(error)
  }
}

export async function requestWithoutContent(path: string, options: RequestOptions = {}) {
  await send(path, options)
}

async function send(path: string, { method = 'GET', body, headers, signal }: RequestOptions) {
  let response: Response
  try {
    response = await fetch(`${import.meta.env.VITE_API_BASE_URL ?? ''}${path}`, {
      method,
      credentials: 'omit',
      signal,
      headers: {
        ...headers,
        ...(body === undefined ? {} : { 'Content-Type': 'application/json' }),
      },
      body: body === undefined ? undefined : JSON.stringify(body),
    })
  } catch (error) {
    if (signal?.aborted) {
      throw error
    }
    throw new ConnectionError(error)
  }
  if (!response.ok) {
    throw new ApiError(response.status, await readErrorCode(response))
  }
  return response
}

async function readErrorCode(response: Response): Promise<string | null> {
  try {
    const problem: unknown = await response.json()
    if (typeof problem === 'object' && problem !== null && 'code' in problem) {
      return typeof problem.code === 'string' ? problem.code : null
    }
    return null
  } catch {
    return null
  }
}
