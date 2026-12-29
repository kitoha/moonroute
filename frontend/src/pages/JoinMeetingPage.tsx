import { useMutation, useQueryClient } from '@tanstack/react-query'
import { type SubmitEvent, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { ApiError, isTooManyRequests } from '../api/client'
import { addParticipant, type Meeting, type NewParticipant } from '../api/meetings'
import type { Place } from '../api/places'
import { Avatar } from '../components/Avatar'
import { primaryButton } from '../components/buttonStyles'
import { TextField } from '../components/FormField'
import { LockIcon, MoonIcon } from '../components/icons'
import { LoadingScreen } from '../components/LoadingScreen'
import { MeetingLoadFailure } from '../components/MeetingLoadFailure'
import { PlaceCombobox } from '../components/PlaceCombobox'
import { tooManyRequestsMessage } from '../lib/failureMessages'
import { forgetJoinDraft, keepJoinDraft, readJoinDraft } from '../lib/joinDraft'
import { formatLongDate } from '../lib/koreanTime'
import { saveParticipantAccess } from '../lib/meetingAccess'
import { isTossScreen } from '../lib/platform'
import { viewsWithoutHomeState } from '../lib/resultEntry'
import { isMeetingGone, meetingQueryKey, useMeeting } from '../lib/useMeeting'
import { useMeetingCode } from '../lib/useMeetingCode'
import { usePageTitle } from '../lib/usePageTitle'

const maximumNicknameLength = 20
const visibleAvatarCount = 3
const privacyLink = 'mt-1 inline-flex min-h-11 items-center px-1 text-[13px] text-accent'

async function joinMeeting(code: string, newParticipant: NewParticipant) {
  const { participantId, editToken } = await addParticipant(code, newParticipant)
  saveParticipantAccess(code, { id: participantId, editToken })
  forgetJoinDraft(code)
}

export function JoinMeetingPage() {
  const code = useMeetingCode()
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const meeting = useMeeting(code)

  const joining = useMutation({
    mutationFn: (newParticipant: NewParticipant) => joinMeeting(code, newParticipant),
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: meetingQueryKey(code) })
      await navigate(`/m/${code}`, { replace: true, viewTransition: true })
    },
  })

  const goneError = [joining.error, meeting.error].find(isMeetingGone)
  if (goneError || (meeting.isError && !meeting.data)) {
    return (
      <MeetingLoadFailure
        error={goneError ?? meeting.error}
        isRetrying={meeting.isFetching}
        onRetry={() => meeting.refetch()}
      />
    )
  }
  if (!meeting.data) {
    return <LoadingScreen />
  }
  return (
    <JoinMeeting
      meeting={meeting.data}
      isCalculating={joining.isPending || joining.isSuccess}
      error={joining.error}
      onSubmit={joining.mutate}
    />
  )
}

type JoinMeetingProps = {
  meeting: Meeting
  isCalculating: boolean
  error: Error | null
  onSubmit: (newParticipant: NewParticipant) => void
}

