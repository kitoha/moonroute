import type { ReactNode } from 'react'
import { ScreenHeader } from '../components/ScreenHeader'
import { Topic } from '../components/Topic'
import { formatFullDate } from '../lib/koreanTime'
import { isTossScreen } from '../lib/platform'
import { usePageTitle } from '../lib/usePageTitle'

const collected = [
  { name: '모임을 만들 때', detail: '모임 이름, 장소 이름과 위치, 날짜' },
  { name: '집을 입력할 때', detail: '닉네임, 집 근처 역·정류장 이름' },
  { name: '계산한 뒤', detail: '막차 경로, 출발·도착 시각, 계산 상태' },
]

const outsideServices = [
  {
    name: 'Google Cloud',
    detail: '서버를 운영해요. 입력한 내용이 이곳을 거치고 접속 기록이 남아요.',
  },
  { name: 'Supabase', detail: '모임과 참석자 정보를 서울에 있는 데이터베이스에 보관해요.' },
  {
    name: 'Vercel',
    detail: '화면을 보내줘요. 접속할 때 IP 주소와 화면 주소가 전달돼요.',
  },
  {
    name: 'Google Fonts',
    detail: '글꼴을 보내줘요. 글꼴을 받을 때 IP 주소와 브라우저 정보가 전달돼요.',
  },
]

const pending = '준비 중'

