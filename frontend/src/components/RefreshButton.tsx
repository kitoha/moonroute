import { useEffect, useState } from 'react'
import { RefreshIcon } from './icons'

const ageCheckIntervalMilliseconds = 10_000
const millisecondsPerMinute = 60_000

type RefreshButtonProps = { updatedAt: number; isRefreshing: boolean; onRefresh: () => void }

export function RefreshButton({ updatedAt, isRefreshing, onRefresh }: RefreshButtonProps) {
  const [now, setNow] = useState(Date.now)

  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), ageCheckIntervalMilliseconds)
    return () => clearInterval(timer)
  }, [])

  const age = describeAge(now - updatedAt)

  return (
    <button
      type="button"
      onClick={onRefresh}
      aria-label={`새로고침, ${age}`}
      className="-mr-2 flex min-h-11 flex-none items-center gap-1.5 px-2 text-[13px] text-ink-muted"
    >
      {age}
      <RefreshIcon
        className={`size-4.5 text-accent ${isRefreshing ? 'motion-safe:animate-spin' : ''}`}
      />
    </button>
  )
}

function describeAge(milliseconds: number) {
  const minutes = Math.floor(milliseconds / millisecondsPerMinute)
  if (minutes < 1) {
    return '방금 갱신'
  }
  return minutes < 60 ? `${minutes}분 전 갱신` : `${Math.floor(minutes / 60)}시간 전 갱신`
}
