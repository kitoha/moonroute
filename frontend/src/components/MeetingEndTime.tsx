import type { Meeting } from '../api/meetings'
import { clockOnMeetingDay, isPastMeeting } from '../lib/koreanTime'
import { type MeetingSummary, summarizeMeeting } from '../lib/meetingSummary'
import { MoonIcon } from './icons'

export function MeetingEndTime({ meeting }: { meeting: Meeting }) {
  const summary = summarizeMeeting(meeting)

  return (
    <section aria-live="polite" className="flex flex-col items-center px-6 pt-10 pb-9 text-center">
      <MoonIcon className="size-10 text-moon" />
      {isPastMeeting(meeting.meetDate) && (
        <p className="mt-4 rounded-full bg-surface-strong px-3.5 py-1.5 font-semibold text-ink-soft text-sm">
          지난 모임이에요
        </p>
      )}
      {summary.kind === 'NONE_CALCULATED' || summary.kind === 'ALL_WALKING' ? (
        <NoEndTime summary={summary} isEmpty={meeting.participants.length === 0} />
      ) : (
        <>
          <EndTimeHeading summary={summary} meetDate={meeting.meetDate} />
          <SummaryNotes summary={summary} />
        </>
      )}
    </section>
  )
}

type SummaryWithoutEndTime = Extract<MeetingSummary, { kind: 'NONE_CALCULATED' | 'ALL_WALKING' }>
type CalculatedSummary = Exclude<MeetingSummary, SummaryWithoutEndTime>

type NoEndTimeProps = { summary: SummaryWithoutEndTime; isEmpty: boolean }

function NoEndTime({ summary, isEmpty }: NoEndTimeProps) {
  const isWalking = summary.kind === 'ALL_WALKING'
  return (
    <>
      <h1 className="mt-5 text-balance font-semibold text-[28px] leading-tight tracking-[-0.5px]">
        {isWalking
          ? walkingSentence(summary.participantCount)
          : '아직 계산할 수 있는 막차가 없어요'}
      </h1>
      {isWalking && (
        <p className="mt-3 text-[15px] text-ink-muted">막차 시각에 맞추지 않아도 돼요.</p>
      )}
      {isEmpty && (
        <p className="mt-3 text-[15px] text-ink-muted">집을 입력하면 막차 시각을 계산해요.</p>
      )}
    </>
  )
}

function walkingSentence(participantCount: number) {
  return participantCount === 1
    ? '집까지 걸어서 갈 수 있어요'
    : `입력한 ${participantCount}명 모두 걸어서 갈 수 있어요`
}

function EndTimeHeading({ summary, meetDate }: { summary: CalculatedSummary; meetDate: string }) {
  const { dayLabel, clock } = clockOnMeetingDay(summary.endAt, meetDate)
  return (
    <h1 className="mt-3 flex flex-col items-center">
      {dayLabel && <span className="font-semibold text-[21px] text-ink-muted">{dayLabel} </span>}
      <span className="font-semibold text-[clamp(5rem,24.6vw,6rem)] leading-none tracking-[-3.5px]">
        {clock}
      </span>
      <span className="mt-3 text-balance text-[19px] leading-snug">
        {sentenceAfterClock(summary)}
      </span>
    </h1>
  )
}

function sentenceAfterClock(summary: CalculatedSummary) {
  const riders = summary.walkerNicknames.length > 0 ? '막차가 필요한 ' : ''
  switch (summary.kind) {
    case 'ALL_DONE':
      return summary.riderCount === 1
        ? '에 일어나야 막차를 탈 수 있어요'
        : `에 일어나야 ${riders || '입력한 '}${summary.riderCount}명 모두 막차를 탈 수 있어요`
    case 'ALL_CALCULATED_WITH_PARTIAL':
      return '에는 일어나야 해요'
    case 'SOME_CALCULATED':
      return (
        <>
          <span className="sr-only"> · </span>
          {riders}
          {summary.riderCount}명 중 {summary.calculatedCount}명 기준이에요
        </>
      )
  }
}

function SummaryNotes({ summary }: { summary: CalculatedSummary }) {
  const notes = summary.kind === 'ALL_DONE' ? [] : [...summary.partialNotes]
  if (summary.kind === 'SOME_CALCULATED') {
    notes.unshift(`${summary.excludedNicknames.join(', ')} 님은 막차를 계산하지 못해 빠졌어요.`)
  }
  if (summary.walkerNicknames.length > 0) {
    notes.push(`${summary.walkerNicknames.join(', ')} 님은 걸어서 갈 수 있어서 빼고 계산했어요.`)
  }
  return notes.length > 0 ? (
    <ul className="mt-5 flex flex-col gap-2 self-stretch rounded-field bg-surface px-4 py-3.5 text-left text-ink-soft text-sm leading-normal">
      {notes.map((note) => (
        <li key={note}>{note}</li>
      ))}
    </ul>
  ) : null
}
