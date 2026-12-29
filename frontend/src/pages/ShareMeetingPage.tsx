import { Link } from 'react-router'
import type { DayType, Meeting } from '../api/meetings'
import { outlineButton, primaryButton, smallButton } from '../components/buttonStyles'
import { ClockIcon, CloseIcon, CopyIcon, MoonIcon, ShareIcon } from '../components/icons'
import { LinkFeedback } from '../components/LinkFeedback'
import { LoadingScreen } from '../components/LoadingScreen'
import { ManageMeetingLink } from '../components/ManageMeetingLink'
import { MeetingLoadFailure } from '../components/MeetingLoadFailure'
import { formatLongDate } from '../lib/koreanTime'
import { readMeetingAccess } from '../lib/meetingAccess'
import { isTossScreen } from '../lib/platform'
import { useMeeting } from '../lib/useMeeting'
import { useMeetingCode } from '../lib/useMeetingCode'
import { useMeetingLink } from '../lib/useMeetingLink'
import { usePageTitle } from '../lib/usePageTitle'
import { useRecentMeetingRecord } from '../lib/useRecentMeetingRecord'

const timetableNames: Record<DayType, string> = {
  WEEKDAY: '평일',
  SATURDAY: '토요일',
  HOLIDAY: '휴일',
}

export function ShareMeetingPage() {
  const meeting = useMeeting(useMeetingCode())

  if (meeting.data) {
    return <ShareMeeting meeting={meeting.data} />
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

function ShareMeeting({ meeting }: { meeting: Meeting }) {
  usePageTitle('링크 공유')
  useRecentMeetingRecord(meeting)
  const link = useMeetingLink(meeting.code, meeting.title)

  return (
    <>
      {!isTossScreen() && (
        <header className="flex h-13 items-center justify-end px-3">
          <Link
            to="/"
            viewTransition
            aria-label="닫기"
            className="flex size-11 items-center justify-center"
          >
            <CloseIcon className="size-5.5" />
          </Link>
        </header>
      )}

      <main className="flex flex-1 flex-col px-6 pb-[max(2rem,env(safe-area-inset-bottom))]">
        <div className="flex flex-col items-center pt-6 text-center">
          <MoonIcon className="size-18 text-moon" />
          <h1 className="mt-5 font-semibold text-[30px] leading-tight tracking-[-0.5px]">
            모임이 만들어졌어요.
          </h1>
          <p className="mt-3.5 text-[17px] text-ink-muted leading-normal">
            단톡방에 링크를 올리면
            <br />
            각자 집만 입력하면 돼요.
          </p>
        </div>

        <section aria-label="모임 정보" className="mt-8 rounded-card bg-surface p-5">
          <h2 className="font-semibold text-xl">{meeting.title}</h2>
          <p className="mt-1 text-ink-muted text-sm">
            {formatLongDate(meeting.meetDate)} · {meeting.placeName}
          </p>
          <p className="mt-1 text-[13px] text-ink-faint">
            {timetableNames[meeting.dayType]} 시간표로 계산해요
          </p>
          <div className="mt-3.5 flex items-center justify-between gap-3 border-line border-t pt-3.5">
            <p className="min-w-0 select-all break-all text-[15px] text-ink-soft">
              {link.url.replace(/^https?:\/\//, '')}
            </p>
            {link.canShare && (
              <button type="button" onClick={link.copy} className={`${smallButton} flex-none`}>
                <CopyIcon className="size-4" />
                복사
              </button>
            )}
          </div>
        </section>

        <p className="mt-3.5 flex items-center gap-2.5 rounded-field border border-surface-strong px-4 py-3.5 text-ink-muted text-sm">
          <ClockIcon className="size-5 flex-none" />
          링크는 모임 날짜 이틀 뒤까지 열려요.
        </p>

        <div className="mt-auto flex flex-col gap-2.5 pt-8">
          <LinkFeedback feedback={link.feedback} />
          {link.canShare ? (
            <button type="button" onClick={link.share} className={primaryButton}>
              <ShareIcon className="size-5" />
              공유하기
            </button>
          ) : (
            <button type="button" onClick={link.copy} className={primaryButton}>
              <CopyIcon className="size-5" />
              복사
            </button>
          )}
          <Link to={`/m/${meeting.code}/join`} viewTransition className={outlineButton}>
            나도 집 입력하기
          </Link>
          {readMeetingAccess(meeting.code).ownerToken && <ManageMeetingLink code={meeting.code} />}
        </div>
      </main>
    </>
  )
}
