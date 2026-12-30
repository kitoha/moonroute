import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test } from 'vitest'
import { connectionFailure, problem, stubApi } from '../test/fakeApi'
import { gangnam, meetingWith, participantWith } from '../test/fixtures'
import { renderApp } from '../test/renderApp'

const meetingUrl = 'GET /api/meetings/k3x9q2ab'
const joinUrl = 'POST /api/meetings/k3x9q2ab/participants'
const timetableUrl = 'POST /api/meetings/k3x9q2ab/timetable'
const minji = participantWith()

const handlers = {
  [meetingUrl]: () =>
    Response.json(meetingWith({ participantCount: 1, calculatedCount: 1, participants: [minji] })),
  'POST /api/places/search': () => Response.json({ places: [gangnam] }),
}

async function fillAndSubmit() {
  await userEvent.type(await screen.findByRole('textbox', { name: '이름' }), ' 지훈 ')
  await userEvent.type(screen.getByRole('combobox', { name: '집 근처 역이나 버스 정류장' }), '강남')
  await userEvent.click(await screen.findByRole('option', { name: /강남역/ }))
  await userEvent.click(screen.getByRole('button', { name: '내 막차 계산하기' }))
}

test('introduces the meeting and how the home location is used', async () => {
  stubApi(handlers)
  renderApp('/m/k3x9q2ab/join')
  expect(await screen.findByText('강남역 송년회')).toBeInTheDocument()
  expect(screen.getByText('12월 23일 (수) · 강남역')).toBeInTheDocument()
  expect(screen.getByText('1명이 입력했어요')).toBeInTheDocument()
  expect(
    screen.getByText(
      '집 좌표는 막차 계산에만 쓰고 저장하지 않아요. 링크가 있는 사람은 닉네임, 역·정류장 이름, 막차 경로와 시각을 볼 수 있어요.',
    ),
  ).toBeInTheDocument()
})

test('tells when nobody has entered yet', async () => {
  stubApi({ [meetingUrl]: () => Response.json(meetingWith()) })
  renderApp('/m/k3x9q2ab/join')
  expect(await screen.findByText('아직 입력한 사람이 없어요')).toBeInTheDocument()
})

test('saves the edit token and moves to the result after calculating', async () => {
  let finishCalculating = (_response: Response) => {}
  const requests = stubApi({
    ...handlers,
    [joinUrl]: () =>
      new Promise((resolve) => {
        finishCalculating = resolve
      }),
  })
  const router = renderApp('/m/k3x9q2ab/join')
  await fillAndSubmit()
  expect(screen.getByRole('button', { name: '막차 계산 중' })).toBeDisabled()
  expect(router.state.location.pathname).toBe('/m/k3x9q2ab/join')

  finishCalculating(
    Response.json(
      { participantId: 'p-jihun', editToken: 'edit', participant: participantWith() },
      { status: 201 },
    ),
  )
  await waitFor(() => expect(router.state.location.pathname).toBe('/m/k3x9q2ab'))
  expect(requests.find(({ url }) => url.pathname.endsWith('/participants'))?.body).toEqual({
    nickname: '지훈',
    home: { label: '강남역', lat: 37.4979, lng: 127.0276 },
  })
  expect(JSON.parse(localStorage.getItem('moonroute:k3x9q2ab') ?? '')).toEqual({
    participants: [{ id: 'p-jihun', editToken: 'edit' }],
  })
  expect(localStorage.getItem('moonroute:k3x9q2ab')).not.toMatch(/37\.4979|강남/)
})

test('has the timetable loaded while the home is being entered', async () => {
  const requests = stubApi({
    ...handlers,
    [timetableUrl]: () => new Response(null, { status: 204 }),
  })
  renderApp('/m/k3x9q2ab/join')
  await screen.findByRole('textbox', { name: '이름' })
  await userEvent.type(screen.getByRole('textbox', { name: '이름' }), '지훈')
  expect(requests.filter(({ url }) => url.pathname.endsWith('/timetable'))).toHaveLength(1)
})

test('calculates even when loading the timetable in advance fails', async () => {
  stubApi({
    ...handlers,
    [timetableUrl]: connectionFailure,
    [joinUrl]: () =>
      Response.json(
        { participantId: 'p-jihun', editToken: 'edit', participant: participantWith() },
        { status: 201 },
      ),
  })
  const router = renderApp('/m/k3x9q2ab/join')
  await fillAndSubmit()
  await waitFor(() => expect(router.state.location.pathname).toBe('/m/k3x9q2ab'))
})

