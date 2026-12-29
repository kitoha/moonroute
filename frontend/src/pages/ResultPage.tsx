import { AnimatePresence } from 'motion/react'
import * as m from 'motion/react-m'
import { type ReactNode, useRef, useState } from 'react'
import { Link, Navigate, useLocation } from 'react-router'
import type { Meeting, Participant } from '../api/meetings'
import { outlineButton, primaryButton, smallButton } from '../components/buttonStyles'
import { HowItWorksLink } from '../components/HowItWorksLink'
import { CopyIcon, ShareIcon } from '../components/icons'
import { LinkFeedback } from '../components/LinkFeedback'
import { LoadingScreen } from '../components/LoadingScreen'
import { ManageMeetingLink } from '../components/ManageMeetingLink'
import { MeetingClock } from '../components/MeetingClock'
import { MeetingEndTime } from '../components/MeetingEndTime'
import { MeetingLoadFailure } from '../components/MeetingLoadFailure'
import { ParticipantRow } from '../components/ParticipantRow'
import { RefreshButton } from '../components/RefreshButton'
import { RemovalDialog } from '../components/RemovalDialog'
import { RouteLegs } from '../components/RouteLegs'
import { formatLongDate } from '../lib/koreanTime'
import { findRemovalToken, readMeetingAccess } from '../lib/meetingAccess'
import { isCalculated } from '../lib/meetingSummary'
import { choseToViewWithoutHome } from '../lib/resultEntry'
import { isMeetingGone, useMeeting } from '../lib/useMeeting'
import { useMeetingCode } from '../lib/useMeetingCode'
import { useMeetingLink } from '../lib/useMeetingLink'
import { usePageTitle } from '../lib/usePageTitle'
import { useParticipantRemoval } from '../lib/useParticipantRemoval'
import { useRecentMeetingRecord } from '../lib/useRecentMeetingRecord'

export function ResultPage() {
  const code = useMeetingCode()
  return <ResultEntry key={code} code={code} />
}

function ResultEntry({ code }: { code: string }) {
  const { state } = useLocation()
  const [hasEnteredHome] = useState(() => readMeetingAccess(code).participants.length > 0)

  return hasEnteredHome || choseToViewWithoutHome(state) ? (
    <LoadedResult code={code} />
  ) : (
    <Navigate to={`/m/${code}/join`} replace />
  )
}

function LoadedResult({ code }: { code: string }) {
  const meeting = useMeeting(code, { refreshes: true })

  if (meeting.data && !isMeetingGone(meeting.error)) {
    return (
      <Result
        meeting={meeting.data}
        isOutdated={meeting.isError}
        refreshButton={
          <RefreshButton
            updatedAt={meeting.dataUpdatedAt}
            isRefreshing={meeting.isFetching}
            onRefresh={() => meeting.refetch({ cancelRefetch: false })}
          />
        }
      />
    )
  }
  if (meeting.isError) {
    return (
      <MeetingLoadFailure
        error={meeting.error}
        isRetrying={meeting.isFetching}
        onRetry={() => meeting.refetch()}
      />
    )
  }
  return <LoadingScreen />
}

type ResultProps = { meeting: Meeting; isOutdated: boolean; refreshButton: ReactNode }

