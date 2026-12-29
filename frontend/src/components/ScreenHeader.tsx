import { useLocation, useNavigate } from 'react-router'
import { isTossScreen } from '../lib/platform'
import { BackIcon } from './icons'

const firstHistoryEntryKey = 'default'

export function ScreenHeader({ title }: { title: string }) {
  const navigate = useNavigate()
  const { key } = useLocation()

  if (isTossScreen()) {
    return null
  }

  function goBack() {
    if (key === firstHistoryEntryKey) {
      navigate('/', { replace: true, viewTransition: true })
    } else {
      navigate(-1)
    }
  }

  return (
    <header className="grid h-13 grid-cols-[2.75rem_1fr_2.75rem] items-center border-surface border-b px-3">
      <button
        type="button"
        onClick={goBack}
        aria-label="뒤로"
        className="flex size-11 items-center justify-center"
      >
        <BackIcon className="size-5.5" />
      </button>
      <span className="text-center font-semibold text-[17px]">{title}</span>
    </header>
  )
}
