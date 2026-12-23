import { useQuery } from '@tanstack/react-query'
import { AnimatePresence } from 'motion/react'
import * as m from 'motion/react-m'
import { fetchHealth } from '../api/health'

const statusMessages = {
  pending: '서버에 연결하는 중이에요',
  success: '서버에 연결됐어요',
  error: '서버에 연결하지 못했어요',
}

const statusColors = {
  pending: 'bg-white/40',
  success: 'bg-emerald-400',
  error: 'bg-rose-400',
}

export function BackendStatus() {
  const { status } = useQuery({
    queryKey: ['health'],
    queryFn: ({ signal }) => fetchHealth(signal),
  })

  return (
    <div role="status" className="flex h-14 items-center rounded-2xl bg-night-soft px-5">
      <AnimatePresence mode="wait" initial={false}>
        <m.p
          key={status}
          className="flex items-center gap-3 text-white/80"
          initial={{ opacity: 0, y: 6 }}
          animate={{ opacity: 1, y: 0 }}
          exit={{ opacity: 0, y: -6 }}
        >
          <span aria-hidden="true" className={`size-2.5 rounded-full ${statusColors[status]}`} />
          {statusMessages[status]}
        </m.p>
      </AnimatePresence>
    </div>
  )
}
