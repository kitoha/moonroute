import { fireEvent, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { connectionFailure, problem, stubApi } from '../test/fakeApi'
import { gangnam, meetingWith } from '../test/fixtures'
import { renderApp } from '../test/renderApp'

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'], now: new Date('2026-12-23T15:30:00Z') })
})

afterEach(() => {
  vi.useRealTimers()
})

const searchHandler = {
  'POST /api/places/search': () => Response.json({ places: [gangnam] }),
}

async function fillTitleAndPlace() {
  await userEvent.type(screen.getByRole('textbox', { name: '모임 이름' }), ' 강남역 송년회 ')
  await userEvent.type(screen.getByRole('combobox', { name: '모임 장소' }), '강남')
  await userEvent.click(await screen.findByRole('option', { name: /강남역/ }))
}

const submit = () => userEvent.click(screen.getByRole('button', { name: '링크 만들기' }))

test('creates a meeting for today in Korea and opens the share screen', async () => {
  const requests = stubApi({
    ...searchHandler,
    'POST /api/meetings': () =>
      Response.json({ code: 'k3x9q2ab', ownerToken: 'owner' }, { status: 201 }),
    'GET /api/meetings/k3x9q2ab': () => Response.json(meetingWith({ meetDate: '2026-12-24' })),
  })
  const router = renderApp('/new')
  expect(screen.getByRole('radio', { name: '오늘 12.24 (목)' })).toBeChecked()
  await fillTitleAndPlace()
  await submit()
  expect(await screen.findByRole('heading', { name: '모임이 만들어졌어요.' })).toBeInTheDocument()
  expect(router.state.location.pathname).toBe('/m/k3x9q2ab/share')
  expect(requests.find(({ url }) => url.pathname === '/api/meetings')?.body).toEqual({
    title: '강남역 송년회',
    place: { name: '강남역', lat: 37.4979, lng: 127.0276 },
    meetDate: '2026-12-24',
  })
  expect(JSON.parse(localStorage.getItem('moonroute:k3x9q2ab') ?? '')).toEqual({
    ownerToken: 'owner',
    participants: [],
  })
})

test('requires a place chosen from the list', async () => {
  const requests = stubApi(searchHandler)
  renderApp('/new')
  await userEvent.type(screen.getByRole('textbox', { name: '모임 이름' }), '송년회')
  const placeInput = screen.getByRole('combobox', { name: '모임 장소' })
  await userEvent.type(placeInput, '강남역')
  await submit()
  expect(placeInput).toHaveFocus()
  expect(placeInput).toHaveAccessibleDescription('검색한 뒤 목록에서 장소를 골라 주세요')
  expect(requests.filter(({ url }) => url.pathname === '/api/meetings')).toHaveLength(0)
})

test('requires a title', async () => {
  stubApi({})
  renderApp('/new')
  await submit()
  const titleInput = screen.getByRole('textbox', { name: '모임 이름' })
  expect(titleInput).toHaveFocus()
  expect(titleInput).toHaveAccessibleDescription('모임 이름을 입력해 주세요')
})

test('sends another date within the allowed range', async () => {
  const requests = stubApi({
    ...searchHandler,
    'POST /api/meetings': () => problem(400, 'INVALID_REQUEST'),
  })
  renderApp('/new')
  await fillTitleAndPlace()
  await userEvent.click(screen.getByRole('radio', { name: '다른 날' }))
  const dateInput = screen.getByLabelText('모임 날짜')
  expect(dateInput).toHaveAttribute('min', '2026-12-23')
  expect(dateInput).toHaveAttribute('max', '2027-12-24')
  await submit()
  expect(screen.getByText('어제부터 1년 뒤까지의 날짜를 골라 주세요')).toBeInTheDocument()
  fireEvent.change(dateInput, { target: { value: '2027-01-02' } })
  await submit()
  expect(await screen.findByRole('alert')).toHaveTextContent('입력한 내용을 다시 확인해 주세요.')
  expect(requests.at(-1)?.body).toMatchObject({ meetDate: '2027-01-02' })
})

test('sends tomorrow', async () => {
  const requests = stubApi({
    ...searchHandler,
    'POST /api/meetings': () => problem(400, 'INVALID_REQUEST'),
  })
  renderApp('/new')
  await fillTitleAndPlace()
  await userEvent.click(screen.getByRole('radio', { name: '내일' }))
  await submit()
  await screen.findByRole('alert')
  expect(requests.at(-1)?.body).toMatchObject({ meetDate: '2026-12-25' })
})

test('keeps the input and allows another try when the connection fails', async () => {
  stubApi({ ...searchHandler, 'POST /api/meetings': connectionFailure })
  renderApp('/new')
  await fillTitleAndPlace()
  await submit()
  expect(await screen.findByRole('alert')).toHaveTextContent('모임을 만들지 못했어요.')
  expect(screen.getByRole('combobox', { name: '모임 장소' })).toHaveValue('강남역')
  expect(screen.getByRole('button', { name: '링크 만들기' })).toBeEnabled()
})

test.each([
  {
    name: 'no more meetings can be made today',
    code: 'DAILY_MEETING_LIMIT',
    message: '오늘 만들 수 있는 모임이 다 찼어요. 내일 다시 만들어 주세요.',
  },
  {
    name: 'there are too many requests',
    code: 'TOO_MANY_REQUESTS',
    message: '요청이 너무 많아요. 1분 뒤에 다시 시도해 주세요.',
  },
])('tells when to try again when $name', async ({ code, message }) => {
  stubApi({ ...searchHandler, 'POST /api/meetings': () => problem(429, code) })
  renderApp('/new')
  await fillTitleAndPlace()
  await submit()
  expect(await screen.findByRole('alert')).toHaveTextContent(message)
  expect(screen.getByRole('textbox', { name: '모임 이름' })).toHaveValue(' 강남역 송년회 ')
})
