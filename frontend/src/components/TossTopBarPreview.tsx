import { useLocation, useNavigate } from 'react-router'
import { BackIcon, CloseIcon, MoonIcon } from './icons'

const firstHistoryEntryKey = 'default'

export function TossTopBarPreview() {
  const navigate = useNavigate()
  const { key } = useLocation()

  return (
    <div className="sticky top-0 z-20 flex h-11 items-center justify-between bg-canvas px-2">
      <div className="flex items-center">
        <button
          type="button"
          onClick={() => navigate(-1)}
          disabled={key === firstHistoryEntryKey}
          aria-label="뒤로"
          className="flex size-11 items-center justify-center disabled:opacity-30"
        >
          <BackIcon className="size-5.5" />
        </button>
        <span className="flex items-center gap-1.5 font-semibold text-[15px]">
          <MoonIcon className="size-4 text-moon" />
          막차 계산기
        </span>
      </div>
      <span
        aria-hidden="true"
        className="mr-2 flex h-8 items-center gap-2.5 rounded-full bg-surface px-3 text-ink-muted"
      >
        <span className="font-semibold text-base leading-none">⋯</span>
        <span className="h-3.5 w-px bg-line" />
        <CloseIcon className="size-4" />
      </span>
    </div>
  )
}
