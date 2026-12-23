import type { Meeting, Participant } from '../api/meetings'
import { finalStopName, formatDistance } from './routeText'

export type MeetingSummary =
  | { kind: 'NONE_CALCULATED' }
  | { kind: 'ALL_DONE'; endAt: string; participantCount: number }
  | { kind: 'ALL_CALCULATED_WITH_PARTIAL'; endAt: string; partialNotes: string[] }
  | {
      kind: 'SOME_CALCULATED'
      endAt: string
      participantCount: number
      calculatedCount: number
      excludedNicknames: string[]
      partialNotes: string[]
    }

export function isCalculated({ status }: Participant) {
  return status === 'DONE' || status === 'PARTIAL'
}

export function summarizeMeeting({ endAt, participants }: Meeting): MeetingSummary {
  const calculated = participants.filter(isCalculated)
  if (!endAt || calculated.length === 0) {
    return { kind: 'NONE_CALCULATED' }
  }
  const partialNotes = participants.filter(({ status }) => status === 'PARTIAL').map(partialNote)
  if (calculated.length < participants.length) {
    return {
      kind: 'SOME_CALCULATED',
      endAt,
      participantCount: participants.length,
      calculatedCount: calculated.length,
      excludedNicknames: participants
        .filter((participant) => !isCalculated(participant))
        .map(({ nickname }) => nickname),
      partialNotes,
    }
  }
  if (partialNotes.length > 0) {
    return { kind: 'ALL_CALCULATED_WITH_PARTIAL', endAt, partialNotes }
  }
  return { kind: 'ALL_DONE', endAt, participantCount: participants.length }
}

function partialNote({ nickname, route }: Participant) {
  const stop = finalStopName(route?.legs ?? []) ?? '집 근처 역'
  const remainingMeters = route?.remainingMeters ?? null
  const rest =
    remainingMeters === null ? '남은 길은' : `집까지 ${formatDistance(remainingMeters)}는`
  return `${nickname} 님은 ${stop}까지만 갈 수 있어요. ${rest} 버스나 택시를 확인하세요.`
}
