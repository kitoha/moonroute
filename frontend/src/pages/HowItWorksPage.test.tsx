import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test } from 'vitest'
import { stubApi } from '../test/fakeApi'
import { meetingWith, participantWith } from '../test/fixtures'
import { renderApp } from '../test/renderApp'

test('explains the rules used by the calculation', () => {
  renderApp('/how-it-works')
  expect(document.title).toBe('계산 방식 · 막차 계산기')
  expect(
    screen.getByRole('heading', { name: '가장 먼저 떠나는 사람 기준이에요' }),
  ).toBeInTheDocument()
  expect(screen.getByText(/가장 빠른 길보다 30분 넘게 더 걸리면/)).toBeInTheDocument()
  expect(screen.getByText(/직선거리 1.5km 안이면 걸어서 갈 수 있다고 보고/)).toBeInTheDocument()
  expect(screen.getByText('걷는 시간 + 여유 5분')).toBeInTheDocument()
  expect(screen.getByText('걷는 시간 + 여유 2분')).toBeInTheDocument()
  expect(screen.getByText(/출발 전에 지도 앱에서 확인하세요/)).toBeInTheDocument()
})

test('says that only the subway is calculated and which lines are not', () => {
  renderApp('/how-it-works')
  expect(screen.getByRole('heading', { name: '지금은 지하철만 계산해요' })).toBeInTheDocument()
  expect(screen.getByText('버스와 심야버스는 계산에 넣지 않아요.')).toBeInTheDocument()
  const unsupported = within(screen.getByRole('list', { name: '아직 계산하지 못하는 노선' }))
  expect(unsupported.getAllByRole('listitem').map((item) => item.textContent)).toEqual([
    '경의중앙선',
    '인천 2호선',
    '에버라인',
    'GTX-A',
  ])
})

test('opens from the home screen and goes back there', async () => {
  const router = renderApp('/')
  expect(document.body).not.toHaveTextContent('버스')
  await userEvent.click(screen.getByRole('link', { name: '계산 방식 보기 ›' }))
  expect(router.state.location.pathname).toBe('/how-it-works')
  await userEvent.click(screen.getByRole('button', { name: '뒤로' }))
  expect(await screen.findByRole('link', { name: '계산 방식 보기 ›' })).toBeInTheDocument()
  expect(router.state.location.pathname).toBe('/')
})

test('returns to the result without asking for a home again', async () => {
  const minji = participantWith()
  stubApi({
    'GET /api/meetings/k3x9q2ab': () =>
      Response.json(meetingWith({ endAt: minji.deadlineAt, participants: [minji] })),
  })
  const router = renderApp({ pathname: '/m/k3x9q2ab', state: { viewsWithoutHome: true } })
  await userEvent.click(await screen.findByRole('link', { name: '계산 방식 보기 ›' }))
  await userEvent.click(screen.getByRole('button', { name: '뒤로' }))
  expect(await screen.findByRole('heading', { name: '참석자 막차' })).toBeInTheDocument()
  expect(router.state.location.pathname).toBe('/m/k3x9q2ab')
})

test('goes home when opened directly', async () => {
  const router = renderApp('/how-it-works')
  await userEvent.click(screen.getByRole('button', { name: '뒤로' }))
  expect(router.state.location.pathname).toBe('/')
})
