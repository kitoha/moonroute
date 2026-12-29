import { expect, test, vi } from 'vitest'
import { meetingWith } from '../test/fixtures'
import { forgetMeeting, readRecentMeetings, rememberMeeting } from './recentMeetings'

const future = '2999-01-01T00:00:00Z'

function remember(code: string, expiresAt = future) {
  rememberMeeting(meetingWith({ code, expiresAt }))
}

function recentCodes() {
  return readRecentMeetings().map(({ code }) => code)
}

test('puts the meeting opened last first and lists it once', () => {
  remember('a')
  remember('b')
  remember('a')
  expect(recentCodes()).toEqual(['a', 'b'])
})

test('keeps only five meetings', () => {
  for (const code of ['a', 'b', 'c', 'd', 'e', 'f']) {
    remember(code)
  }
  expect(recentCodes()).toEqual(['f', 'e', 'd', 'c', 'b'])
})

test('hides a meeting whose link has closed', () => {
  remember('closed', '2020-01-01T00:00:00Z')
  remember('open')
  expect(recentCodes()).toEqual(['open'])
})

test('stores nothing about the participants', () => {
  remember('a')
  expect(Object.keys(readRecentMeetings()[0] ?? {}).sort()).toEqual([
    'code',
    'expiresAt',
    'meetDate',
    'placeName',
    'title',
  ])
})

test('forgets a meeting', () => {
  remember('a')
  forgetMeeting('a')
  expect(recentCodes()).toEqual([])
})

test.each(['not json', '3', '[{"code":1}]'])('ignores a broken stored value %s', (stored) => {
  localStorage.setItem('moonroute-recent-meetings', stored)
  expect(recentCodes()).toEqual([])
})

test('goes on without a list when storage is blocked', () => {
  const blocked = () => {
    throw new DOMException('blocked', 'SecurityError')
  }
  vi.stubGlobal('localStorage', { getItem: blocked, setItem: blocked, clear: () => {} })
  remember('a')
  expect(recentCodes()).toEqual([])
})
