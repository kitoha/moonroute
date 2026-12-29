import { readFileSync } from 'node:fs'
import { expect, test } from 'vitest'
import { toTossDocument } from './tossScreen.ts'

const webDocument = readFileSync('index.html', 'utf8')

test('turns the page into a light toss screen without pinch zoom', () => {
  const tossDocument = toTossDocument(webDocument)
  expect(tossDocument).toContain('data-screen="toss"')
  expect(tossDocument).toContain('maximum-scale=1, user-scalable=no')
  expect(tossDocument).toContain('name="theme-color" content="#ffffff"')
  expect(tossDocument).toContain('name="color-scheme" content="light"')
})

test('fails when the page no longer has the text to replace', () => {
  expect(() => toTossDocument('<html></html>')).toThrow('index.html no longer contains')
})
