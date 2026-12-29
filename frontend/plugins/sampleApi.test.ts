import { expect, test } from 'vitest'
import { createSampleApi, sampleMeetingCode } from './sampleApi.ts'

const noon = Date.parse('2026-12-23T12:00:00+09:00')

test('ends the sample meeting at the earliest last train', () => {
  const { body } = createSampleApi(() => noon).answer(
    'GET',
    `/api/meetings/${sampleMeetingCode}`,
    {},
  )
  expect(body).toMatchObject({
    meetDate: '2026-12-23',
    endAt: '2026-12-23T14:12:00.000Z',
    participantCount: 5,
    calculatedCount: 3,
  })
})

test('makes a meeting, adds a home and removes it', () => {
  const api = createSampleApi(() => noon)
  const created = api.answer('POST', '/api/meetings', {
    title: '동창회',
    place: { name: '잠실역' },
    meetDate: '2026-12-24',
  }).body as { code: string }
  const path = `/api/meetings/${created.code}`
  expect(api.answer('POST', `${path}/timetable`, {}).status).toBe(204)
  const joined = api.answer('POST', `${path}/participants`, {
    nickname: '민지',
    home: { label: '노원역' },
  }).body as { participantId: string }
  expect(api.answer('GET', path, {}).body).toMatchObject({ title: '동창회', participantCount: 1 })

  expect(
    api.answer('PATCH', `${path}/participants/${joined.participantId}`, { nickname: '민지B' }).body,
  ).toMatchObject({ nickname: '민지B', homeLabel: '노원역' })

  expect(api.answer('DELETE', `${path}/participants/${joined.participantId}`, {}).status).toBe(204)
  expect(api.answer('GET', path, {}).body).toMatchObject({ participantCount: 0, endAt: null })
})

test('changes and removes a meeting', () => {
  const api = createSampleApi(() => noon)
  const path = `/api/meetings/${sampleMeetingCode}`
  expect(api.answer('PATCH', path, { title: '신년회' }).body).toMatchObject({
    title: '신년회',
    placeName: '강남역',
  })
  expect(api.answer('DELETE', path, {}).status).toBe(204)
  expect(api.answer('GET', path, {}).status).toBe(404)
})

test('answers 404 for an unknown meeting', () => {
  expect(createSampleApi().answer('GET', '/api/meetings/unknown', {}).status).toBe(404)
})
