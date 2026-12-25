import { clockOnMeetingDay } from '../lib/koreanTime'

type MeetingClockProps = { instant: string; meetDate: string; className?: string }

export function MeetingClock({ instant, meetDate, className = '' }: MeetingClockProps) {
  const { dayLabel, clock } = clockOnMeetingDay(instant, meetDate)
  return (
    <span className={`flex flex-none flex-col items-end font-semibold leading-tight ${className}`}>
      {dayLabel && <span className="font-normal text-ink-muted text-xs">{dayLabel} </span>}
      <span>{clock}</span>
    </span>
  )
}