export function PrivacyPage() {
  usePageTitle('개인정보 처리방침')
  const operatorName = import.meta.env.VITE_OPERATOR_NAME?.trim()
  const contactEmail = import.meta.env.VITE_CONTACT_EMAIL?.trim()
  const effectiveDate = import.meta.env.VITE_PRIVACY_EFFECTIVE_DATE?.trim()
  const isDraft = !operatorName || !contactEmail || !effectiveDate

  return (
    <>
      <ScreenHeader title="개인정보 처리방침" />

      <main className="flex flex-col gap-9 px-6 pt-8 pb-[max(3rem,env(safe-area-inset-bottom))]">
        <div>
          <h1 className="text-balance font-semibold text-[28px] leading-tight tracking-[-0.5px]">
            막차 계산에 필요한 것만 받아요
          </h1>
          <p className="mt-3 text-[15px] text-ink-muted leading-normal">
            막차 계산기(moonroute)가 어떤 정보를 받고, 어디에 쓰고, 언제 지우는지 알려드려요.
          </p>
          {isDraft && (
            <p
              role="note"
              className="mt-5 rounded-field border border-warning px-4 py-3.5 text-sm text-warning leading-normal"
            >
              준비 중인 초안이에요. 운영자, 문의처, 시행일이 모두 정해지면 시행해요.
            </p>
          )}
        </div>

        <Topic title="받는 정보">
          <DetailList items={collected} />
          <p>로그인이 없어서 전화번호나 계정 정보는 받지 않아요.</p>
        </Topic>

        <Topic title="집 좌표는 저장하지 않아요">
          <p>
            고른 역·정류장의 좌표는 막차를 계산할 때만 쓰고 저장하지 않아요. 역·정류장 이름은 결과에
            보여주려고 저장해요.
          </p>
        </Topic>

        <Topic title="쓰는 이유">
          <p>
            막차와 모임을 끝낼 시각을 계산해서 모임 사람들에게 보여주려고 써요. 접속 정보는 서비스를
            안전하게 운영하고 오류를 찾는 데 써요.
          </p>
        </Topic>

        <Topic title="링크가 있으면 누구나 볼 수 있어요">
          <p>
            모임 링크를 가진 사람은 모임 정보와 모든 참석자의 닉네임, 집 근처 역·정류장 이름, 막차
            경로와 시각을 볼 수 있어요. 링크는 함께 만날 사람에게만 보내세요.
          </p>
          <p>다른 사람의 집을 대신 입력할 때는 먼저 물어보세요.</p>
        </Topic>

        <Topic title="자동으로 남는 정보">
          <p>
            서버에 접속하면 IP 주소, 요청한 주소, 시각, 브라우저 정보가 기록되고 14일 동안 보관해요.
            요청한 주소에는 모임 코드가 들어 있어요.
          </p>
          <p>
            장소 검색이 서버 오류로 실패하면 원인을 찾으려고 검색어를 숫자만 가린 채 같은 기록에
            남겨요.
          </p>
          <p>
            짧은 시간에 요청이 너무 많은지 확인할 때도 IP 주소를 써요. 모임을 만들거나 참석자를
            추가할 때는 IP 주소를 해시로 바꾼 값과 요청 횟수를 데이터베이스에 잠시 저장하고, 늦어도
            하루 안에 지워요. 다른 요청은 서버 메모리에서만 확인해요.
          </p>
        </Topic>

        <Topic title="브라우저에 저장하는 것">
          <p>
            내가 만든 모임과 내가 입력한 참석자를 나중에 지울 수 있도록 모임 코드, 참석자 번호, 삭제
            권한을 확인하는 토큰을 이 브라우저에 저장해요. 서버에는 토큰을 알아볼 수 없게 바꾼 값만
            저장해요.
          </p>
          {isTossScreen() && (
            <p>
              최근 모임을 다시 열 수 있도록 내가 만들거나 참여한 모임의 이름, 장소, 날짜도 함께
              저장해요. 링크가 닫힌 모임은 목록에 보이지 않아요.
            </p>
          )}
          <p>
            화면을 옮겨 다닐 때 보던 위치로 돌아가려고 스크롤 위치도 저장하고, 탭을 닫으면 사라져요.
            쿠키는 쓰지 않아요.
          </p>
          <p>
            브라우저 설정에서 이 사이트의 데이터를 지우면 모두 사라져요. 그러면 입력한 정보를 직접
            삭제할 수 없게 돼요.
          </p>
        </Topic>

        <Topic title="지우는 때">
          <p>
            모임 날짜 이틀 뒤가 지나면 링크가 닫히고, 그 뒤 삭제 작업이 돌 때 모임과 참석자 정보를
            모두 지워요.
          </p>
          <div className="rounded-card bg-surface p-4">
            <h3 className="font-semibold text-ink">지우는 정보</h3>
            <p className="mt-1">
              모임 이름, 장소, 날짜, 모임 코드와 모든 참석자의 닉네임, 집 근처 역·정류장 이름, 막차
              경로와 시각, 서버에 저장한 토큰 확인용 값
            </p>
            <h3 className="mt-4 font-semibold text-ink">남는 정보</h3>
            <p className="mt-1">날짜별 모임 수와 참석자 수</p>
          </div>
          <p>남는 숫자로는 어떤 모임이었는지, 누가 참석했는지 알 수 없어요.</p>
        </Topic>

        <Topic title="함께 쓰는 외부 서비스">
          <DetailList items={outsideServices} />
          <p>Google과 Vercel은 해외 회사라 접속 정보가 해외에서 처리될 수 있어요.</p>
          <p>
            결과 화면에서 ‘지도에서 보기’ 링크를 누르면 카카오맵이 열리고, 그 역·정류장 이름이
            카카오맵에 전달돼요. 누르지 않으면 전달되지 않아요.
          </p>
        </Topic>

        <Topic title="직접 지우는 방법">
          <p>
            정보를 입력한 브라우저로 결과 화면을 열고 내 이름 아래 ‘삭제’를 누르면 저장된 참석자
            정보가 바로 지워져요. 모임을 만든 사람은 모든 참석자를 지울 수 있어요.
          </p>
          <p>
            링크가 닫혔거나 다른 브라우저를 쓰고 있다면, 또는 모임 자체를 지우고 싶다면 아래로
            문의해 주세요. 저장된 정보를 보거나 고치고 싶을 때도 문의해 주세요.
          </p>
        </Topic>

        <Topic title="운영자와 문의처">
          <dl className="divide-y divide-line rounded-card bg-surface px-4">
            <OperatorDetail name="운영자">{operatorName || pending}</OperatorDetail>
            <OperatorDetail name="문의 메일">
              {contactEmail ? (
                <a
                  href={`mailto:${contactEmail}`}
                  className="inline-flex min-h-11 items-center text-accent"
                >
                  {contactEmail}
                </a>
              ) : (
                pending
              )}
            </OperatorDetail>
            <OperatorDetail name="시행일">
              {effectiveDate ? formatFullDate(effectiveDate) : pending}
            </OperatorDetail>
          </dl>
        </Topic>
      </main>
    </>
  )
}

function DetailList({ items }: { items: { name: string; detail: string }[] }) {
  return (
    <dl className="divide-y divide-line rounded-card bg-surface px-4">
      {items.map(({ name, detail }) => (
        <div key={name} className="py-3.5">
          <dt className="font-semibold text-ink">{name}</dt>
          <dd className="mt-0.5">{detail}</dd>
        </div>
      ))}
    </dl>
  )
}

function OperatorDetail({ name, children }: { name: string; children: ReactNode }) {
  return (
    <div className="flex min-h-13 flex-wrap items-center justify-between gap-x-3 py-1">
      <dt className="text-ink-muted">{name}</dt>
      <dd className="min-w-0 font-semibold text-ink">{children}</dd>
    </div>
  )
}
