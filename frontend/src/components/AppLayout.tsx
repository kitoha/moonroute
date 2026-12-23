import { Outlet } from 'react-router'

export function AppLayout() {
  return (
    <main className="mx-auto flex min-h-dvh max-w-md flex-col px-6 pt-[max(4rem,env(safe-area-inset-top))] pb-[max(2rem,env(safe-area-inset-bottom))] motion-safe:animate-rise">
      <Outlet />
    </main>
  )
}
