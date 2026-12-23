import { QueryClient } from '@tanstack/react-query'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { expect, test, vi } from 'vitest'
import { AppProviders } from './components/AppProviders'
import { routes } from './routes'

function renderAt(path: string) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const router = createMemoryRouter(routes, { initialEntries: [path] })
  render(
    <AppProviders queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>,
  )
}

function stubHealthResponse(status: number) {
  vi.stubGlobal(
    'fetch',
    vi.fn(async () => Response.json({ status: status === 200 ? 'UP' : 'DOWN' }, { status })),
  )
}

test('shows that the backend is connected', async () => {
  stubHealthResponse(200)
  renderAt('/')
  expect(await screen.findByText('서버에 연결됐어요')).toBeInTheDocument()
})

test('shows that the backend is unreachable', async () => {
  stubHealthResponse(503)
  renderAt('/')
  expect(await screen.findByText('서버에 연결하지 못했어요')).toBeInTheDocument()
})

test('returns home from an unknown address', async () => {
  stubHealthResponse(200)
  renderAt('/unknown')
  await userEvent.click(screen.getByRole('link', { name: '처음으로' }))
  expect(await screen.findByRole('heading', { name: '막차 계산기' })).toBeInTheDocument()
})
