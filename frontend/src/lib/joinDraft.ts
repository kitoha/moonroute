import type { Place } from '../api/places'

type JoinDraft = { nickname: string; home: Place | null }

const draftsKeptInMemory = new Map<string, JoinDraft>()

export function readJoinDraft(key: string) {
  return draftsKeptInMemory.get(key)
}

export function keepJoinDraft(key: string, draft: JoinDraft) {
  draftsKeptInMemory.set(key, draft)
}

export function forgetJoinDraft(key: string) {
  draftsKeptInMemory.delete(key)
}
