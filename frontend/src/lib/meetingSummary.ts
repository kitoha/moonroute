import type { Meeting, Participant } from '../api/meetings'
import { finalStopName, formatDistance } from './routeText'

type EndTime = {
  endAt: string
  riderCount: number
  walkerNicknames: string[]
}

export type MeetingSummary =
  | { kind: 'NONE_CALCULATED' }
  | { kind: 'ALL_WALKING'; participantCount: number }
  | ({ kind: 'ALL_DONE' } & EndTime)
  | ({ kind: 'ALL_CALCULATED_WITH_PARTIAL'; partialNotes: string[] } & EndTime)
  | ({
      kind: 'SOME_CALCULATED'
      calculatedCount: number
      excludedNicknames: string[]
      partialNotes: string[]
    } & EndTime)

export function isCalculated({ status }: Participant) {
  return status === 'DONE' || status === 'PARTIAL'
}

function isWalking({ status }: Participant) {
  return status === 'WALKABLE'
}

export function summarizeMeeting({ endAt, participants }: Meeting): MeetingSummary {
  const walkers = participants.filter(isWalking)
  const riders = participants.filter((participant) => !isWalking(participant))
  if (walkers.length > 0 && riders.length === 0) {
    return { kind: 'ALL_WALKING', participantCount: walkers.length }
  }
  const calculated = riders.filter(isCalculated)
  if (!endAt || calculated.length === 0) {
    return { kind: 'NONE_CALCULATED' }
  }
  const endTime = {
    endAt,
    riderCount: riders.length,
    walkerNicknames: walkers.map(({ nickname }) => nickname),
  }
  const partialNotes = riders.filter(({ status }) => status === 'PARTIAL').map(partialNote)
  if (calculated.length < riders.length) {
    return {
      kind: 'SOME_CALCULATED',
      ...endTime,
      calculatedCount: calculated.length,
      excludedNicknames: riders
        .filter((participant) => !isCalculated(participant))
        .map(({ nickname }) => nickname),
      partialNotes,
    }
  }
  if (partialNotes.length > 0) {
    return { kind: 'ALL_CALCULATED_WITH_PARTIAL', ...endTime, partialNotes }
  }
  return { kind: 'ALL_DONE', ...endTime }
}

function partialNote({ nickname, route }: Participant) {
  const stop = finalStopName(route?.legs ?? []) ?? '집 근처 역'
  const remainingMeters = route?.remainingMeters ?? null
  const rest =
    remainingMeters === null ? '남은 길은' : `집까지 ${formatDistance(remainingMeters)}는`
  return `${nickname} 님은 ${stop}까지만 갈 수 있어요. ${rest} 버스나 택시를 확인하세요.`
}