function Result({ meeting, isOutdated, refreshButton }: ResultProps) {
  usePageTitle(meeting.title)
  useRecentMeetingRecord(meeting)
  const { code, title, placeName, meetDate, endAt, participants, participantCount } = meeting
  const listHeading = useRef<HTMLHeadingElement>(null)
  const removal = useParticipantRemoval(code, () => listHeading.current?.focus())

  const access = readMeetingAccess(code)
  const enteredHere = participants.filter(({ id }) =>
    access.participants.some((entry) => entry.id === id),
  )
  const onlyEntry = enteredHere.length === 1 ? enteredHere[0] : undefined
  const comparesDeadlines = participants.filter(isCalculated).length > 1
  const candidateToken = removal.candidate && findRemovalToken(access, removal.candidate.id)

  function editPathOf({ id }: Participant) {
    return `/m/${code}/participants/${id}/edit`
  }

  function ownerLabelFor(participant: Participant) {
    if (!enteredHere.includes(participant)) {
      return null
    }
    return onlyEntry ? '나' : '내가 입력'
  }

  return (
    <>
      <header className="flex min-h-13 items-center justify-between gap-3 border-surface border-b px-5 py-2">
        <div className="min-w-0">
          <p className="font-semibold text-[15px]">{title}</p>
          <p className="text-ink-muted text-xs">
            {formatLongDate(meetDate)} · {placeName}
          </p>
        </div>
        {refreshButton}
      </header>

      <main className="flex flex-1 flex-col pb-[max(2rem,env(safe-area-inset-bottom))]">
        <p
          role="status"
          className={isOutdated ? 'px-6 pt-4 text-center text-sm text-warning' : 'sr-only'}
        >
          {isOutdated ? '최신 결과를 불러오지 못했어요. 새로고침을 눌러 다시 시도해 주세요.' : null}
        </p>
        <MeetingEndTime meeting={meeting} />
        {onlyEntry?.deadlineAt && onlyEntry.route && (
          <OwnLastTrain
            nickname={onlyEntry.nickname}
            deadlineAt={onlyEntry.deadlineAt}
            route={onlyEntry.route}
            meetDate={meetDate}
            editPath={editPathOf(onlyEntry)}
          />
        )}

        {participants.length > 0 && (
          <section aria-labelledby="participants-title" className="px-4 pt-8">
            <div className="flex items-center justify-between gap-3 px-2">
              <div>
                <h2
                  id="participants-title"
                  ref={listHeading}
                  tabIndex={-1}
                  className="font-semibold text-[21px]"
                >
                  참석자 막차
                </h2>
                <p className="text-ink-muted text-sm">{participantCount}명이 입력했어요</p>
              </div>
              <Link
                to={`/m/${code}/join`}
                viewTransition
                aria-label="참석자 추가"
                className={`${smallButton} flex-none`}
              >
                + 추가
              </Link>
            </div>
            <ul className="mt-3 divide-y divide-surface-strong overflow-hidden rounded-card bg-surface">
              <AnimatePresence initial={false}>
                {participants.map((participant) => (
                  <m.li
                    key={participant.id}
                    initial={{ opacity: 0, y: 8 }}
                    animate={{ opacity: 1, y: 0 }}
                    exit={{ opacity: 0 }}
                  >
                    <ParticipantRow
                      participant={participant}
                      meetDate={meetDate}
                      leavesFirst={comparesDeadlines && participant.deadlineAt === endAt}
                      ownerLabel={ownerLabelFor(participant)}
                      showsRoute={participant !== onlyEntry}
                      editPath={enteredHere.includes(participant) ? editPathOf(participant) : null}
                      onRemove={
                        findRemovalToken(access, participant.id)
                          ? () => removal.request(participant)
                          : null
                      }
                    />
                  </m.li>
                ))}
              </AnimatePresence>
            </ul>
          </section>
        )}

        <p className="px-6 pt-6 text-ink-faint text-xs leading-relaxed">
          막차 시각은 참고용이에요. 출발 전에 지도 앱에서 한 번 더 확인하세요.
        </p>
        <HowItWorksLink className="self-start px-6 text-[13px]" />
        <ResultActions
          code={code}
          title={title}
          hasOwnEntry={enteredHere.length > 0}
          isHost={access.ownerToken !== undefined}
        />
      </main>

      <RemovalDialog
        isRequested={removal.candidate !== null}
        title={`${removal.candidate?.nickname} 님을 삭제할까요?`}
        description="종료 시각에서 바로 빠져요. 되돌리려면 집을 다시 입력해야 해요."
        isRemoving={removal.isRemoving}
        failureMessage={removal.failureMessage}
        onConfirm={() => candidateToken && removal.confirm(candidateToken)}
        onClose={removal.cancel}
      />
    </>
  )
}

type OwnLastTrainProps = {
  nickname: string
  deadlineAt: string
  route: NonNullable<Participant['route']>
  meetDate: string
  editPath: string
}

function OwnLastTrain({ nickname, deadlineAt, route, meetDate, editPath }: OwnLastTrainProps) {
  return (
    <section
      aria-label="내 막차"
      className="mx-4 flex flex-col gap-3 rounded-card bg-accent-deep p-5"
    >
      <div className="flex items-center justify-between gap-3">
        <h2 className="min-w-0 font-semibold text-accent-pale text-sm">내 막차 · {nickname}</h2>
        <MeetingClock instant={deadlineAt} meetDate={meetDate} className="text-[22px]" />
      </div>
      <RouteLegs legs={route.legs} meetDate={meetDate} />
      <p className="text-[13px] text-ink-muted leading-normal">
        걷는 시간과 여유 시간을 빼고 계산한 출발 시각이에요.
      </p>
      <Link
        to={editPath}
        viewTransition
        className="-my-2 flex min-h-11 items-center self-start text-[13px] text-accent-pale"
      >
        집이나 이름 바꾸기 ›
      </Link>
    </section>
  )
}

type ResultActionsProps = { code: string; title: string; hasOwnEntry: boolean; isHost: boolean }

function ResultActions({ code, title, hasOwnEntry, isHost }: ResultActionsProps) {
  const link = useMeetingLink(code, title)

  return (
    <div className="mt-auto flex flex-col gap-2.5 px-6 pt-8">
      <LinkFeedback feedback={link.feedback} />
      {link.canShare ? (
        <>
          <button type="button" onClick={link.share} className={primaryButton}>
            <ShareIcon className="size-5" />
            링크 공유하기
          </button>
          <button type="button" onClick={link.copy} className={`${smallButton} self-center`}>
            <CopyIcon className="size-4" />
            링크 복사
          </button>
        </>
      ) : (
        <button type="button" onClick={link.copy} className={primaryButton}>
          <CopyIcon className="size-5" />
          링크 복사
        </button>
      )}
      {!hasOwnEntry && (
        <Link to={`/m/${code}/join`} viewTransition className={outlineButton}>
          집 입력하기
        </Link>
      )}
      {isHost && <ManageMeetingLink code={code} />}
    </div>
  )
}
