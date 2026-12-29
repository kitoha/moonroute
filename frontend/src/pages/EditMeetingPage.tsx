import { useMutation, useQueryClient } from '@tanstack/react-query'
import { type SubmitEvent, useRef, useState } from 'react'
import { Link, Navigate, useNavigate } from 'react-router'
import { ApiError, isTooManyRequests } from '../api/client'
import { type Meeting, type MeetingUpdate, removeMeeting, updateMeeting } from '../api/meetings'
import type { Place } from '../api/places'
import { outlineButton, primaryButton } from '../components/buttonStyles'
import { DateField } from '../components/DateField'
import { TextField } from '../components/FormField'
import { LoadingScreen } from '../components/LoadingScreen'
import { MeetingLoadFailure } from '../components/MeetingLoadFailure'
import { PlaceCombobox } from '../components/PlaceCombobox'
import { RemovalDialog } from '../components/RemovalDialog'
import { tooManyRequestsMessage } from '../lib/failureMessages'
import { addDays, addOneYear, formatLongDate, koreanToday } from '../lib/koreanTime'
import { readMeetingAccess, removeMeetingAccess } from '../lib/meetingAccess'
import { forgetMeeting } from '../lib/recentMeetings'
import { viewsWithoutHomeState } from '../lib/resultEntry'
import { isMeetingGone, meetingQueryKey, useMeeting } from '../lib/useMeeting'
import { useMeetingCode } from '../lib/useMeetingCode'
import { usePageTitle } from '../lib/usePageTitle'

const maximumTitleLength = 50

