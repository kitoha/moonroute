const seoulFormat = new Intl.DateTimeFormat('en-US', {
  timeZone: 'Asia/Seoul',
  hourCycle: 'h23',
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
})

const weekdayNames = ['일', '월', '화', '수', '목', '금', '토']
const millisecondsPerDay = 24 * 60 * 60 * 1000

function seoulParts(instant: Date) {
  const parts = Object.fromEntries(
    seoulFormat.formatToParts(instant).map(({ type, value }) => [type, value]),
  )
  return {
    date: `${parts.year}-${parts.month}-${parts.day}`,
    clock: `${parts.hour}:${parts.minute}`,
  }
}

function utcMidnight(date: string) {
  return new Date(`${date}T00:00:00Z`)
}

export function koreanToday(now = new Date()) {
  return seoulParts(now).date
}

const lastTrainsEndAtHour = 5
const millisecondsPerHour = 60 * 60 * 1000

export function isPastMeeting(meetDate: string, now = new Date()) {
  return koreanToday(new Date(now.getTime() - lastTrainsEndAtHour * millisecondsPerHour)) > meetDate
}

export function addDays(date: string, days: number) {
  return new Date(utcMidnight(date).getTime() + days * millisecondsPerDay)
    .toISOString()
    .slice(0, 10)
}

export function addOneYear(date: string) {
  const [year, month, day] = date.split('-').map(Number) as [number, number, number]
  const lastDayOfMonth = new Date(Date.UTC(year + 1, month, 0)).getUTCDate()
  return new Date(Date.UTC(year + 1, month - 1, Math.min(day, lastDayOfMonth)))
    .toISOString()
    .slice(0, 10)
}

export function formatLongDate(date: string) {
  const day = utcMidnight(date)
  return `${day.getUTCMonth() + 1}월 ${day.getUTCDate()}일 (${weekdayNames[day.getUTCDay()]})`
}

export function formatFullDate(date: string) {
  return `${utcMidnight(date).getUTCFullYear()}년 ${formatLongDate(date)}`
}

export function formatShortDate(date: string) {
  const day = utcMidnight(date)
  return `${day.getUTCMonth() + 1}.${day.getUTCDate()} (${weekdayNames[day.getUTCDay()]})`
}

export type MeetingClock = { dayLabel: string | null; clock: string }

export function clockOnMeetingDay(instant: string, meetDate: string): MeetingClock {
  const { date, clock } = seoulParts(new Date(instant))
  return { dayLabel: dayLabelFrom(date, meetDate), clock }
}

export function formatMeetingClock(instant: string, meetDate: string) {
  const { dayLabel, clock } = clockOnMeetingDay(instant, meetDate)
  return dayLabel ? `${dayLabel} ${clock}` : clock
}

function dayLabelFrom(date: string, meetDate: string) {
  if (date === meetDate) {
    return null
  }
  return date === addDays(meetDate, 1) ? '다음 날' : formatLongDate(date)
}
