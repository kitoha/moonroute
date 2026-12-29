import { Link } from 'react-router'
import { ApiError, isTooManyRequests } from '../api/client'
import { tooManyRequestsMessage } from '../lib/failureMessages'
import { outlineButton, primaryButton } from './buttonStyles'
import { MessageScreen } from './MessageScreen'

type MeetingLoadFailureProps = { error: unknown; isRetrying: boolean; onRetry: () => void }

export function MeetingLoadFailure({ error, isRetrying, onRetry }: MeetingLoadFailureProps) {
  const status = error instanceof ApiError ? error.status : null

  if (status === 410) {
    return (
      <MessageScreen
        title="끝난 모임이에요"
        description="링크는 모임 날짜 이틀 뒤까지만 열 수 있어요."
      >
        <NewMeetingLink />
      </MessageScreen>
    )
  }

  if (status === 404) {
    return (
      <MessageScreen
        title="모임을 찾을 수 없어요"
        description="모임을 만든 사람이 지웠거나, 모임 날짜 이틀 뒤가 지난 모임은 지워져요. 둘 다 아니라면 링크가 끝까지 복사됐는지 확인해 주세요."
      >
        <NewMeetingLink />
      </MessageScreen>
    )
  }

  return (
    <MessageScreen
      title="모임을 불러오지 못했어요"
      description={
        isTooManyRequests(error)
          ? tooManyRequestsMessage
          : '인터넷 연결을 확인하고 다시 시도해 주세요.'
      }
    >
      <button type="button" onClick={onRetry} disabled={isRetrying} className={primaryButton}>
        {isRetrying ? '불러오는 중이에요' : '다시 시도'}
      </button>
      <Link to="/" viewTransition className={outlineButton}>
        처음으로
      </Link>
    </MessageScreen>
  )
}

function NewMeetingLink() {
  return (
    <Link to="/new" viewTransition className={primaryButton}>
      새 모임 만들기
    </Link>
  )
}
