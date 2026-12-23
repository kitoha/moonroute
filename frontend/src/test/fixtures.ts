import type { Meeting } from '../api/meetings'
import type { Place } from '../api/places'

export const gangnam: Place = {
  name: '강남역',
  description: '2호선 · 신분당선',
  label: '강남역',
  lat: 37.4979,
  lng: 127.0276,
}

export const gangnamGu: Place = {
  name: '강남구청역',
  description: '7호선 · 수인분당선',
  label: '강남구청역',
  lat: 37.5172,
  lng: 127.0413,
}

export function meetingWith(overrides: Partial<Meeting> = {}): Meeting {
  return {
    code: 'k3x9q2ab',
    title: '강남역 송년회',
    placeName: '강남역',
    meetDate: '2026-12-23',
    dayType: 'WEEKDAY',
    expiresAt: '2026-12-25T15:00:00Z',
    endAt: null,
    participantCount: 0,
    calculatedCount: 0,
    participants: [],
    ...overrides,
  }
}
