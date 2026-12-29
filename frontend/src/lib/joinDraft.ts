import type { Place } from '../api/places'

type JoinDraft = { nickname: string; home: Place | null }

const draftsKeptInMemory = new Map<string, JoinDraft>()

export function readJoinDraft(code: string) {
  return draftsKeptInMemory.get(code)
}

export function keepJoinDraft(code: string, draft: JoinDraft) {
  draftsKeptInMemory.set(code, draft)
}

export function forgetJoinDraft(code: string) {
  draftsKeptInMemory.delete(code)
}
