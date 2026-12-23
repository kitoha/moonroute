import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { createBrowserRouter } from 'react-router'
import { RouterProvider } from 'react-router/dom'
import { AppProviders } from './components/AppProviders'
import './index.css'
import { createQueryClient } from './lib/queryClient'
import { routes } from './routes'

const rootElement = document.getElementById('root')
if (!rootElement) {
  throw new Error('Root element is missing')
}

const router = createBrowserRouter(routes)
const queryClient = createQueryClient()

createRoot(rootElement).render(
  <StrictMode>
    <AppProviders queryClient={queryClient}>
      <RouterProvider router={router} />
    </AppProviders>
  </StrictMode>,
)
