import { Link } from 'react-router'
import { outlineButton, primaryButton } from '../components/buttonStyles'
import { HowItWorksLink } from '../components/HowItWorksLink'
import { LockIcon, MoonIcon } from '../components/icons'
import { RecentMeetings } from '../components/RecentMeetings'
import { isTossScreen } from '../lib/platform'
import { usePageTitle } from '../lib/usePageTitle'

const exampleParticipants = [
  { nickname: '민지', summary: '정발산역 · 3호선', deadline: '23:12' },
  { nickname: '준호', summary: '노원역 · 7호선', deadline: '23:30' },
  { nickname: '서연', summary: '정자역 · 신분당선', deadline: '23:41' },
]

const describeSteps = () => [
  { title: '모임 만들기', description: '장소와 날짜만 정하면 링크가 생겨요.' },
  {
    title: '단톡방에 공유',
    description: isTossScreen()
      ? '만든 링크를 친구들에게 보내요.'
      : '링크를 누르면 앱 설치 없이 열려요.',
  },
  { title: '각자 집 입력', description: '집 근처 역이나 정류장만 넣으면 막차 시각이 계산돼요.' },
]

const sectionTitle = 'font-semibold text-[32px] leading-[1.15] tracking-[-0.5px]'

export function HomePage() {
  usePageTitle()

  return (
    <>
      {!isTossScreen() && <WebTopBars />}

      <main>
        {isTossScreen() && <RecentMeetings />}
        <section className="flex flex-col items-center gap-3 px-6 pt-14 pb-18 text-center">
          <MoonIcon className="mb-2 size-14 text-moon" />
          <p className="font-semibold text-[17px] text-ink-muted">송년회 · 회식 · 동창회</p>
          <h1 className="font-semibold text-[34px] leading-[1.12] tracking-[-0.6px]">
            오늘 몇 시까지
            <br />놀 수 있을까.
          </h1>
          <p className="text-balance text-[19px] text-ink-soft leading-snug">
            링크 하나로, 모두의 막차를 한 번에.
          </p>
          <div className="flex flex-wrap justify-center gap-3 pt-3">
            <Link to="/new" viewTransition className={primaryButton}>
              모임 만들기
            </Link>
            <a href="#steps" className={outlineButton}>
              {isTossScreen() ? '사용 방법 보기' : '알아보기'}
            </a>
          </div>
          <ResultPreview />
        </section>

        {!isTossScreen() && (
          <section className="flex flex-col items-center gap-4 bg-section px-6 py-18 text-center">
            <p className="font-semibold text-[17px] text-ink-soft">가장 먼저 떠나는 사람 기준</p>
            <p className="font-semibold text-[88px] leading-none tracking-[-3px]">23:12</p>
            <p className="max-w-75 text-balance text-[19px] text-ink-soft leading-normal">
              막차가 가장 이른 사람에 맞춰 모임을 끝낼 시각을 찾아요.
            </p>
            <HowItWorksLink className="text-[17px]" />
          </section>
        )}

        <section
          id="steps"
          className="flex scroll-mt-13 flex-col gap-8 bg-paper px-6 py-18 text-paper-ink"
        >
          <h2 className={`${sectionTitle} text-center`}>
            세 단계면
            <br />
            충분해요.
          </h2>
          <ol className="flex flex-col gap-3">
            {describeSteps().map((step, index) => (
              <li
                key={step.title}
                className="rounded-card border border-paper-line bg-paper-card p-6"
              >
                <p aria-hidden="true" className="font-semibold text-paper-ink-muted text-sm">
                  0{index + 1}
                </p>
                <h3 className="mt-1.5 font-semibold text-[21px]">{step.title}</h3>
                <p className="mt-1.5 text-[17px] text-paper-ink-soft leading-normal">
                  {step.description}
                </p>
              </li>
            ))}
          </ol>
          {isTossScreen() && <HowItWorksLink className="self-center text-[17px]" />}
        </section>

        <section className="flex flex-col items-center gap-3.5 px-6 py-18 text-center">
          <LockIcon className="size-10" />
          <h2 className={sectionTitle}>
            집 위치는
            <br />
            저장하지 않아요.
          </h2>
          <p className="max-w-78 text-balance text-[17px] text-ink-soft leading-normal">
            집 좌표는 막차 계산에만 쓰고 저장하지 않아요. 링크가 있는 사람은 닉네임, 역·정류장 이름,
            막차 경로와 시각을 볼 수 있어요.
          </p>
        </section>

        {!isTossScreen() && (
          <section className="flex flex-col items-center gap-4 bg-section px-6 py-18 text-center">
            <h2 className={sectionTitle}>
              오늘 모임,
              <br />
              지금 만들어 보세요.
            </h2>
            <p className="text-[17px] text-ink-muted">로그인 없이 바로 만들 수 있어요.</p>
            <Link to="/new" viewTransition className={`${primaryButton} mt-2`}>
              모임 만들기
            </Link>
          </section>
        )}
      </main>

      <footer className="flex flex-col gap-3 border-surface-strong border-t px-6 pt-8 pb-[max(2.5rem,env(safe-area-inset-bottom))]">
        <p className="text-ink-muted text-xs leading-normal">
          막차 시각은 공공 교통 데이터를 바탕으로 계산한 참고값이에요. 출발 전에 지도 앱에서 한 번
          더 확인하세요. 지하철과 서울 버스 일부로 계산해요.
        </p>
        <div className="flex items-center justify-between border-surface-strong border-t pt-1 text-xs">
          <p className="text-ink-faint">© 2026 moonroute</p>
          <Link
            to="/privacy"
            viewTransition
            className="flex min-h-11 items-center font-semibold text-ink-soft"
          >
            개인정보 처리방침
          </Link>
        </div>
      </footer>
    </>
  )
}

