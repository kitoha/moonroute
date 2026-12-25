import { render } from '@testing-library/react'
import { createMemoryRouter, type InitialEntry, RouterProvider } from 'react-router'
import { AppProviders } from '../components/AppProviders'
import { createQueryClient } from '../lib/queryClient'
import { routes } from '../routes'

export function renderApp(initialEntry: InitialEntry) {
  const queryClient = createQueryClient({ retryDelay: 0 })
  const router = createMemoryRouter(routes, { initialEntries: [initialEntry] })
  render(
    <AppProviders queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>,
  )
  return router
}
