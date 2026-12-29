import { act, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, test, vi } from 'vitest'
import { saveOwnerToken } from '../lib/meetingAccess'
import { readRecentMeetings } from '../lib/recentMeetings'
import { stubApi } from '../test/fakeApi'
import { gangnam, meetingWith } from '../test/fixtures'
import { renderApp } from '../test/renderApp'

beforeEach(() => {
  vi.stubEnv('MODE', 'toss')
  return () => vi.unstubAllEnvs()
})

test('leaves the service name and the back button to the toss top bar', () => {
  renderApp('/')
  expect(screen.queryByText('moonroute')).not.toBeInTheDocument()
  expect(screen.queryByRole('link', { name: '시작하기' })).not.toBeInTheDocument()
  expect(screen.getAllByRole('button', { name: '뒤로' })).toHaveLength(1)
})

test('does not promise that the link opens without an app', () => {
  renderApp('/')
  expect(document.body).not.toHaveTextContent('앱 설치 없이')
  expect(screen.getByRole('link', { name: '사용 방법 보기' })).toHaveAttribute('href', '#steps')
})

test.each(['/new', '/how-it-works', '/privacy'])(
  'shows only the toss back button on %s',
  (path) => {
    renderApp(path)
    expect(screen.getAllByRole('button', { name: '뒤로' })).toHaveLength(1)
    expect(screen.queryByRole('link', { name: '뒤로' })).not.toBeInTheDocument()
  },
)

test('has no close button of its own on the share screen', async () => {
  stubApi({ 'GET /api/meetings/k3x9q2ab': () => Response.json(meetingWith()) })
  renderApp('/m/k3x9q2ab/share')
  await screen.findByRole('heading', { name: '모임이 만들어졌어요.' })
  expect(screen.queryByRole('link', { name: '닫기' })).not.toBeInTheDocument()
})

test('keeps the typed home while the privacy policy is open', async () => {
  stubApi({
    'GET /api/meetings/k3x9q2ab': () => Response.json(meetingWith()),
    'POST /api/places/search': () => Response.json({ places: [gangnam] }),
  })
  renderApp('/m/k3x9q2ab/join')
  await userEvent.type(await screen.findByLabelText('이름'), '민지')
  await userEvent.type(screen.getByRole('combobox'), '강남')
  await userEvent.click(await screen.findByRole('option', { name: /강남역/ }))

  await userEvent.click(screen.getByRole('link', { name: '개인정보 처리방침' }))
  await screen.findByRole('heading', { name: '막차 계산에 필요한 것만 받아요' })
  await userEvent.click(screen.getByRole('button', { name: '뒤로' }))

  expect(await screen.findByLabelText('이름')).toHaveValue('민지')
  expect(screen.getByRole('combobox')).toHaveValue('강남역')
  expect(screen.getByText('2호선 · 신분당선')).toBeInTheDocument()
})

const openMeeting = meetingWith({ expiresAt: '2999-01-01T00:00:00Z' })

test('opens a meeting made here again from the home screen', async () => {
  stubApi({ 'GET /api/meetings/k3x9q2ab': () => Response.json(openMeeting) })
  saveOwnerToken('k3x9q2ab', 'owner')
  const router = renderApp('/m/k3x9q2ab/share')
  await screen.findByRole('heading', { name: '모임이 만들어졌어요.' })

  await act(() => router.navigate('/'))
  await userEvent.click(await screen.findByRole('link', { name: /강남역 송년회/ }))

  expect(await screen.findByText('집을 입력하면 막차 시각을 계산해요.')).toBeInTheDocument()
})

test('does not list a meeting that was only looked at', async () => {
  stubApi({ 'GET /api/meetings/k3x9q2ab': () => Response.json(openMeeting) })
  renderApp('/m/k3x9q2ab/share')
  await screen.findByRole('heading', { name: '모임이 만들어졌어요.' })
  expect(readRecentMeetings()).toEqual([])
})

test('records no recent meetings on the web', async () => {
  vi.stubEnv('MODE', 'test')
  stubApi({ 'GET /api/meetings/k3x9q2ab': () => Response.json(openMeeting) })
  saveOwnerToken('k3x9q2ab', 'owner')
  renderApp('/m/k3x9q2ab/share')
  await screen.findByRole('heading', { name: '모임이 만들어졌어요.' })
  expect(readRecentMeetings()).toEqual([])
})
