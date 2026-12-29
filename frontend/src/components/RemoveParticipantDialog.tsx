import { useEffect, useId, useRef } from 'react'
import type { Participant } from '../api/meetings'
import { isTossScreen } from '../lib/platform'
import { outlineButton, primaryButton } from './buttonStyles'

type RemoveParticipantDialogProps = {
  participant: Participant | null
  isRemoving: boolean
  failureMessage: string | null
  onConfirm: () => void
  onClose: () => void
}

export function RemoveParticipantDialog({
  participant,
  isRemoving,
  failureMessage,
  onConfirm,
  onClose,
}: RemoveParticipantDialogProps) {
  const titleId = useId()
  const dialog = useRef<HTMLDialogElement>(null)
  const cancelButton = useRef<HTMLButtonElement>(null)
  const isRequested = participant !== null

  useEffect(() => {
    if (isRequested && !dialog.current?.open) {
      dialog.current?.showModal()
      cancelButton.current?.focus()
    } else if (!isRequested) {
      dialog.current?.close()
    }
  }, [isRequested])

  return (
    <dialog
      ref={dialog}
      aria-labelledby={titleId}
      onClose={onClose}
      className="m-auto w-[calc(100%-3rem)] max-w-sm rounded-card bg-dialog p-6 text-ink motion-safe:open:animate-rise"
    >
      <h1 id={titleId} className="font-semibold text-xl">
        {participant?.nickname} 님을 삭제할까요?
      </h1>
      <p className="mt-2 text-[15px] text-ink-muted leading-normal">
        종료 시각에서 바로 빠져요. 되돌리려면 집을 다시 입력해야 해요.
      </p>
      {failureMessage && (
        <p role="alert" className="mt-3 text-sm text-warning">
          {failureMessage}
        </p>
      )}
      <div className="mt-6 flex flex-col gap-2.5">
        <button type="button" onClick={onConfirm} disabled={isRemoving} className={primaryButton}>
          {isRemoving ? '삭제하는 중이에요' : '삭제하기'}
        </button>
        <button ref={cancelButton} type="button" onClick={onClose} className={outlineButton}>
          {isTossScreen() ? '닫기' : '취소'}
        </button>
      </div>
    </dialog>
  )
}
