import type { RemovalToken } from '../api/meetings'

export type ParticipantAccess = { id: string; editToken: string }
export type MeetingAccess = { ownerToken?: string; participants: ParticipantAccess[] }

const accessKeptInMemory = new Map<string, MeetingAccess>()

function storageKey(code: string) {
  return `moonroute:${code}`
}

export function readMeetingAccess(code: string): MeetingAccess {
  return accessKeptInMemory.get(code) ?? readStoredAccess(code)
}

export function saveOwnerToken(code: string, ownerToken: string) {
  writeMeetingAccess(code, { ...readMeetingAccess(code), ownerToken })
}

export function saveParticipantAccess(code: string, participant: ParticipantAccess) {
  const access = readMeetingAccess(code)
  writeMeetingAccess(code, { ...access, participants: [...access.participants, participant] })
}

export function removeParticipantAccess(code: string, participantId: string) {
  const access = readMeetingAccess(code)
  writeMeetingAccess(code, {
    ...access,
    participants: access.participants.filter(({ id }) => id !== participantId),
  })
}

export function findParticipantAccess(
  { participants }: MeetingAccess,
  participantId: string | undefined,
) {
  return participants.find(({ id }) => id === participantId)
}

export function findRemovalToken(
  access: MeetingAccess,
  participantId: string,
): RemovalToken | null {
  const { ownerToken } = access
  const ownEntry = findParticipantAccess(access, participantId)
  if (ownEntry) {
    return { kind: 'edit', value: ownEntry.editToken }
  }
  return ownerToken ? { kind: 'owner', value: ownerToken } : null
}

export function removeMeetingAccess(code: string) {
  accessKeptInMemory.delete(code)
  try {
    localStorage.removeItem(storageKey(code))
  } catch {
    return
  }
}

function writeMeetingAccess(code: string, access: MeetingAccess) {
  try {
    localStorage.setItem(storageKey(code), JSON.stringify(access))
    accessKeptInMemory.delete(code)
  } catch {
    accessKeptInMemory.set(code, access)
  }
}

function readStoredAccess(code: string): MeetingAccess {
  try {
    return parseMeetingAccess(JSON.parse(localStorage.getItem(storageKey(code)) ?? 'null'))
  } catch {
    return { participants: [] }
  }
}

function parseMeetingAccess(value: unknown): MeetingAccess {
  if (!isRecord(value)) {
    return { participants: [] }
  }
  const participants = Array.isArray(value.participants)
    ? value.participants.filter(isParticipantAccess)
    : []
  return typeof value.ownerToken === 'string'
    ? { ownerToken: value.ownerToken, participants }
    : { participants }
}

function isParticipantAccess(value: unknown): value is ParticipantAccess {
  return isRecord(value) && typeof value.id === 'string' && typeof value.editToken === 'string'
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null
}
