import type { RouteLeg } from '../api/meetings'
import { formatMeetingClock } from '../lib/koreanTime'
import { lineName, stopName } from '../lib/routeText'

type RouteLegsProps = { legs: RouteLeg[]; meetDate: string }

export function RouteLegs({ legs, meetDate }: RouteLegsProps) {
  return (
    <ol className="flex flex-col gap-2.5">
      {legs.map((leg) => (
        <li key={leg.departAt} className="flex items-start gap-2.5 text-ink-soft text-sm">
          <span className="flex-none rounded-md bg-avatar px-1.5 py-0.5 font-semibold text-ink text-xs">
            {lineName(leg)}
          </span>
          <span>
            {stopName(leg, leg.from)} {formatMeetingClock(leg.departAt, meetDate)} →{' '}
            {stopName(leg, leg.to)} {formatMeetingClock(leg.arriveAt, meetDate)}
          </span>
        </li>
      ))}
    </ol>
  )
}