test('requires a name and a station chosen from the list', async () => {
  const requests = stubApi(handlers)
  renderApp('/m/k3x9q2ab/join')
  const submitButton = await screen.findByRole('button', { name: '내 막차 계산하기' })
  await userEvent.click(submitButton)
  const nicknameInput = screen.getByRole('textbox', { name: '이름' })
  expect(nicknameInput).toHaveFocus()
  expect(nicknameInput).toHaveAccessibleDescription('이름을 입력해 주세요')
  await userEvent.type(nicknameInput, '지훈')
  await userEvent.type(screen.getByRole('combobox'), '강남역')
  await userEvent.click(submitButton)
  expect(screen.getByRole('combobox')).toHaveFocus()
  expect(screen.getByText('검색한 뒤 목록에서 골라 주세요')).toBeInTheDocument()
  expect(requests.filter(({ url }) => url.pathname.endsWith('/participants'))).toHaveLength(0)
})

test.each([
  { name: 'the meeting is full', response: () => problem(409, 'MEETING_FULL'), message: /30명/ },
  {
    name: 'there are too many requests',
    response: () => problem(429, 'TOO_MANY_REQUESTS'),
    message: /1분 뒤에/,
  },
  {
    name: 'calculations are crowded',
    response: () => problem(503, 'CALCULATION_BUSY'),
    message: /계산이 몰려/,
  },
  {
    name: 'the input is rejected',
    response: () => problem(400, 'INVALID_REQUEST'),
    message: /다시 확인해 주세요/,
  },
  { name: 'the connection fails', response: connectionFailure, message: /인터넷 연결/ },
])('keeps the form when $name', async ({ response, message }) => {
  stubApi({ ...handlers, [joinUrl]: response })
  renderApp('/m/k3x9q2ab/join')
  await fillAndSubmit()
  expect(await screen.findByRole('alert')).toHaveTextContent(message)
  expect(screen.getByRole('textbox', { name: '이름' })).toHaveValue(' 지훈 ')
  expect(screen.getByRole('button', { name: '내 막차 계산하기' })).toBeEnabled()
})

test('tells that the meeting ended while entering', async () => {
  stubApi({ ...handlers, [joinUrl]: () => problem(410, 'MEETING_EXPIRED') })
  renderApp('/m/k3x9q2ab/join')
  await fillAndSubmit()
  expect(await screen.findByRole('heading', { name: '끝난 모임이에요' })).toBeInTheDocument()
})

test('tells that an expired link has ended', async () => {
  stubApi({ [meetingUrl]: () => problem(410, 'MEETING_EXPIRED') })
  renderApp('/m/k3x9q2ab/join')
  expect(await screen.findByRole('heading', { name: '끝난 모임이에요' })).toBeInTheDocument()
})

test('allows viewing the result without entering a home', async () => {
  stubApi(handlers)
  const router = renderApp('/m/k3x9q2ab/join')
  await userEvent.click(await screen.findByRole('link', { name: '입력 없이 결과 보기' }))
  expect(router.state.location.pathname).toBe('/m/k3x9q2ab')
  expect(router.state.location.state).toEqual({ viewsWithoutHome: true })
})

test('suggests another name without blocking when the name is taken', async () => {
  const requests = stubApi({ ...handlers, [joinUrl]: connectionFailure })
  renderApp('/m/k3x9q2ab/join')
  await userEvent.type(await screen.findByRole('textbox', { name: '이름' }), '민지')
  expect(screen.getByText(/이미 ‘민지’ 님이 있어요.*‘민지B’처럼/)).toBeInTheDocument()
  await userEvent.type(screen.getByRole('combobox'), '강남')
  await userEvent.click(await screen.findByRole('option', { name: /강남역/ }))
  await userEvent.click(screen.getByRole('button', { name: '내 막차 계산하기' }))
  await screen.findByRole('alert')
  expect(requests.some(({ url }) => url.pathname.endsWith('/participants'))).toBe(true)
})

test('leads to editing when the same name was entered in this browser', async () => {
  localStorage.setItem(
    'moonroute:k3x9q2ab',
    JSON.stringify({ participants: [{ id: minji.id, editToken: 'edit' }] }),
  )
  stubApi(handlers)
  renderApp('/m/k3x9q2ab/join')
  await userEvent.type(await screen.findByRole('textbox', { name: '이름' }), '민지')
  expect(screen.getByRole('link', { name: '입력한 집 수정하기' })).toHaveAttribute(
    'href',
    `/m/k3x9q2ab/participants/${minji.id}/edit`,
  )
})
