import { Link } from 'react-router'
import type { Participant, ParticipantStatus } from '../api/meetings'
import { formatMeetingClock } from '../lib/koreanTime'
import { finalStopName, summarizeLines, tripOf } from '../lib/routeText'
import { Avatar } from './Avatar'
import { ChevronDownIcon } from './icons'
import { MeetingClock } from './MeetingClock'
import { OtherOptions } from './OtherOptions'
import { RouteLegs } from './RouteLegs'

const failureMessages: Partial<Record<ParticipantStatus, string>> = {
  UNSUPPORTED: '아직 지원하지 않는 지역이나 노선이에요',
  NO_ROUTE: '탈 수 있는 막차를 찾지 못했어요',
  FAILED: '막차를 계산하지 못했어요. 다시 입력해 보세요',
}

type ParticipantRowProps = {
  participant: Participant
  meetDate: string
  leavesFirst: boolean
  ownerLabel: string | null
  showsRoute: boolean
  editPath: string | null
  onRemove: (() => void) | null
}

export function ParticipantRow({
  participant,
  meetDate,
  leavesFirst,
  ownerLabel,
  showsRoute,
  editPath,
  onRemove,
}: ParticipantRowProps) {
  const { nickname, homeLabel, status, deadlineAt, hasEstimate, route, otherOptions } = participant
  const legs = route?.legs ?? []
  const trip = tripOf(participant)
  const finalStop = finalStopName(legs)
  const failureMessage = failureMessages[status]
  const isPartial = status === 'PARTIAL'

  const hasDetails = trip !== null || otherOptions.length > 0 || onRemove !== null

  const overview = (
    <>
      <Avatar
        nickname={nickname}
        className={`size-9 flex-none text-sm ${ownerLabel ? 'bg-primary text-on-primary' : 'bg-avatar'}`}
      />
      <span className="min-w-0 flex-1">
        <span className="block font-semibold text-base">
          {nickname}
          {ownerLabel && (
            <span className="ml-1 font-normal text-[13px] text-ink-muted">({ownerLabel})</span>
          )}
          {leavesFirst && (
            <span className="ml-1.5 inline-block rounded-md bg-moon px-1.5 py-0.5 text-[11px] text-moon-ink leading-tight">
              가장 먼저
            </span>
          )}
        </span>
        <span className="block truncate text-[13px] text-ink-muted">
          {[homeLabel, summarizeLines(legs)].filter(Boolean).join(' · ')}
        </span>
        {isPartial && (
          <span className="block text-[13px] text-warning">
            {finalStop ? `${finalStop}까지만 갈 수 있어요` : '역까지만 갈 수 있어요'}
          </span>
        )}
        {hasEstimate && (
          <span className="block text-[13px] text-warning">버스 포함 · 오차 있음</span>
        )}
        {status === 'WALKABLE' && (
          <span className="block text-[13px] text-ink-soft">걸어서 갈 수 있어요</span>
        )}
        {failureMessage && <span className="block text-[13px] text-warning">{failureMessage}</span>}
      </span>
      {deadlineAt && <MeetingClock instant={deadlineAt} meetDate={meetDate} className="text-lg" />}
    </>
  )

  if (!hasDetails) {
    return <div className="flex min-h-15 items-center gap-3 py-2.5 pr-11 pl-4">{overview}</div>
  }
  return (
    <details className="group/row">
      <summary className="flex min-h-15 list-none items-center gap-3 px-4 py-2.5 [&::-webkit-details-marker]:hidden">
        {overview}
        <ChevronDownIcon className="size-4 flex-none text-ink-muted transition-transform duration-200 group-open/row:rotate-180 motion-reduce:transition-none" />
      </summary>
      <div className="flex flex-col gap-2 pr-4 pb-2 pl-16">
        {trip && (
          <p className="text-[13px] text-ink-muted">
            {trip.durationText} 걸려요 · {formatMeetingClock(trip.arriveAt, meetDate)}{' '}
            {isPartial ? (finalStop ?? '역') : '집'} 도착 예상
          </p>
        )}
        {showsRoute && legs.length > 0 && <RouteLegs legs={legs} meetDate={meetDate} />}
        <OtherOptions options={otherOptions} meetDate={meetDate} />
        <div className="flex justify-end gap-2 empty:hidden">
          {editPath && (
            <Link
              to={editPath}
              viewTransition
              aria-label={`${nickname} 수정`}
              className="flex min-h-11 min-w-11 items-center justify-center text-[13px] text-accent"
            >
              수정
            </Link>
          )}
          {onRemove && (
            <button
              type="button"
              onClick={onRemove}
              aria-label={`${nickname} 삭제`}
              className="min-h-11 min-w-11 text-[13px] text-accent"
            >
              삭제
            </button>
          )}
        </div>
      </div>
    </details>
  )
}