function WebTopBars() {
  return (
    <>
      <header className="flex h-11 items-center justify-between px-5">
        <span className="flex items-center gap-1.5 font-semibold text-sm">
          <MoonIcon className="size-3.5" />
          moonroute
        </span>
        <a href="#steps" className="flex min-h-11 items-center px-1 text-xs">
          사용 방법
        </a>
      </header>

      <div className="sticky top-0 z-10 flex h-13 items-center justify-between border-white/10 border-b bg-section/80 px-5 backdrop-blur-xl backdrop-saturate-150">
        <span className="font-semibold text-[19px]">막차 계산기</span>
        <Link to="/new" viewTransition className="flex min-h-11 items-center">
          <span className="rounded-full bg-primary px-3.5 py-1.5 text-white text-xs">시작하기</span>
        </Link>
      </div>
    </>
  )
}

function ResultPreview() {
  return (
    <div
      role="img"
      aria-label="결과 화면 예시. 23:12에 일어나야 입력한 3명 모두 막차를 탈 수 있어요."
      className="mt-10 w-62.5 rounded-[44px] bg-avatar p-2.5 shadow-[0_10px_60px_0_rgb(41_151_255/0.18)]"
    >
      <div className="flex min-h-120 flex-col gap-3.5 rounded-[35px] bg-surface px-4.5 pt-10 pb-5 text-left">
        <p className="text-[11px] text-ink-muted">강남역 송년회 · 3명이 입력했어요</p>
        <div>
          <p className="font-semibold text-[46px] leading-none tracking-[-1.2px]">23:12</p>
          <p className="mt-1 text-[13px] leading-snug">
            에 일어나야 입력한 3명 모두 막차를 탈 수 있어요
          </p>
        </div>
        <div className="flex flex-col gap-3 border-line border-t pt-3.5">
          {exampleParticipants.map((participant, index) => (
            <div key={participant.nickname} className="flex items-baseline justify-between">
              <div>
                <p className="font-semibold text-[13px]">{participant.nickname}</p>
                <p className="text-[11px] text-ink-muted">{participant.summary}</p>
              </div>
              <p className={`font-semibold text-[15px] ${index === 0 ? 'text-accent' : ''}`}>
                {participant.deadline}
              </p>
            </div>
          ))}
        </div>
        <p className="mt-auto rounded-full bg-surface-strong p-2.5 text-center font-semibold text-xs">
          링크 공유하기
        </p>
      </div>
    </div>
  )
}
