import { expect, test } from 'vitest'
import { findMissingSettings, requireOperatorNotice } from './operatorNotice.ts'

const completeSettings = {
  VITE_OPERATOR_NAME: '시험 운영자',
  VITE_CONTACT_EMAIL: 'contact@example.com',
  VITE_PRIVACY_EFFECTIVE_DATE: '2026-12-28',
}
const settingNames = Object.keys(completeSettings)

test.each(settingNames)('stops the production build when %s is empty', (name) => {
  for (const emptyValue of [undefined, '', '  ']) {
    const environment = { ...completeSettings, VERCEL_ENV: 'production', [name]: emptyValue }
    expect(() => requireOperatorNotice(environment)).toThrow(name)
  }
})

test('accepts a production build with every setting', () => {
  expect(() =>
    requireOperatorNotice({ ...completeSettings, VERCEL_ENV: 'production' }),
  ).not.toThrow()
})

test.each([undefined, 'preview', 'development'])(
  'lets a build with VERCEL_ENV %s go on without the settings',
  (vercelEnvironment) => {
    const environment = { VERCEL_ENV: vercelEnvironment }
    expect(() => requireOperatorNotice(environment)).not.toThrow()
    expect(findMissingSettings(environment)).toEqual(settingNames)
  },
)

test.each([
  ['VITE_CONTACT_EMAIL', 'contact'],
  ['VITE_CONTACT_EMAIL', 'contact@example'],
  ['VITE_PRIVACY_EFFECTIVE_DATE', '2026.12.28'],
  ['VITE_PRIVACY_EFFECTIVE_DATE', '2026-02-30'],
  ['VITE_PRIVACY_EFFECTIVE_DATE', '2026-13-01'],
])('rejects %s with the value %s in every build', (name, value) => {
  expect(() => requireOperatorNotice({ ...completeSettings, [name]: value })).toThrow(name)
})
