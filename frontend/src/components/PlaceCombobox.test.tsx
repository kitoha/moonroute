import { QueryClientProvider } from '@tanstack/react-query'
import { act, fireEvent, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { useState } from 'react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import type { Place } from '../api/places'
import { createQueryClient } from '../lib/queryClient'
import { connectionFailure, stubApi } from '../test/fakeApi'
import { gangnam, gangnamGu } from '../test/fixtures'
import { PlaceCombobox } from './PlaceCombobox'

beforeEach(() => {
  vi.useFakeTimers({ shouldAdvanceTime: true })
})

afterEach(() => {
  vi.useRealTimers()
})

function PlaceForm() {
  const [place, setPlace] = useState<Place | null>(null)
  return (
    <>
      <PlaceCombobox
        label="모임 장소"
        placeholder="역 이름"
        selectedPlace={place}
        onSelect={setPlace}
        error={null}
      />
      <output>{place ? `선택: ${place.name}` : '선택 없음'}</output>
    </>
  )
}

function renderCombobox() {
  render(
    <QueryClientProvider client={createQueryClient({ retryDelay: 0 })}>
      <PlaceForm />
    </QueryClientProvider>,
  )
  return {
    user: userEvent.setup({ advanceTimers: vi.advanceTimersByTime }),
    input: screen.getByRole('combobox', { name: '모임 장소' }),
  }
}

function passTime(milliseconds: number) {
  return act(() => vi.advanceTimersByTimeAsync(milliseconds))
}

test('searches once after typing stops', async () => {
  const requests = stubApi({
    'POST /api/places/search': () => Response.json({ places: [gangnam] }),
  })
  const { input } = renderCombobox()
  fireEvent.change(input, { target: { value: '강' } })
  await passTime(200)
  fireEvent.change(input, { target: { value: '강남' } })
  await passTime(250)
  expect(requests).toHaveLength(0)
  await passTime(100)
  expect(requests).toHaveLength(1)
  expect(requests[0]?.body).toEqual({ query: '강남' })
  expect(requests[0]?.url.search).toBe('')
  expect(await screen.findByRole('option', { name: /강남역/ })).toBeInTheDocument()
})

test('marks a station that cannot be calculated before and after choosing it', async () => {
  const munsan = { ...gangnam, name: '문산역', description: '경의중앙선', supported: false }
  stubApi({ 'POST /api/places/search': () => Response.json({ places: [munsan] }) })
  const { user, input } = renderCombobox()
  await user.type(input, '문산')
  await user.click(await screen.findByRole('option', { name: /문산역.*아직 계산 안 됨/ }))
  expect(screen.getByText(/이 역의 노선은 아직 계산하지 못해요/)).toBeInTheDocument()
})

test('tells that a GTX station is not supported', async () => {
  stubApi({
    'POST /api/places/search': () =>
      Response.json({ places: [gangnam], unsupportedStations: ['동탄역'] }),
  })
  const { user, input } = renderCombobox()
  await user.type(input, '동탄')
  expect(await screen.findByRole('note')).toHaveTextContent('동탄역(GTX-A)은 아직 지원하지 않아요')
})

test('ignores a late response for an earlier keyword', async () => {
  const respondTo = new Map<string, (places: Place[]) => void>()
  stubApi({
    'POST /api/places/search': ({ body }) =>
      new Promise((resolve) => {
        const { query } = body as { query: string }
        respondTo.set(query, (places) => resolve(Response.json({ places })))
      }),
  })
  const { input } = renderCombobox()
  fireEvent.change(input, { target: { value: '강남' } })
  await passTime(350)
  fireEvent.change(input, { target: { value: '강남구' } })
  await passTime(350)
  respondTo.get('강남구')?.([gangnamGu])
  await screen.findByRole('option', { name: /강남구청역/ })
  respondTo.get('강남')?.([gangnam])
  await passTime(50)
  expect(screen.getAllByRole('option')).toHaveLength(1)
  expect(screen.getByRole('option')).toHaveTextContent('강남구청역')
})

test('selects with the keyboard', async () => {
  stubApi({ 'POST /api/places/search': () => Response.json({ places: [gangnam, gangnamGu] }) })
  const { user, input } = renderCombobox()
  await user.type(input, '강남')
  await screen.findAllByRole('option')
  expect(input).toHaveAttribute('aria-expanded', 'true')
  await user.keyboard('{ArrowDown}{ArrowDown}')
  const secondOption = screen.getByRole('option', { name: /강남구청역/ })
  expect(secondOption).toHaveAttribute('aria-selected', 'true')
  expect(input).toHaveAttribute('aria-activedescendant', secondOption.id)
  await user.keyboard('{Enter}')
  expect(screen.getByText('선택: 강남구청역')).toBeInTheDocument()
  expect(input).toHaveValue('강남구청역')
  expect(input).toHaveAttribute('aria-expanded', 'false')
})

test('wraps to the last option when moving up first', async () => {
  stubApi({ 'POST /api/places/search': () => Response.json({ places: [gangnam, gangnamGu] }) })
  const { user, input } = renderCombobox()
  await user.type(input, '강남')
  await screen.findAllByRole('option')
  await user.keyboard('{ArrowUp}')
  expect(screen.getByRole('option', { name: /강남구청역/ })).toHaveAttribute(
    'aria-selected',
    'true',
  )
})

test('does not select while Korean text is being composed', async () => {
  stubApi({ 'POST /api/places/search': () => Response.json({ places: [gangnam] }) })
  const { user, input } = renderCombobox()
  await user.type(input, '강남')
  await screen.findByRole('option')
  await user.keyboard('{ArrowDown}')
  fireEvent.keyDown(input, { key: 'Enter', isComposing: true })
  expect(screen.getByText('선택 없음')).toBeInTheDocument()
})

test('selects with a tap and clears the choice when the text changes', async () => {
  stubApi({ 'POST /api/places/search': () => Response.json({ places: [gangnam] }) })
  const { user, input } = renderCombobox()
  await user.type(input, '강남')
  await user.click(await screen.findByRole('option', { name: /강남역/ }))
  expect(screen.getByText('선택: 강남역')).toBeInTheDocument()
  await user.type(input, '1')
  expect(screen.getByText('선택 없음')).toBeInTheDocument()
})

test('closes the list with Escape', async () => {
  stubApi({ 'POST /api/places/search': () => Response.json({ places: [gangnam] }) })
  const { user, input } = renderCombobox()
  await user.type(input, '강남')
  await screen.findByRole('option')
  await user.keyboard('{Escape}')
  expect(screen.queryByRole('option')).not.toBeInTheDocument()
})

test('tells when no station matches', async () => {
  stubApi({ 'POST /api/places/search': () => Response.json({ places: [] }) })
  const { user, input } = renderCombobox()
  await user.type(input, '없는역')
  expect(
    await screen.findByText(
      '찾는 곳이 없어요. 주소 대신 잠실역처럼 역이나 버스 정류장 이름으로 검색해 주세요',
    ),
  ).toBeInTheDocument()
})

test('searches again after a failure', async () => {
  let isServerUp = false
  stubApi({
    'POST /api/places/search': () =>
      isServerUp ? Response.json({ places: [gangnam] }) : connectionFailure(),
  })
  const { user, input } = renderCombobox()
  await user.type(input, '강남')
  const retryButton = await screen.findByRole('button', { name: '다시 검색' })
  isServerUp = true
  await user.click(retryButton)
  expect(await screen.findByRole('option', { name: /강남역/ })).toBeInTheDocument()
})

test('opens the list again when the field is tapped after leaving without a choice', async () => {
  stubApi({
    'POST /api/places/search': () => Response.json({ places: [gangnam, gangnamGu] }),
  })
  const { user, input } = renderCombobox()
  await user.type(input, '강남')
  await screen.findByRole('option', { name: /강남역/ })
  await user.click(document.body)
  expect(screen.queryByRole('option')).not.toBeInTheDocument()

  await user.click(input)
  await user.click(await screen.findByRole('option', { name: /강남역/ }))
  expect(screen.getByText('선택: 강남역')).toBeInTheDocument()

  await user.click(document.body)
  await user.click(input)
  expect(screen.queryByRole('option')).not.toBeInTheDocument()
})

test('moves the field to the top so that the keyboard does not cover the list', async () => {
  stubApi({
    'POST /api/places/search': () => Response.json({ places: [gangnam] }),
  })
  const { user, input } = renderCombobox()
  await user.type(input, '강남')
  await screen.findByRole('option', { name: /강남역/ })
  expect(Element.prototype.scrollIntoView).toHaveBeenCalledWith({ block: 'start' })
})
