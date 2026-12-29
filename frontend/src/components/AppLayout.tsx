import { Outlet, ScrollRestoration } from 'react-router'
import { isTossScreen } from '../lib/platform'
import { TossTopBarPreview } from './TossTopBarPreview'

export function AppLayout() {
  const previewsTossTopBar = import.meta.env.DEV && isTossScreen()

  return (
    <div className="mx-auto flex min-h-dvh max-w-md flex-col pt-[env(safe-area-inset-top)] motion-safe:animate-rise">
      {previewsTossTopBar && <TossTopBarPreview />}
      <Outlet />
      <ScrollRestoration />
    </div>
  )
}
