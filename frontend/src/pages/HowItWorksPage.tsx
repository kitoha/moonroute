import type { ReactNode } from 'react'
import { useLocation, useNavigate } from 'react-router'
import { BackIcon } from '../components/icons'
import { usePageTitle } from '../lib/usePageTitle'

const supportedLines = [
  '1~9호선',
  '수인분당선',
  '신분당선',
  '경춘선',
  '경강선',
  '서해선',
  '공항철도',
  '인천 1호선',
  '김포골드라인',
  '신림선',
  '우이신설선',
  '의정부경전철',
]

const unsupportedLines = ['경의중앙선', '인천 2호선', '에버라인', 'GTX-A']

const buffers = [
  { name: '모임 장소에서 역까지', detail: '걷는 시간 + 여유 5분' },
  { name: '갈아탈 때', detail: '걷는 시간 + 여유 2분' },
  { name: '버스를 탈 때', detail: '걷는 시간 + 여유 10분' },
  { name: '마지막 역·정류장에서 집까지', detail: '걷는 시간' },
]

const firstHistoryEntryKey = 'default'

export function HowItWorksPage() {
  usePageTitle('계산 방식')
  const navigate = useNavigate()
  const { key } = useLocation()

  function goBack() {
    if (key === firstHistoryEntryKey) {
      navigate('/', { replace: true, viewTransition: true })
    } else {
      navigate(-1)
    }
  }

  return (
    <>
      <header className="grid h-13 grid-cols-[2.75rem_1fr_2.75rem] items-center border-surface border-b px-3">
        <button
          type="button"
          onClick={goBack}
          aria-label="뒤로"
          className="flex size-11 items-center justify-center"
        >
          <BackIcon className="size-5.5" />
        </button>
        <span className="text-center font-semibold text-[17px]">계산 방식</span>
      </header>

      <main className="flex flex-col gap-9 px-6 pt-8 pb-[max(3rem,env(safe-area-inset-bottom))]">
        <div>
          <h1 className="text-balance font-semibold text-[28px] leading-tight tracking-[-0.5px]">
            막차 시각은 이렇게 계산해요
          </h1>
          <p className="mt-3 text-[15px] text-ink-muted leading-normal">
            모임 날짜에 맞는 평일·토요일·휴일 지하철 시간표로 계산하고, 평일에는 서울 버스도 함께
            봐요.
          </p>
        </div>

        <Topic title="가장 먼저 떠나는 사람 기준이에요">
          <p>
            사람마다 모임 장소에서 늦어도 몇 시에 나서야 하는지 구하고, 그중 가장 이른 시각을 모임을
            끝낼 시각으로 보여줘요.
          </p>
          <p>막차를 계산하지 못한 사람이 있으면 빼고 계산한 뒤, 누가 빠졌는지 알려줘요.</p>
          <p>
            집이 모임 장소에서 직선거리 1.5km 안이면 걸어서 갈 수 있다고 보고, 모임을 끝낼 시각에는
            넣지 않아요.
          </p>
        </Topic>

        <Topic title="너무 오래 걸리는 길은 추천하지 않아요">
          <p>
            저녁 8시 이후에 출발하는 가장 빠른 길보다 30분 넘게 더 걸리면 추천하지 않아요. 남은 길
            중에서 가장 늦게 나서도 되는 길을 골라요.
          </p>
          <p>
            더 오래 걸리지만 더 늦게 나설 수 있는 길은 ‘더 늦게 가는 방법’에 따로 보여주고, 모임을
            끝낼 시각에는 넣지 않아요.
          </p>
        </Topic>

        <Topic title="걷는 시간과 여유를 넣어요">
          <dl className="divide-y divide-line rounded-card bg-surface px-4">
            {buffers.map(({ name, detail }) => (
              <div
                key={name}
                className="flex flex-wrap items-baseline justify-between gap-x-3 py-3.5"
              >
                <dt className="text-ink-muted text-sm">{name}</dt>
                <dd className="font-semibold text-ink text-sm">{detail}</dd>
              </div>
            ))}
          </dl>
          <p>
            역은 걸어서 갈 만한 직선거리 1.5km 안에서 찾아요. 걷는 시간은 거리로 어림한 값이라
            실제와 다를 수 있어요.
          </p>
          <p>집까지 가는 길이 없으면 집에서 5km 안에 있는 역까지만 안내해요.</p>
        </Topic>

        <Topic title="지하철로 갈 수 있으면 지하철이 기준이에요">
          <p>
            버스로 더 늦게 나설 수 있으면 ‘더 늦게 가는 방법’에 따로 보여주고, 지하철만으로 갈 수
            없을 때는 버스가 들어간 길을 추천해요.
          </p>
          <p>
            버스 시각은 막차 시각, 배차간격, 평균 운행시간으로 어림한 값이라 ‘오차 있음’을 함께
            표시해요. 버스에서 지하철로 갈아탈 때는 배차간격의 두 배만큼 기다린다고 봐요.
          </p>
          <p>
            일부 서울 버스와 심야버스, 경기·인천 버스는 아직 계산하지 못해요. 토요일과 휴일에는
            지하철만 계산해요.
          </p>
        </Topic>

        <Topic title="이 지하철 노선을 계산해요">
          <LineGroup title="계산하는 노선" lines={supportedLines} />
          <LineGroup title="아직 계산하지 못하는 노선" lines={unsupportedLines} />
          <p>수인분당선 청량리역과 경춘선 광운대역도 아직 계산하지 못해요.</p>
          <p>믿을 만한 시간표가 없는 노선은 막차를 어림해서 보여주지 않아요.</p>
        </Topic>

        <Topic title="출발 전에 한 번 더 확인하세요">
          <p>
            공공 교통 데이터로 계산한 참고값이에요. 시간표가 바뀌었거나 열차가 늦으면 실제와 다를 수
            있으니, 출발 전에 지도 앱에서 확인하세요.
          </p>
        </Topic>
      </main>
    </>
  )
}

function Topic({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className="flex flex-col gap-3 text-[15px] text-ink-soft leading-relaxed">
      <h2 className="text-balance font-semibold text-[21px] text-ink leading-snug">{title}</h2>
      {children}
    </section>
  )
}

function LineGroup({ title, lines }: { title: string; lines: string[] }) {
  return (
    <div className="rounded-card bg-surface p-4">
      <h3 className="font-semibold text-ink-muted text-sm">{title}</h3>
      <ul aria-label={title} className="mt-3 flex flex-wrap gap-2">
        {lines.map((line) => (
          <li key={line} className="rounded-md bg-avatar px-2 py-0.5 text-ink text-sm">
            {line}
          </li>
        ))}
      </ul>
    </div>
  )
}
