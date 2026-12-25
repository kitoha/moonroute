import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, test, vi } from 'vitest'
import { stubApi } from '../test/fakeApi'
import { meetingWith } from '../test/fixtures'
import { renderApp } from '../test/renderApp'

function stubOperator({ name = '', email = '', effectiveDate = '' }) {
  vi.stubEnv('VITE_OPERATOR_NAME', name)
  vi.stubEnv('VITE_CONTACT_EMAIL', email)
  vi.stubEnv('VITE_PRIVACY_EFFECTIVE_DATE', effectiveDate)
}

beforeEach(() => {
  stubOperator({})
  return () => vi.unstubAllEnvs()
})

function topic(title: string) {
  const section = screen.getByRole('heading', { name: title }).closest('section')
  if (!section) {
    throw new Error(`Section ${title} is missing`)
  }
  return section
}

test('tells what is collected and that home coordinates are not stored', () => {
  renderApp('/privacy')
  expect(document.title).toBe('개인정보 처리방침 · 막차 계산기')
  expect(topic('받는 정보')).toHaveTextContent('모임 이름, 장소 이름과 위치, 날짜')
  expect(topic('받는 정보')).toHaveTextContent('닉네임, 집 근처 역·정류장 이름')
  expect(topic('집 좌표는 저장하지 않아요')).toHaveTextContent('계산할 때만 쓰고 저장하지 않아요')
})

test('tells that only daily counts stay after the meeting is erased', () => {
  renderApp('/privacy')
  const erasure = topic('지우는 때')
  expect(erasure).toHaveTextContent('모임 날짜 이틀 뒤가 지나면 링크가 닫히고')
  expect(erasure).toHaveTextContent('모임과 참석자 정보를 모두 지워요')
  expect(erasure).toHaveTextContent(/남는 정보날짜별 모임 수와 참석자 수남는 숫자로는/)
})

test('names every outside service and the logged search words', () => {
  renderApp('/privacy')
  const services = topic('함께 쓰는 외부 서비스')
  for (const name of ['Google Cloud', 'Supabase', 'Vercel', 'Google Fonts', '카카오맵']) {
    expect(services).toHaveTextContent(name)
  }
  expect(topic('자동으로 남는 정보')).toHaveTextContent('14일 동안 보관해요')
  expect(topic('자동으로 남는 정보')).toHaveTextContent('검색어를 숫자만 가린 채')
})

test('shows that it is a draft while the operator is undecided', () => {
  renderApp('/privacy')
  expect(screen.getByRole('note')).toHaveTextContent('준비 중인 초안이에요')
  expect(within(topic('운영자와 문의처')).getAllByText('준비 중')).toHaveLength(3)
  expect(within(topic('운영자와 문의처')).queryByRole('link')).not.toBeInTheDocument()
})

test('stays a draft when only one setting is missing', () => {
  stubOperator({ name: '시험 운영자', email: 'contact@example.com' })
  renderApp('/privacy')
  expect(screen.getByRole('note')).toBeInTheDocument()
  expect(screen.getAllByText('준비 중')).toHaveLength(1)
})

test('shows the operator, contact and effective date from the build', () => {
  stubOperator({
    name: '시험 운영자',
    email: 'contact@example.com',
    effectiveDate: '2026-12-28',
  })
  renderApp('/privacy')
  expect(screen.queryByRole('note')).not.toBeInTheDocument()
  expect(screen.getByText('시험 운영자')).toBeInTheDocument()
  expect(screen.getByRole('link', { name: 'contact@example.com' })).toHaveAttribute(
    'href',
    'mailto:contact@example.com',
  )
  expect(screen.getByText('2026년 12월 28일 (월)')).toBeInTheDocument()
})

test('opens from the bottom of the home screen and goes back', async () => {
  const router = renderApp('/')
  await userEvent.click(screen.getByRole('link', { name: '개인정보 처리방침' }))
  expect(router.state.location.pathname).toBe('/privacy')
  await userEvent.click(screen.getByRole('button', { name: '뒤로' }))
  expect(await screen.findByRole('link', { name: '개인정보 처리방침' })).toBeInTheDocument()
})

test('opens in a new window from the home form so typed values stay', async () => {
  stubApi({ 'GET /api/meetings/k3x9q2ab': () => Response.json(meetingWith()) })
  renderApp('/m/k3x9q2ab/join')
  const link = await screen.findByRole('link', { name: '개인정보 처리방침 (새 창)' })
  expect(link).toHaveAttribute('href', '/privacy')
  expect(link).toHaveAttribute('target', '_blank')
})
