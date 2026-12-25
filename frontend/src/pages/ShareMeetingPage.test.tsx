import { act, fireEvent, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, test, vi } from 'vitest'
import { connectionFailure, problem, stubApi } from '../test/fakeApi'
import { meetingWith } from '../test/fixtures'
import { renderApp } from '../test/renderApp'

const writeText = vi.fn()

function stubNavigator(share?: () => Promise<void>) {
  vi.stubGlobal('navigator', {
    userAgent: 'test',
    clipboard: { writeText },
    ...(share ? { share } : {}),
  })
}

function openSharePage() {
  stubApi({ 'GET /api/meetings/k3x9q2ab': () => Response.json(meetingWith()) })
  renderApp('/m/k3x9q2ab/share')
  return screen.findByRole('heading', { name: '모임이 만들어졌어요.' })
}

beforeEach(() => {
  writeText.mockReset().mockResolvedValue(undefined)
})

function click(name: string) {
  fireEvent.click(screen.getByRole('button', { name }))
}

test('shows the meeting and how long the link works', async () => {
  stubNavigator()
  await openSharePage()
  expect(screen.getByRole('heading', { name: '강남역 송년회' })).toBeInTheDocument()
  expect(screen.getByText('12월 23일 (수) · 강남역')).toBeInTheDocument()
  expect(screen.getByText('평일 시간표로 계산해요')).toBeInTheDocument()
  expect(screen.getByText('링크는 모임 날짜 이틀 뒤까지 열려요.')).toBeInTheDocument()
})

test('leads the host to enter their own home', async () => {
  stubNavigator()
  await openSharePage()
  expect(screen.getByRole('link', { name: '나도 집 입력하기' })).toHaveAttribute(
    'href',
    '/m/k3x9q2ab/join',
  )
})

test('hides the share button where sharing is not supported', async () => {
  stubNavigator()
  await openSharePage()
  expect(screen.queryByRole('button', { name: '공유하기' })).not.toBeInTheDocument()
  click('복사')
  expect(writeText).toHaveBeenCalledWith(`${window.location.origin}/m/k3x9q2ab`)
  expect(await screen.findByText('링크를 복사했어요.')).toBeInTheDocument()
})

test('tells when copying fails', async () => {
  writeText.mockRejectedValue(new DOMException('denied', 'NotAllowedError'))
  stubNavigator()
  await openSharePage()
  click('복사')
  expect(await screen.findByText(/복사하지 못했어요/)).toBeInTheDocument()
})

describe('where sharing is supported', () => {
  test('opens the share sheet with the result link', async () => {
    const share = vi.fn().mockResolvedValue(undefined)
    stubNavigator(share)
    await openSharePage()
    expect(screen.getByRole('button', { name: '복사' })).toBeInTheDocument()
    click('공유하기')
    expect(share).toHaveBeenCalledWith(
      expect.objectContaining({ url: `${window.location.origin}/m/k3x9q2ab` }),
    )
  })

  test('stays quiet when the share sheet is dismissed', async () => {
    stubNavigator(vi.fn().mockRejectedValue(new DOMException('closed', 'AbortError')))
    await openSharePage()
    await act(async () => click('공유하기'))
    expect(screen.getByRole('status')).toBeEmptyDOMElement()
  })

  test('suggests copying when the share sheet does not open', async () => {
    stubNavigator(vi.fn().mockRejectedValue(new DOMException('denied', 'NotAllowedError')))
    await openSharePage()
    click('공유하기')
    expect(await screen.findByText(/공유 창을 열지 못했어요/)).toBeInTheDocument()
  })
})

describe('when the meeting cannot be shown', () => {
  test('tells that the meeting has ended', async () => {
    stubApi({ 'GET /api/meetings/k3x9q2ab': () => problem(410, 'MEETING_EXPIRED') })
    renderApp('/m/k3x9q2ab/share')
    expect(await screen.findByRole('heading', { name: '끝난 모임이에요' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: '새 모임 만들기' })).toHaveAttribute('href', '/new')
  })

  test('tells that a missing meeting may have been erased', async () => {
    const requests = stubApi({
      'GET /api/meetings/k3x9q2ab': () => problem(404, 'MEETING_NOT_FOUND'),
    })
    renderApp('/m/k3x9q2ab/share')
    expect(
      await screen.findByRole('heading', { name: '모임을 찾을 수 없어요' }),
    ).toBeInTheDocument()
    expect(screen.getByText(/이틀 뒤가 지난 모임은 지워져요/)).toBeInTheDocument()
    expect(requests).toHaveLength(1)
  })

  test('loads again after a connection failure', async () => {
    let isServerUp = false
    stubApi({
      'GET /api/meetings/k3x9q2ab': () =>
        isServerUp ? Response.json(meetingWith()) : connectionFailure(),
    })
    renderApp('/m/k3x9q2ab/share')
    const retryButton = await screen.findByRole('button', { name: '다시 시도' })
    isServerUp = true
    await userEvent.click(retryButton)
    expect(await screen.findByRole('heading', { name: '강남역 송년회' })).toBeInTheDocument()
  })
})
