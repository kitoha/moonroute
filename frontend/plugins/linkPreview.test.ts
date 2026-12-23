import { readFileSync } from 'node:fs'
import { expect, test } from 'vitest'
import { linkPreviewTags, readSiteOrigin } from './linkPreview.ts'

function previewProperties(siteUrl: string | undefined) {
  return Object.fromEntries(
    linkPreviewTags(readSiteOrigin(siteUrl)).map(({ attrs }) => [attrs?.property, attrs?.content]),
  )
}

test('uses an absolute image address when the site address is given', () => {
  expect(previewProperties('https://preview.example/')).toEqual({
    'og:type': 'website',
    'og:title': '우리 모임 막차 계산기',
    'og:description': '내 집만 입력하면 몇 시까지 놀 수 있는지 알려줘요',
    'og:image': 'https://preview.example/og-image.png',
    'og:image:width': '1200',
    'og:image:height': '630',
    'og:image:alt': '밤하늘의 달과 막차 계산기 이름',
  })
})

test.each([undefined, '', '  '])('leaves the image out when the site address is %j', (siteUrl) => {
  expect(Object.keys(previewProperties(siteUrl))).toEqual(['og:type', 'og:title', 'og:description'])
})

test.each([
  'preview.example',
  '/moonroute',
  'ftp://preview.example',
  'https://preview.example/app',
  'https://preview.example/?a=1',
])('rejects the site address %s', (siteUrl) => {
  expect(() => readSiteOrigin(siteUrl)).toThrow('SITE_URL')
})

test('ships a 1200 by 630 PNG image', () => {
  const image = readFileSync('public/og-image.png')
  expect(image.subarray(1, 4).toString()).toBe('PNG')
  expect([image.readUInt32BE(16), image.readUInt32BE(20)]).toEqual([1200, 630])
})
