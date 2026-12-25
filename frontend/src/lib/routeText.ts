import type { Participant, RouteLeg } from '../api/meetings'

const millisecondsPerMinute = 60_000

export type Trip = { arriveAt: string; durationText: string }

export function stopName({ type }: RouteLeg, name: string) {
  return type === 'SUBWAY' && !name.endsWith('역') ? `${name}역` : name
}

export function lineName({ type, line }: RouteLeg) {
  return type === 'BUS' ? `버스 ${line}` : line
}

export function finalStopName(legs: RouteLeg[]) {
  const lastLeg = legs.at(-1)
  return lastLeg ? stopName(lastLeg, lastLeg.to) : null
}

export function summarizeLines(legs: RouteLeg[]) {
  if (legs.length === 0) {
    return null
  }
  const transfers = legs.length - 1
  return `${legs.map(lineName).join(' + ')} · ${transfers === 0 ? '환승 없음' : `환승 ${transfers}번`}`
}

export function formatDuration(from: string, to: string) {
  const totalMinutes = Math.max(
    0,
    Math.round((new Date(to).getTime() - new Date(from).getTime()) / millisecondsPerMinute),
  )
  const hours = Math.floor(totalMinutes / 60)
  const minutes = totalMinutes % 60
  if (hours === 0) {
    return `${minutes}분`
  }
  return minutes === 0 ? `${hours}시간` : `${hours}시간 ${minutes}분`
}

export function formatDistance(meters: number) {
  if (meters < 1000) {
    return `${Math.round(meters)}m`
  }
  return `${Number((meters / 1000).toFixed(1))}km`
}

export function tripOf({ status, deadlineAt, arriveAt, route }: Participant): Trip | null {
  const tripEnd = status === 'PARTIAL' ? (route?.legs.at(-1)?.arriveAt ?? arriveAt) : arriveAt
  return deadlineAt && tripEnd
    ? { arriveAt: tripEnd, durationText: formatDuration(deadlineAt, tripEnd) }
    : null
}

export function mapSearchUrl(placeName: string) {
  return `https://map.kakao.com/link/search/${encodeURIComponent(placeName)}`
}
