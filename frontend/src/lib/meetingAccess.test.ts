import { expect, test, vi } from 'vitest'
import {
  readMeetingAccess,
  removeParticipantAccess,
  saveOwnerToken,
  saveParticipantAccess,
} from './meetingAccess'

test('stores tokens under the meeting key', () => {
  saveOwnerToken('k3x9q2ab', 'owner')
  saveParticipantAccess('k3x9q2ab', { id: 'p1', editToken: 'edit' })
  expect(JSON.parse(localStorage.getItem('moonroute:k3x9q2ab') ?? '')).toEqual({
    ownerToken: 'owner',
    participants: [{ id: 'p1', editToken: 'edit' }],
  })
})

test('removes only the given participant', () => {
  saveOwnerToken('k3x9q2ab', 'owner')
  saveParticipantAccess('k3x9q2ab', { id: 'p1', editToken: 'one' })
  saveParticipantAccess('k3x9q2ab', { id: 'p2', editToken: 'two' })
  removeParticipantAccess('k3x9q2ab', 'p1')
  expect(readMeetingAccess('k3x9q2ab')).toEqual({
    ownerToken: 'owner',
    participants: [{ id: 'p2', editToken: 'two' }],
  })
})

test.each(['not json', '3', '{"ownerToken":1,"participants":[{"id":"p1"}]}'])(
  'ignores a broken stored value %s',
  (storedValue) => {
    localStorage.setItem('moonroute:broken', storedValue)
    expect(readMeetingAccess('broken')).toEqual({ participants: [] })
  },
)

test('keeps tokens for the visit when storage is blocked', () => {
  vi.stubGlobal('localStorage', {
    getItem: () => {
      throw new DOMException('blocked', 'SecurityError')
    },
    setItem: () => {
      throw new DOMException('blocked', 'SecurityError')
    },
    clear: () => {},
  })
  expect(readMeetingAccess('blocked')).toEqual({ participants: [] })
  saveParticipantAccess('blocked', { id: 'p1', editToken: 'edit' })
  expect(readMeetingAccess('blocked')).toEqual({
    participants: [{ id: 'p1', editToken: 'edit' }],
  })
})
