import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, test } from 'vitest'
import { problem, stubApi } from '../test/fakeApi'
import { gangnam, meetingWith, participantWith } from '../test/fixtures'
import { renderApp } from '../test/renderApp'

const code = 'k3x9q2ab'
const minji = participantWith()
const jihun = participantWith({ id: 'p-jihun', nickname: '지훈', homeLabel: '잠실역' })
const editPath = `/m/${code}/participants/p-jihun/edit`
const updateUrl = `PATCH /api/meetings/${code}/participants/p-jihun`

const handlers = {
  [`GET /api/meetings/${code}`]: () =>
    Response.json(
      meetingWith({ participantCount: 2, calculatedCount: 2, participants: [minji, jihun] }),
    ),
  'POST /api/places/search': () => Response.json({ places: [gangnam] }),
  [updateUrl]: () => Response.json(jihun),
}

const nicknameInput = () => screen.findByRole('textbox', { name: '이름' })
const save = () => userEvent.click(screen.getByRole('button', { name: '수정하기' }))

beforeEach(() => {
  localStorage.setItem(
    `moonroute:${code}`,
    JSON.stringify({ participants: [{ id: 'p-jihun', editToken: 'edit' }] }),
  )
})

test('moves my home with the edit token', async () => {
  const requests = stubApi(handlers)
  const router = renderApp(editPath)
  expect(await nicknameInput()).toHaveValue('지훈')
  expect(screen.getByRole('combobox')).toHaveAttribute('placeholder', '지금: 잠실역')
  await userEvent.type(screen.getByRole('combobox'), '강남')
  await userEvent.click(await screen.findByRole('option', { name: /강남역/ }))
  await save()
  await waitFor(() => expect(router.state.location.pathname).toBe(`/m/${code}`))
  const update = requests.find(({ url }) => url.pathname.endsWith('/p-jihun'))
  expect(update?.body).toEqual({
    nickname: '지훈',
    home: { label: '강남역', lat: 37.4979, lng: 127.0276 },
  })
  expect(update?.headers.get('X-Edit-Token')).toBe('edit')
})

test('changes only the name when the home is left empty', async () => {
  const requests = stubApi(handlers)
  renderApp(editPath)
  await userEvent.type(await nicknameInput(), 'B')
  await save()
  await waitFor(() =>
    expect(requests.find(({ url }) => url.pathname.endsWith('/p-jihun'))?.body).toEqual({
      nickname: '지훈B',
    }),
  )
})

test('does not drop a home that was typed but not chosen', async () => {
  const requests = stubApi(handlers)
  renderApp(editPath)
  await nicknameInput()
  await userEvent.type(screen.getByRole('combobox'), '강남')
  await save()
  expect(screen.getByText('검색한 뒤 목록에서 골라 주세요')).toBeInTheDocument()
  expect(requests.some(({ url }) => url.pathname.endsWith('/p-jihun'))).toBe(false)
})

test.each([
  { status: 404, errorCode: 'PARTICIPANT_NOT_FOUND', message: /이미 삭제된 입력/ },
  { status: 403, errorCode: 'FORBIDDEN', message: /권한이 없어요/ },
])('explains $errorCode', async ({ status, errorCode, message }) => {
  stubApi({ ...handlers, [updateUrl]: () => problem(status, errorCode) })
  renderApp(editPath)
  await nicknameInput()
  await save()
  expect(await screen.findByRole('alert')).toHaveTextContent(message)
})

test('does not open for an entry made in another browser', async () => {
  stubApi(handlers)
  const router = renderApp(`/m/${code}/participants/${minji.id}/edit`)
  await waitFor(() => expect(router.state.location.pathname).toBe(`/m/${code}`))
})
