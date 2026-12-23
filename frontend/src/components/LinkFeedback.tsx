type LinkFeedbackProps = { feedback: { message: string; isFailure: boolean } | null }

export function LinkFeedback({ feedback }: LinkFeedbackProps) {
  return (
    <p
      role="status"
      className={`min-h-5 text-center text-sm ${feedback?.isFailure ? 'text-warning' : 'text-ink-soft'}`}
    >
      {feedback?.message}
    </p>
  )
}
