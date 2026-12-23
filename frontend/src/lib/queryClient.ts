import { QueryClient } from '@tanstack/react-query'

type QueryClientOptions = { retryDelay?: number }

export function createQueryClient({ retryDelay = 1000 }: QueryClientOptions = {}) {
  return new QueryClient({
    defaultOptions: {
      queries: { retry: 1, retryDelay, networkMode: 'always' },
      mutations: { networkMode: 'always' },
    },
  })
}
