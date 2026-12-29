import type { Participant, ParticipantStatus } from '../api/meetings'
import { formatMeetingClock } from '../lib/koreanTime'
import { finalStopName, mapSearchUrl, summarizeLines, tripOf } from '../lib/routeText'
import { Avatar } from './Avatar'
import { Disclosure } from './Disclosure'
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
  onRemove: (() => void) | null
}

export function ParticipantRow({
  participant,
  meetDate,
  leavesFirst,
  ownerLabel,
  onRemove,
}: ParticipantRowProps) {
  const { nickname, homeLabel, status, deadlineAt, hasEstimate, route, otherOptions } = participant
  const legs = route?.legs ?? []
  const trip = tripOf(participant)
  const finalStop = finalStopName(legs)
  const failureMessage = failureMessages[status]
  const isPartial = status === 'PARTIAL'

  return (
    <div className="flex gap-3 px-4 pt-3.5 pb-1.5">
      <Avatar
        nickname={nickname}
        className={`size-9 text-sm ${ownerLabel ? 'bg-primary text-on-primary' : 'bg-avatar'}`}
      />
      <div className="min-w-0 flex-1">
        <div className="flex items-start justify-between gap-3">
          <p className="min-w-0 font-semibold text-base">
            {nickname}
            {ownerLabel && (
              <span className="ml-1 font-normal text-[13px] text-ink-muted">({ownerLabel})</span>
            )}
            {leavesFirst && (
              <span className="ml-1.5 inline-block rounded-md bg-moon px-1.5 py-0.5 text-[11px] text-moon-ink leading-tight">
                가장 먼저
              </span>
            )}
          </p>
          {deadlineAt && (
            <MeetingClock instant={deadlineAt} meetDate={meetDate} className="text-lg" />
          )}
        </div>

        <p className="mt-0.5 text-[13px] text-ink-muted">
          {[homeLabel, summarizeLines(legs)].filter(Boolean).join(' · ')}
        </p>
        {trip && (
          <p className="mt-0.5 text-[13px] text-ink-muted">
            {trip.durationText} 걸려요 · {formatMeetingClock(trip.arriveAt, meetDate)}{' '}
            {isPartial ? (finalStop ?? '역') : '집'} 도착 예상
          </p>
        )}
        {isPartial && (
          <p className="mt-0.5 text-[13px] text-warning">
            {finalStop ? `${finalStop}까지만 갈 수 있어요` : '역까지만 갈 수 있어요'}
          </p>
        )}
        {hasEstimate && <p className="mt-0.5 text-[13px] text-warning">버스 포함 · 오차 있음</p>}
        {status === 'WALKABLE' && (
          <p className="mt-0.5 text-[13px] text-ink-soft">걸어서 갈 수 있어요</p>
        )}
        {failureMessage && <p className="mt-0.5 text-[13px] text-warning">{failureMessage}</p>}

        {legs.length > 0 && (
          <Disclosure summary="경로 보기">
            <RouteLegs legs={legs} meetDate={meetDate} />
          </Disclosure>
        )}
        <OtherOptions options={otherOptions} meetDate={meetDate} />

        <div className="flex items-center justify-between gap-3">
          {finalStop && (
            <a
              href={mapSearchUrl(finalStop)}
              target="_blank"
              rel="noreferrer"
              className="flex min-h-11 items-center text-[13px] text-accent"
            >
              지도에서 {finalStop} 보기
            </a>
          )}
          {onRemove && (
            <button
              type="button"
              onClick={onRemove}
              aria-label={`${nickname} 삭제`}
              className="ml-auto min-h-11 min-w-11 text-right text-[13px] text-accent"
            >
              삭제
            </button>
          )}
        </div>
      </div>
    </div>
  )
}
