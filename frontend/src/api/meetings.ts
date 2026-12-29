import { requestJson, requestWithoutContent } from './client'

export type DayType = 'WEEKDAY' | 'SATURDAY' | 'HOLIDAY'
export type ParticipantStatus =
  'DONE' | 'PARTIAL' | 'WALKABLE' | 'UNSUPPORTED' | 'NO_ROUTE' | 'FAILED'
export type LegType = 'SUBWAY' | 'BUS'
export type RouteOptionType = 'LAST_RESORT' | 'LATER_BUS' | 'NIGHT_BUS'

export type RouteLeg = {
  type: LegType
  line: string
  from: string
  to: string
  departAt: string
  arriveAt: string
}

export type RouteOption = {
  type: RouteOptionType
  deadlineAt: string
  arriveAt: string
  legs: RouteLeg[]
}

export type Participant = {
  id: string
  nickname: string
  homeLabel: string
  status: ParticipantStatus
  deadlineAt: string | null
  arriveAt: string | null
  hasEstimate: boolean
  route: { legs: RouteLeg[]; remainingMeters: number | null } | null
  otherOptions: RouteOption[]
}

export type Meeting = {
  code: string
  title: string
  placeName: string
  meetDate: string
  dayType: DayType
  expiresAt: string
  endAt: string | null
  participantCount: number
  calculatedCount: number
  participants: Participant[]
}

export type NewMeeting = {
  title: string
  place: { name: string; lat: number; lng: number }
  meetDate: string
}

export type MeetingUpdate = Pick<NewMeeting, 'title'> & Partial<NewMeeting>

export type CreatedMeeting = { code: string; ownerToken: string }

export type NewParticipant = {
  nickname: string
  home: { label: string; lat: number; lng: number }
}

export type ParticipantUpdate = { nickname: string; home?: NewParticipant['home'] }

export type CreatedParticipant = {
  participantId: string
  editToken: string
  participant: Participant
}

export function meetingPath(code: string) {
  return `/api/meetings/${encodeURIComponent(code)}`
}

function participantPath(code: string, participantId: string) {
  return `${meetingPath(code)}/participants/${encodeURIComponent(participantId)}`
}

export function createMeeting(meeting: NewMeeting) {
  return requestJson<CreatedMeeting>('/api/meetings', { method: 'POST', body: meeting })
}

export function fetchMeeting(code: string, signal?: AbortSignal) {
  return requestJson<Meeting>(meetingPath(code), { signal })
}

export function loadTimetable(code: string) {
  return requestWithoutContent(`${meetingPath(code)}/timetable`, { method: 'POST' })
}

export function updateMeeting(code: string, ownerToken: string, update: MeetingUpdate) {
  return requestJson<Meeting>(meetingPath(code), {
    method: 'PATCH',
    headers: { 'X-Owner-Token': ownerToken },
    body: update,
  })
}

export function removeMeeting(code: string, ownerToken: string) {
  return requestWithoutContent(meetingPath(code), {
    method: 'DELETE',
    headers: { 'X-Owner-Token': ownerToken },
  })
}

export function addParticipant(code: string, participant: NewParticipant) {
  return requestJson<CreatedParticipant>(`${meetingPath(code)}/participants`, {
    method: 'POST',
    body: participant,
  })
}

export function updateParticipant(
  code: string,
  { id, editToken }: { id: string; editToken: string },
  update: ParticipantUpdate,
) {
  return requestJson<Participant>(participantPath(code, id), {
    method: 'PATCH',
    headers: { 'X-Edit-Token': editToken },
    body: update,
  })
}

export type RemovalToken = { kind: 'edit' | 'owner'; value: string }

export function removeParticipant(code: string, participantId: string, token: RemovalToken) {
  const headerName = token.kind === 'edit' ? 'X-Edit-Token' : 'X-Owner-Token'
  return requestWithoutContent(participantPath(code, participantId), {
    method: 'DELETE',
    headers: { [headerName]: token.value },
  })
}
