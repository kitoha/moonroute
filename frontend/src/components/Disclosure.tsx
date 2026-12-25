import type { ReactNode } from 'react'
import { ChevronDownIcon } from './icons'

type DisclosureProps = { summary: ReactNode; children: ReactNode }

export function Disclosure({ summary, children }: DisclosureProps) {
  return (
    <details className="group text-[13px] text-ink-muted">
      <summary className="flex min-h-11 list-none items-center gap-1 text-ink-soft [&::-webkit-details-marker]:hidden">
        <span>{summary}</span>
        <ChevronDownIcon className="size-4 flex-none transition-transform duration-200 group-open:rotate-180 motion-reduce:transition-none" />
      </summary>
      <div className="pb-2">{children}</div>
    </details>
  )
}
