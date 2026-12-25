import { expect, test } from 'vitest'
import type { RouteLeg } from '../api/meetings'
import { participantWith } from '../test/fixtures'
import {
  finalStopName,
  formatDistance,
  formatDuration,
  mapSearchUrl,
  summarizeLines,
  tripOf,
} from './routeText'

const subway: RouteLeg = {
  type: 'SUBWAY',
  line: '7호선',
  from: '강남구청',
  to: '노원',
  departAt: '2026-12-23T14:20:00Z',
  arriveAt: '2026-12-23T15:00:00Z',
}
const bus: RouteLeg = { ...subway, type: 'BUS', line: '1142', from: '노원역', to: '상계주공' }

test.each([
  ['2026-12-23T14:45:00Z', '45분'],
  ['2026-12-23T16:00:00Z', '2시간'],
  ['2026-12-23T16:40:00Z', '2시간 40분'],
])('formats the duration until %s', (arriveAt, expected) => {
  expect(formatDuration('2026-12-23T14:00:00Z', arriveAt)).toBe(expected)
})

test.each([
  [800, '800m'],
  [3000, '3km'],
  [3440, '3.4km'],
])('formats %d meters', (meters, expected) => {
  expect(formatDistance(meters)).toBe(expected)
})

test('summarizes lines and transfers', () => {
  expect(summarizeLines([])).toBeNull()
  expect(summarizeLines([subway])).toBe('7호선 · 환승 없음')
  expect(summarizeLines([subway, bus])).toBe('7호선 + 버스 1142 · 환승 1번')
})

test('names the final stop without repeating the station suffix', () => {
  expect(finalStopName([subway])).toBe('노원역')
  expect(finalStopName([{ ...subway, to: '서울역' }])).toBe('서울역')
  expect(finalStopName([subway, bus])).toBe('상계주공')
  expect(finalStopName([])).toBeNull()
})

test('ends a partial trip at the last stop', () => {
  expect(tripOf(participantWith())).toEqual({
    arriveAt: '2026-12-23T15:31:00Z',
    durationText: '1시간 19분',
  })
  expect(tripOf(participantWith({ status: 'PARTIAL' }))).toEqual({
    arriveAt: '2026-12-23T15:25:00Z',
    durationText: '1시간 13분',
  })
})

test('links to a map search for the stop', () => {
  expect(mapSearchUrl('노원역')).toBe(
    `https://map.kakao.com/link/search/${encodeURIComponent('노원역')}`,
  )
})
