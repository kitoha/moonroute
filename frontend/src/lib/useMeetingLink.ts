import { useState } from 'react'

export type MeetingLinkFeedback = { message: string; failedUrl: string | null }

export function useMeetingLink(code: string, meetingTitle: string) {
  const [feedback, setFeedback] = useState<MeetingLinkFeedback | null>(null)
  const url = `${window.location.origin}/m/${code}`
  const canShare = typeof navigator.share === 'function'

  async function copy() {
    setFeedback(null)
    try {
      await navigator.clipboard.writeText(url)
      setFeedback({ message: '링크를 복사했어요.', failedUrl: null })
    } catch {
      setFeedback({ message: '복사하지 못했어요. 주소를 직접 복사해 주세요.', failedUrl: url })
    }
  }

  async function share() {
    setFeedback(null)
    try {
      await navigator.share({
        title: meetingTitle,
        text: `${meetingTitle}, 집 근처 역이나 정류장을 입력하면 막차 시각을 알려줘요.`,
        url,
      })
    } catch (error) {
      if (!isShareDismissed(error)) {
        setFeedback({ message: '공유 창을 열지 못했어요. 링크를 복사해 주세요.', failedUrl: url })
      }
    }
  }

  return { url, canShare, copy, share, feedback }
}

function isShareDismissed(error: unknown) {
  return error instanceof DOMException && error.name === 'AbortError'
}