export function EditMeetingPage() {
  const code = useMeetingCode()
  const meeting = useMeeting(code)
  const [ownerToken] = useState(() => readMeetingAccess(code).ownerToken)

  if (!ownerToken) {
    return <Navigate to={`/m/${code}`} state={viewsWithoutHomeState} replace />
  }
  if (meeting.data && !isMeetingGone(meeting.error)) {
    return <EditMeeting meeting={meeting.data} ownerToken={ownerToken} />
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

type EditMeetingProps = { meeting: Meeting; ownerToken: string }

function EditMeeting({ meeting, ownerToken }: EditMeetingProps) {
  usePageTitle('모임 수정')
  const { code } = meeting
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const titleInput = useRef<HTMLInputElement>(null)
  const placeInput = useRef<HTMLInputElement>(null)
  const [today] = useState(() => koreanToday())
  const [title, setTitle] = useState(meeting.title)
  const [place, setPlace] = useState<Place | null>(null)
  const [meetDate, setMeetDate] = useState(meeting.meetDate)
  const [showsErrors, setShowsErrors] = useState(false)
  const [isPlaceMissing, setIsPlaceMissing] = useState(false)
  const [asksToRemove, setAsksToRemove] = useState(false)

  const refreshIfRejected = async (error: Error) => {
    if (error instanceof ApiError && (error.status === 409 || isMeetingGone(error))) {
      await queryClient.invalidateQueries({ queryKey: meetingQueryKey(code) })
    }
  }
  const updating = useMutation({
    mutationFn: (update: MeetingUpdate) => updateMeeting(code, ownerToken, update),
    onSuccess: async (updated) => {
      queryClient.setQueryData(meetingQueryKey(code), updated)
      await navigate(`/m/${code}`, {
        replace: true,
        state: viewsWithoutHomeState,
        viewTransition: true,
      })
    },
    onError: refreshIfRejected,
  })
  const removal = useMutation({
    mutationFn: () => removeMeeting(code, ownerToken),
    onSuccess: async () => {
      removeMeetingAccess(code)
      forgetMeeting(code)
      await navigate('/', { replace: true, viewTransition: true })
      queryClient.removeQueries({ queryKey: meetingQueryKey(code) })
    },
    onError: refreshIfRejected,
  })

  const isSaving = updating.isPending || updating.isSuccess
  const canMove = meeting.participantCount === 0
  const isDateValid =
    meetDate === meeting.meetDate ||
    (meetDate >= addDays(today, -1) && meetDate <= addOneYear(today))
  const titleError = title.trim() ? null : '모임 이름을 입력해 주세요'

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const lacksPlace = canMove && !place && Boolean(placeInput.current?.value.trim())
    setShowsErrors(true)
    setIsPlaceMissing(lacksPlace)
    if (isSaving) {
      return
    }
    if (titleError) {
      titleInput.current?.focus()
    } else if (lacksPlace) {
      placeInput.current?.focus()
    } else if (!canMove) {
      updating.mutate({ title: title.trim() })
    } else if (isDateValid) {
      updating.mutate({
        title: title.trim(),
        meetDate,
        ...(place && { place: { name: place.name, lat: place.lat, lng: place.lng } }),
      })
    }
  }

  return (
    <>
      <form noValidate onSubmit={submit} className="flex flex-1 flex-col">
        <main className="flex flex-1 flex-col gap-7 px-6 pt-8 pb-10">
          <h1 className="font-semibold text-[28px] leading-tight tracking-[-0.5px]">모임 수정</h1>
          <TextField
            id="meeting-title"
            ref={titleInput}
            label="모임 이름"
            maxLength={maximumTitleLength}
            value={title}
            onChange={(event) => setTitle(event.target.value)}
            disabled={isSaving}
            error={showsErrors ? titleError : null}
          />
          {canMove ? (
            <>
              <PlaceCombobox
                label="모임 장소"
                placeholder={`지금: ${meeting.placeName}`}
                inputRef={placeInput}
                selectedPlace={place}
                onSelect={setPlace}
                disabled={isSaving}
                error={isPlaceMissing && !place ? '검색한 뒤 목록에서 장소를 골라 주세요' : null}
              />
              <p className="-mt-5 text-[13px] text-ink-muted">비워 두면 장소는 그대로 둬요.</p>
              <DateField
                today={today}
                value={meetDate}
                onChange={setMeetDate}
                disabled={isSaving}
                error={
                  showsErrors && !isDateValid ? '어제부터 1년 뒤까지의 날짜를 골라 주세요' : null
                }
              />
            </>
          ) : (
            <div className="rounded-field bg-surface px-4 py-3.5 text-sm leading-normal">
              <p>
                {formatLongDate(meeting.meetDate)} · {meeting.placeName}
              </p>
              <p className="mt-1 text-ink-muted">
                이미 입력한 사람이 있어 장소와 날짜는 바꿀 수 없어요. 집 좌표를 저장하지 않아 막차를
                다시 계산할 수 없기 때문이에요.
              </p>
            </div>
          )}

          <div className="mt-auto flex flex-col gap-2.5 pt-4">
            {updating.isError && (
              <p role="alert" className="text-center text-sm text-warning">
                {changeFailureMessage(updating.error, '수정하지 못했어요.')}
              </p>
            )}
            <button type="submit" disabled={isSaving} className={primaryButton}>
              {isSaving ? '저장하는 중이에요' : '저장하기'}
            </button>
            <button
              type="button"
              disabled={isSaving}
              onClick={() => {
                removal.reset()
                setAsksToRemove(true)
              }}
              className={outlineButton}
            >
              모임 삭제
            </button>
            <Link
              to={`/m/${code}`}
              state={viewsWithoutHomeState}
              viewTransition
              className="flex min-h-11 items-center self-center px-4 text-[15px] text-accent"
            >
              그만두기
            </Link>
          </div>
        </main>
      </form>
      <RemovalDialog
        isRequested={asksToRemove}
        title="모임을 삭제할까요?"
        description="모임과 모든 참석자 정보가 바로 지워지고 링크가 닫혀요. 되돌릴 수 없어요."
        isRemoving={removal.isPending}
        failureMessage={
          removal.error ? changeFailureMessage(removal.error, '삭제하지 못했어요.') : null
        }
        onConfirm={() => removal.mutate()}
        onClose={() => setAsksToRemove(false)}
      />
    </>
  )
}

function changeFailureMessage(error: Error, summary: string) {
  if (isTooManyRequests(error)) {
    return tooManyRequestsMessage
  }
  if (error instanceof ApiError && error.code === 'MEETING_HAS_PARTICIPANTS') {
    return '방금 집을 입력한 사람이 있어 장소와 날짜는 바꿀 수 없어요.'
  }
  if (error instanceof ApiError && error.status === 403) {
    return '이 모임을 바꿀 권한이 없어요.'
  }
  if (error instanceof ApiError && error.status === 400) {
    return '입력한 내용을 다시 확인해 주세요.'
  }
  return `${summary} 인터넷 연결을 확인하고 다시 시도해 주세요.`
}
