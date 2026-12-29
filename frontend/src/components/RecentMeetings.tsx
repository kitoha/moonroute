import { useState } from 'react'
import { Link } from 'react-router'
import { formatLongDate } from '../lib/koreanTime'
import { readRecentMeetings } from '../lib/recentMeetings'
import { viewsWithoutHomeState } from '../lib/resultEntry'

export function RecentMeetings() {
  const [meetings] = useState(() => readRecentMeetings())

  if (meetings.length === 0) {
    return null
  }
  return (
    <section aria-labelledby="recent-meetings-title" className="px-4 pt-6">
      <h2 id="recent-meetings-title" className="px-2 font-semibold text-[21px]">
        최근 모임
      </h2>
      <ul className="mt-3 divide-y divide-surface-strong overflow-hidden rounded-card bg-surface">
        {meetings.map(({ code, title, placeName, meetDate }) => (
          <li key={code}>
            <Link
              to={`/m/${code}`}
              state={viewsWithoutHomeState}
              viewTransition
              className="flex min-h-16 items-center justify-between gap-3 px-4 py-3"
            >
              <span className="min-w-0">
                <span className="block font-semibold text-base">{title}</span>
                <span className="mt-0.5 block text-[13px] text-ink-muted">
                  {formatLongDate(meetDate)} · {placeName}
                </span>
              </span>
              <span aria-hidden="true" className="flex-none text-ink-faint text-xl">
                ›
              </span>
            </Link>
          </li>
        ))}
      </ul>
    </section>
  )
}
