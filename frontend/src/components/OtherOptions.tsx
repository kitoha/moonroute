import type { RouteOption, RouteOptionType } from '../api/meetings'
import { formatMeetingClock } from '../lib/koreanTime'
import { formatDuration, summarizeLines } from '../lib/routeText'
import { Disclosure } from './Disclosure'

const optionNames: Record<RouteOptionType, string> = {
  LAST_RESORT: '최후의 방법',
  LATER_BUS: '더 늦은 버스',
  NIGHT_BUS: '심야버스',
}

type OtherOptionsProps = { options: RouteOption[]; meetDate: string }

export function OtherOptions({ options, meetDate }: OtherOptionsProps) {
  const [firstOption] = options
  if (!firstOption) {
    return null
  }
  const describe = ({ deadlineAt, arriveAt }: RouteOption) =>
    `${formatMeetingClock(deadlineAt, meetDate)} 출발 · ${formatDuration(deadlineAt, arriveAt)}`

  return (
    <Disclosure
      summary={
        <>
          더 늦게 가는 방법: {describe(firstOption)}
          {options.length > 1 && ` 외 ${options.length - 1}개`}
        </>
      }
    >
      <ul className="flex flex-col gap-3">
        {options.map((option) => (
          <li key={`${option.type}-${option.deadlineAt}`} className="flex flex-col gap-0.5">
            <span className="font-semibold text-ink-soft">{optionNames[option.type]}</span>
            <span>
              {describe(option)} · {formatMeetingClock(option.arriveAt, meetDate)} 도착
            </span>
            {option.legs.length > 0 && <span>{summarizeLines(option.legs)}</span>}
            {includesBus(option) && <span className="text-warning">버스 포함 · 오차 있음</span>}
          </li>
        ))}
        <li>종료 시각 계산에는 넣지 않았어요.</li>
      </ul>
    </Disclosure>
  )
}

function includesBus({ type, legs }: RouteOption) {
  return type !== 'LAST_RESORT' || legs.some((leg) => leg.type === 'BUS')
}
