import { useMutation } from '@tanstack/react-query'
import { type SubmitEvent, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { ApiError, isTooManyRequests } from '../api/client'
import { createMeeting, type NewMeeting } from '../api/meetings'
import type { Place } from '../api/places'
import { primaryButton } from '../components/buttonStyles'
import { DateField } from '../components/DateField'
import { TextField } from '../components/FormField'
import { BackIcon } from '../components/icons'
import { PlaceCombobox } from '../components/PlaceCombobox'
import { dailyMeetingLimitMessage, tooManyRequestsMessage } from '../lib/failureMessages'
import { addDays, addOneYear, koreanToday } from '../lib/koreanTime'
import { saveOwnerToken } from '../lib/meetingAccess'
import { isTossScreen } from '../lib/platform'
import { usePageTitle } from '../lib/usePageTitle'

const maximumTitleLength = 50

async function createOwnedMeeting(meeting: NewMeeting) {
  const { code, ownerToken } = await createMeeting(meeting)
  saveOwnerToken(code, ownerToken)
  return code
}

export function CreateMeetingPage() {
  usePageTitle('새 모임')
  const navigate = useNavigate()
  const titleInput = useRef<HTMLInputElement>(null)
  const placeInput = useRef<HTMLInputElement>(null)
  const [today] = useState(() => koreanToday())
  const [title, setTitle] = useState('')
  const [place, setPlace] = useState<Place | null>(null)
  const [meetDate, setMeetDate] = useState(today)
  const [showsErrors, setShowsErrors] = useState(false)

  const creation = useMutation({
    mutationFn: createOwnedMeeting,
    onSuccess: (code) => navigate(`/m/${code}/share`, { replace: true, viewTransition: true }),
  })
  const isSubmitting = creation.isPending || creation.isSuccess

  const isDateValid = meetDate >= addDays(today, -1) && meetDate <= addOneYear(today)
  const titleError = title.trim() ? null : '모임 이름을 입력해 주세요'
  const placeError = place ? null : '검색한 뒤 목록에서 장소를 골라 주세요'
  const dateError = isDateValid ? null : '어제부터 1년 뒤까지의 날짜를 골라 주세요'

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    setShowsErrors(true)
    if (isSubmitting) {
      return
    }
    if (titleError) {
      titleInput.current?.focus()
    } else if (!place) {
      placeInput.current?.focus()
    } else if (isDateValid) {
      const { name, lat, lng } = place
      creation.mutate({ title: title.trim(), place: { name, lat, lng }, meetDate })
    }
  }

  return (
    <>
      {!isTossScreen() && (
        <header className="grid h-13 grid-cols-[2.75rem_1fr_2.75rem] items-center border-surface border-b px-3">
          <Link
            to="/"
            viewTransition
            aria-label="뒤로"
            className="flex size-11 items-center justify-center"
          >
            <BackIcon className="size-5.5" />
          </Link>
          <span className="text-center font-semibold text-[17px]">새 모임</span>
        </header>
      )}

      <form noValidate onSubmit={submit} className="group flex flex-1 flex-col">
        <main className="flex flex-1 flex-col gap-7 px-6 pt-8 pb-10">
          <div className="flex flex-col gap-2">
            <h1 className="font-semibold text-[28px] leading-tight tracking-[-0.5px]">
              어디서 만나요?
            </h1>
            <p className="text-[15px] text-ink-muted">장소와 날짜만 있으면 링크가 생겨요.</p>
          </div>
          <TextField
            id="meeting-title"
            ref={titleInput}
            label="모임 이름"
            placeholder="예: 강남역 송년회"
            maxLength={maximumTitleLength}
            value={title}
            onChange={(event) => setTitle(event.target.value)}
            disabled={isSubmitting}
            error={showsErrors ? titleError : null}
          />
          <PlaceCombobox
            label="모임 장소"
            placeholder="모임 근처 역이나 버스 정류장"
            inputRef={placeInput}
            selectedPlace={place}
            onSelect={setPlace}
            disabled={isSubmitting}
            error={showsErrors ? placeError : null}
          />
          <DateField
            today={today}
            value={meetDate}
            onChange={setMeetDate}
            disabled={isSubmitting}
            error={showsErrors ? dateError : null}
          />
        </main>

        <div className="sticky bottom-0 group-has-[[role=combobox][aria-expanded=true]]:static border-surface border-t bg-section px-6 pt-4 pb-[max(1.5rem,env(safe-area-inset-bottom))]">
          {creation.isError && (
            <p role="alert" className="mb-3 text-center text-sm text-warning">
              {creationFailureMessage(creation.error)}
            </p>
          )}
          <button type="submit" disabled={isSubmitting} className={`${primaryButton} w-full`}>
            {isSubmitting ? '링크를 만드는 중이에요' : '링크 만들기'}
          </button>
        </div>
      </form>
    </>
  )
}

function creationFailureMessage(error: Error) {
  if (error instanceof ApiError && error.code === 'DAILY_MEETING_LIMIT') {
    return dailyMeetingLimitMessage
  }
  if (isTooManyRequests(error)) {
    return tooManyRequestsMessage
  }
  return error instanceof ApiError && error.status === 400
    ? '입력한 내용을 다시 확인해 주세요.'
    : '모임을 만들지 못했어요. 인터넷 연결을 확인하고 다시 시도해 주세요.'
}
