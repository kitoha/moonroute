import { useState } from 'react'

type LinkFeedback = { message: string; isFailure: boolean }

const copied: LinkFeedback = { message: '링크를 복사했어요.', isFailure: false }
const copyFailed: LinkFeedback = {
  message: '복사하지 못했어요. 주소를 길게 눌러 직접 복사해 주세요.',
  isFailure: true,
}
const shareFailed: LinkFeedback = {
  message: '공유 창을 열지 못했어요. 링크를 복사해 주세요.',
  isFailure: true,
}

export function useMeetingLink(code: string, meetingTitle: string) {
  const [feedback, setFeedback] = useState<LinkFeedback | null>(null)
  const url = `${window.location.origin}/m/${code}`
  const canShare = typeof navigator.share === 'function'

  async function copy() {
    setFeedback(null)
    try {
      await navigator.clipboard.writeText(url)
      setFeedback(copied)
    } catch {
      setFeedback(copyFailed)
    }
  }

  async function share() {
    setFeedback(null)
    try {
      await navigator.share({
        title: meetingTitle,
        text: `${meetingTitle}, 집 근처 역을 입력하면 막차 시각을 알려줘요.`,
        url,
      })
    } catch (error) {
      if (!isShareDismissed(error)) {
        setFeedback(shareFailed)
      }
    }
  }

  return { url, canShare, copy, share, feedback }
}

function isShareDismissed(error: unknown) {
  return error instanceof DOMException && error.name === 'AbortError'
}
