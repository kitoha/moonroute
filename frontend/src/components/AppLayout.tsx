import { Outlet, ScrollRestoration } from 'react-router'

export function AppLayout() {
  return (
    <div className="mx-auto flex min-h-dvh max-w-md flex-col pt-[env(safe-area-inset-top)] motion-safe:animate-rise">
      <Outlet />
      <ScrollRestoration />
    </div>
  )
}