function JoinMeeting({ meeting, isCalculating, error, onSubmit }: JoinMeetingProps) {
  usePageTitle(`${meeting.title} 집 입력`)
  const nicknameInput = useRef<HTMLInputElement>(null)
  const homeInput = useRef<HTMLInputElement>(null)
  const [draft] = useState(() => readJoinDraft(meeting.code))
  const [nickname, setNickname] = useState(draft?.nickname ?? '')
  const [home, setHome] = useState<Place | null>(draft?.home ?? null)
  const [showsErrors, setShowsErrors] = useState(false)

  const nicknameError = nickname.trim() ? null : '이름을 입력해 주세요'
  const homeError = home ? null : '검색한 뒤 목록에서 골라 주세요'

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    setShowsErrors(true)
    if (isCalculating) {
      return
    }
    if (nicknameError) {
      nicknameInput.current?.focus()
    } else if (!home) {
      homeInput.current?.focus()
    } else {
      const { label, lat, lng } = home
      onSubmit({ nickname: nickname.trim(), home: { label, lat, lng } })
    }
  }

  return (
    <>
      <MeetingSummary meeting={meeting} />
      <form noValidate onSubmit={submit} className="group flex flex-1 flex-col">
        <main className="flex flex-1 flex-col gap-6 px-6 pt-7 pb-10">
          <h1 className="font-semibold text-[28px] leading-tight tracking-[-0.5px]">
            집이 어디예요?
          </h1>
          <TextField
            id="nickname"
            ref={nicknameInput}
            label="이름"
            placeholder="모임에서 부르는 이름"
            maxLength={maximumNicknameLength}
            value={nickname}
            onChange={(event) => setNickname(event.target.value)}
            disabled={isCalculating}
            error={showsErrors ? nicknameError : null}
          />
          <PlaceCombobox
            label="집 근처 역이나 버스 정류장"
            placeholder="예: 잠실역, 평창동"
            inputRef={homeInput}
            selectedPlace={home}
            onSelect={setHome}
            disabled={isCalculating}
            error={showsErrors ? homeError : null}
          />
          <div>
            <p className="flex items-start gap-2.5 rounded-field bg-accent-deep px-4 py-3.5 text-ink-soft text-sm leading-normal">
              <LockIcon className="mt-px size-4.5 flex-none text-accent" />집 좌표는 막차 계산에만
              쓰고 저장하지 않아요. 링크가 있는 사람은 닉네임, 역·정류장 이름, 막차 경로와 시각을 볼
              수 있어요.
            </p>
            {isTossScreen() ? (
              <Link
                to="/privacy"
                viewTransition
                onClick={() => keepJoinDraft(meeting.code, { nickname, home })}
                className={privacyLink}
              >
                개인정보 처리방침
              </Link>
            ) : (
              <a href="/privacy" target="_blank" rel="noreferrer" className={privacyLink}>
                개인정보 처리방침 (새 창)
              </a>
            )}
          </div>
        </main>

        <div className="sticky bottom-0 group-has-[[role=combobox][aria-expanded=true]]:static flex flex-col border-surface border-t bg-section px-6 pt-4 pb-[max(0.75rem,env(safe-area-inset-bottom))]">
          {error && (
            <p role="alert" className="mb-3 text-center text-sm text-warning">
              {joinFailureMessage(error)}
            </p>
          )}
          <button type="submit" disabled={isCalculating} className={primaryButton}>
            {isCalculating ? '막차 계산 중' : '내 막차 계산하기'}
          </button>
          <p role="status" className="sr-only">
            {isCalculating ? '막차 계산 중이에요' : null}
          </p>
          <Link
            to={`/m/${meeting.code}`}
            state={viewsWithoutHomeState}
            viewTransition
            className="flex min-h-11 items-center self-center px-4 pt-1 text-[15px] text-accent"
          >
            입력 없이 결과 보기
          </Link>
        </div>
      </form>
    </>
  )
}

function MeetingSummary({ meeting }: { meeting: Meeting }) {
  const { title, meetDate, placeName, participants, participantCount } = meeting
  return (
    <header className="flex flex-col gap-2.5 bg-section px-6 py-5">
      {!isTossScreen() && (
        <p className="flex items-center gap-1.5 font-semibold text-[13px] text-ink-muted">
          <MoonIcon className="size-3.5" />
          moonroute
        </p>
      )}
      <div>
        <p className="font-semibold text-[22px] tracking-[-0.3px]">{title}</p>
        <p className="mt-1 text-ink-muted text-sm">
          {formatLongDate(meetDate)} · {placeName}
        </p>
      </div>
      <div className="flex items-center gap-2 pt-1">
        {participants.length > 0 && (
          <div className="flex -space-x-2">
            {participants.slice(0, visibleAvatarCount).map(({ id, nickname }) => (
              <Avatar
                key={id}
                nickname={nickname}
                className="size-6.5 border-2 border-section bg-avatar text-[11px]"
              />
            ))}
          </div>
        )}
        <p className="text-ink-soft text-sm">
          {participantCount > 0
            ? `${participantCount}명이 입력했어요`
            : '아직 입력한 사람이 없어요'}
        </p>
      </div>
    </header>
  )
}

function joinFailureMessage(error: Error) {
  if (isTooManyRequests(error)) {
    return tooManyRequestsMessage
  }
  if (error instanceof ApiError && error.status === 409) {
    return '30명이 모두 차서 더 입력할 수 없어요.'
  }
  if (error instanceof ApiError && error.status === 400) {
    return '입력한 내용을 다시 확인해 주세요.'
  }
  if (error instanceof ApiError && error.status === 503) {
    return '지금 막차 계산이 몰려 있어요. 잠시 뒤에 다시 시도해 주세요.'
  }
  return '막차를 계산하지 못했어요. 인터넷 연결을 확인하고 다시 시도해 주세요.'
}
