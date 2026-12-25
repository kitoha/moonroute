import type { ReactNode } from 'react'

export function Topic({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="flex flex-col gap-3 text-[15px] text-ink-soft leading-relaxed">
      <h2 className="text-balance font-semibold text-[21px] text-ink leading-snug">{title}</h2>
      {children}
    </section>
  )
}
