import { MoonIcon } from './icons'

export function LoadingScreen() {
  return (
    <main className="flex flex-1 flex-col items-center justify-center gap-4 px-6">
      <MoonIcon className="size-10 text-moon" />
      <p role="status" className="text-[15px] text-ink-muted">
        모임을 불러오는 중이에요
      </p>
    </main>
  )
}
