import type { MeetingLinkFeedback } from '../lib/useMeetingLink'

export function LinkFeedback({ feedback }: { feedback: MeetingLinkFeedback | null }) {
  return (
    <div role="status" className="min-h-5 text-center text-sm">
      {feedback && (
        <p className={feedback.failedUrl ? 'text-warning' : 'text-ink-soft'}>{feedback.message}</p>
      )}
      {feedback?.failedUrl && (
        <p className="mt-1 select-all break-all text-ink-soft">{feedback.failedUrl}</p>
      )}
    </div>
  )
}
