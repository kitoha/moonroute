import type { Meeting } from '../api/meetings'

export type RecentMeeting = Pick<Meeting, 'code' | 'title' | 'placeName' | 'meetDate' | 'expiresAt'>

const storageKey = 'moonroute-recent-meetings'
const maximumRecentMeetings = 5

export function readRecentMeetings(now = Date.now()): RecentMeeting[] {
  return readStoredMeetings().filter(({ expiresAt }) => Date.parse(expiresAt) > now)
}

export function rememberMeeting({ code, title, placeName, meetDate, expiresAt }: RecentMeeting) {
  const others = readRecentMeetings().filter((meeting) => meeting.code !== code)
  writeMeetings([{ code, title, placeName, meetDate, expiresAt }, ...others])
}

export function forgetMeeting(code: string) {
  writeMeetings(readRecentMeetings().filter((meeting) => meeting.code !== code))
}

function writeMeetings(meetings: RecentMeeting[]) {
  try {
    localStorage.setItem(storageKey, JSON.stringify(meetings.slice(0, maximumRecentMeetings)))
  } catch {
    return
  }
}

function readStoredMeetings(): RecentMeeting[] {
  try {
    const stored: unknown = JSON.parse(localStorage.getItem(storageKey) ?? '[]')
    return Array.isArray(stored) ? stored.filter(isRecentMeeting) : []
  } catch {
    return []
  }
}

function isRecentMeeting(value: unknown): value is RecentMeeting {
  if (typeof value !== 'object' || value === null) {
    return false
  }
  const fields = value as Record<string, unknown>
  return ['code', 'title', 'placeName', 'meetDate', 'expiresAt'].every(
    (name) => typeof fields[name] === 'string',
  )
}
