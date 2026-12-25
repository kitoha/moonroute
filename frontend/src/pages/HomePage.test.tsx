import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, test } from 'vitest'
import { renderApp } from '../test/renderApp'

test('explains how the home location is used', () => {
  renderApp('/')
  expect(
    screen.getByText(
      '집 좌표는 막차 계산에만 쓰고 저장하지 않아요. 링크가 있는 사람은 닉네임, 역·정류장 이름, 막차 경로와 시각을 볼 수 있어요.',
    ),
  ).toBeInTheDocument()
})

test('links every start button to the meeting form', () => {
  renderApp('/')
  const startLinks = [
    ...screen.getAllByRole('link', { name: '모임 만들기' }),
    screen.getByRole('link', { name: '시작하기' }),
  ]
  expect(startLinks).toHaveLength(3)
  for (const link of startLinks) {
    expect(link).toHaveAttribute('href', '/new')
  }
})

test('does not promise features that do not exist', () => {
  renderApp('/')
  expect(document.body).not.toHaveTextContent(/카카오톡|실시간|서버에 연결/)
})

test('returns home from an unknown address', async () => {
  renderApp('/unknown')
  expect(document.title).toBe('페이지를 찾을 수 없어요 · 막차 계산기')
  await userEvent.click(screen.getByRole('link', { name: '처음으로' }))
  expect(await screen.findByRole('heading', { level: 1 })).toHaveTextContent(
    '오늘 몇 시까지놀 수 있을까.',
  )
  expect(document.title).toBe('막차 계산기')
})
