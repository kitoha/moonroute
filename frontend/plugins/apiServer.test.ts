import { expect, test } from 'vitest'
import { connectionPolicyTag, readApiOrigin } from './apiServer.ts'

test('reads the server address', () => {
  const environment = { VITE_API_BASE_URL: 'https://api.example.com', VERCEL_ENV: 'production' }
  expect(readApiOrigin(environment)).toBe('https://api.example.com')
})

test.each([undefined, 'preview'])(
  'uses the address of the page when it is empty and VERCEL_ENV is %s',
  (vercelEnvironment) => {
    const environment = { VITE_API_BASE_URL: '', VERCEL_ENV: vercelEnvironment }
    expect(readApiOrigin(environment)).toBeNull()
  },
)

test.each([undefined, ''])('stops the production build when the address is %j', (address) => {
  const environment = { VITE_API_BASE_URL: address, VERCEL_ENV: 'production' }
  expect(() => readApiOrigin(environment)).toThrow('VITE_API_BASE_URL')
})

test.each([
  'api.example.com',
  '/api',
  'https://api.example.com/',
  'https://api.example.com/api',
  'https://api.example.com?a=1',
  'https://user@api.example.com',
  'https://api.example.com; script-src *',
  ' https://api.example.com',
  'http://api.example.com',
  'ftp://api.example.com',
])('rejects the address %j', (address) => {
  expect(() => readApiOrigin({ VITE_API_BASE_URL: address })).toThrow('VITE_API_BASE_URL')
})

test('allows a local server without TLS only outside production', () => {
  const environment = { VITE_API_BASE_URL: 'http://localhost:8080' }
  expect(readApiOrigin(environment)).toBe('http://localhost:8080')
  expect(() => readApiOrigin({ ...environment, VERCEL_ENV: 'production' })).toThrow()
})

test('limits connections to the page and the server', () => {
  expect(connectionPolicyTag('https://api.example.com').attrs?.content).toBe(
    "connect-src 'self' https://api.example.com",
  )
  expect(connectionPolicyTag(null).attrs?.content).toBe("connect-src 'self'")
})
