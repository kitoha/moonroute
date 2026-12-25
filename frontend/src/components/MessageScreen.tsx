import type { ReactNode } from 'react'
import { usePageTitle } from '../lib/usePageTitle'
import { MoonIcon } from './icons'

type MessageScreenProps = { title: string; description: string; children: ReactNode }

export function MessageScreen({ title, description, children }: MessageScreenProps) {
  usePageTitle(title)

  return (
    <main className="flex flex-1 flex-col justify-center px-6 py-16">
      <div className="flex flex-col items-center text-center">
        <MoonIcon className="size-14 text-moon" />
        <h1 className="mt-5 font-semibold text-[28px] leading-tight tracking-[-0.5px]">{title}</h1>
        <p className="mt-3 text-[17px] text-ink-muted leading-normal">{description}</p>
      </div>
      <div className="mt-10 flex flex-col gap-2.5">{children}</div>
    </main>
  )
}
