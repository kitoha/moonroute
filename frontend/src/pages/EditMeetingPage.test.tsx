import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, test } from 'vitest'
import { problem, stubApi } from '../test/fakeApi'
import { gangnam, meetingWith, participantWith } from '../test/fixtures'
import { renderApp } from '../test/renderApp'

const code = 'k3x9q2ab'
const editPath = `/m/${code}/edit`
const meetingPath = `/api/meetings/${code}`
const emptyMeeting = meetingWith({ title: '송년회' })
const enteredMeeting = meetingWith({
  participantCount: 1,
  calculatedCount: 1,
  participants: [participantWith()],
})

const handlers = {
  [`GET ${meetingPath}`]: () => Response.json(emptyMeeting),
  'POST /api/places/search': () => Response.json({ places: [gangnam] }),
  [`PATCH ${meetingPath}`]: () => Response.json({ ...emptyMeeting, title: '신년회' }),
  [`DELETE ${meetingPath}`]: () => new Response(null, { status: 204 }),
}

const save = () => userEvent.click(screen.getByRole('button', { name: '저장하기' }))
const titleInput = () => screen.findByRole('textbox', { name: '모임 이름' })

beforeEach(() => {
  localStorage.setItem(
    `moonroute:${code}`,
    JSON.stringify({ ownerToken: 'owner', participants: [] }),
  )
})

test('changes the name, place and date while nobody has entered', async () => {
  const requests = stubApi(handlers)
  const router = renderApp(editPath)
  await userEvent.clear(await titleInput())
  await userEvent.type(await titleInput(), '신년회')
  await userEvent.type(screen.getByRole('combobox', { name: '모임 장소' }), '강남')
  await userEvent.click(await screen.findByRole('option', { name: /강남역/ }))
  await save()
  await waitFor(() => expect(router.state.location.pathname).toBe(`/m/${code}`))
  const update = requests.find(({ method }) => method === 'PATCH')
  expect(update?.body).toEqual({
    title: '신년회',
    meetDate: '2026-12-23',
    place: { name: '강남역', lat: 37.4979, lng: 127.0276 },
  })
  expect(update?.headers.get('X-Owner-Token')).toBe('owner')
})

test('changes only the name after someone has entered', async () => {
  const requests = stubApi({
    ...handlers,
    [`GET ${meetingPath}`]: () => Response.json(enteredMeeting),
  })
  renderApp(editPath)
  await userEvent.type(await titleInput(), '!')
  expect(screen.queryByRole('combobox')).not.toBeInTheDocument()
  expect(screen.getByText(/장소와 날짜는 바꿀 수 없어요/)).toBeInTheDocument()
  await save()
  await waitFor(() =>
    expect(requests.find(({ method }) => method === 'PATCH')?.body).toEqual({
      title: '강남역 송년회!',
    }),
  )
})

test('explains when someone enters a home while the host is editing', async () => {
  let hasEntered = false
  stubApi({
    ...handlers,
    [`GET ${meetingPath}`]: () => Response.json(hasEntered ? enteredMeeting : emptyMeeting),
    [`PATCH ${meetingPath}`]: () => {
      hasEntered = true
      return problem(409, 'MEETING_HAS_PARTICIPANTS')
    },
  })
  renderApp(editPath)
  await titleInput()
  await save()
  expect(await screen.findByRole('alert')).toHaveTextContent(/방금 집을 입력한 사람이 있어/)
  await waitFor(() => expect(screen.queryByRole('combobox')).not.toBeInTheDocument())
})

test('removes the meeting only after confirming', async () => {
  const requests = stubApi(handlers)
  const router = renderApp(editPath)
  await titleInput()
  await userEvent.click(screen.getByRole('button', { name: '모임 삭제' }))
  expect(screen.getByRole('dialog', { name: '모임을 삭제할까요?' })).toBeInTheDocument()
  expect(requests.some(({ method }) => method === 'DELETE')).toBe(false)
  await userEvent.click(screen.getByRole('button', { name: '삭제하기' }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/'))
  expect(requests.find(({ method }) => method === 'DELETE')?.headers.get('X-Owner-Token')).toBe(
    'owner',
  )
  expect(localStorage.getItem(`moonroute:${code}`)).toBeNull()
})

test('opens only for the host', async () => {
  localStorage.clear()
  stubApi(handlers)
  const router = renderApp(editPath)
  await waitFor(() => expect(router.state.location.pathname).toBe(`/m/${code}`))
  expect(screen.queryByRole('link', { name: /모임 수정/ })).not.toBeInTheDocument()
})
