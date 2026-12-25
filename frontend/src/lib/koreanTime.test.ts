import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import {
  addDays,
  addOneYear,
  clockOnMeetingDay,
  formatLongDate,
  formatMeetingClock,
  formatShortDate,
  koreanToday,
} from './koreanTime'

describe.each([
  { deviceTimeZone: 'America/Los_Angeles', offsetInDecember: 480 },
  { deviceTimeZone: 'UTC', offsetInDecember: 0 },
  { deviceTimeZone: 'Pacific/Kiritimati', offsetInDecember: -840 },
])('on a device in $deviceTimeZone', ({ deviceTimeZone, offsetInDecember }) => {
  beforeEach(() => {
    vi.stubEnv('TZ', deviceTimeZone)
  })

  afterEach(() => {
    vi.unstubAllEnvs()
  })

  test('uses the device time zone under test', () => {
    expect(new Date('2026-12-23T00:00:00Z').getTimezoneOffset()).toBe(offsetInDecember)
  })

  test('reads today in Korea', () => {
    expect(koreanToday(new Date('2026-12-23T14:59:59Z'))).toBe('2026-12-23')
    expect(koreanToday(new Date('2026-12-23T15:00:00Z'))).toBe('2026-12-24')
  })

  test('formats a time before midnight without a day label', () => {
    expect(formatMeetingClock('2026-12-23T14:12:00Z', '2026-12-23')).toBe('23:12')
  })

  test('marks a time after midnight as the next day', () => {
    expect(clockOnMeetingDay('2026-12-23T15:17:00Z', '2026-12-23')).toEqual({
      dayLabel: '다음 날',
      clock: '00:17',
    })
  })

  test('shows the date when the time is further away', () => {
    expect(formatMeetingClock('2026-12-24T15:17:00Z', '2026-12-23')).toBe('12월 25일 (금) 00:17')
  })

  test('formats dates with the Korean weekday', () => {
    expect(formatLongDate('2026-12-23')).toBe('12월 23일 (수)')
    expect(formatShortDate('2027-01-01')).toBe('1.1 (금)')
  })

  test('moves across month and year ends', () => {
    expect(addDays('2026-12-31', 1)).toBe('2027-01-01')
    expect(addDays('2026-03-01', -1)).toBe('2026-02-28')
    expect(addOneYear('2026-12-24')).toBe('2027-12-24')
    expect(addOneYear('2028-02-29')).toBe('2029-02-28')
  })
})
