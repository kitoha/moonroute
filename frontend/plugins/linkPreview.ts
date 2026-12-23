import type { HtmlTagDescriptor, Plugin } from 'vite'

const imagePath = '/og-image.png'

export function readSiteOrigin(siteUrl: string | undefined): string | null {
  const trimmed = siteUrl?.trim()
  if (!trimmed) {
    return null
  }
  const url = URL.canParse(trimmed) ? new URL(trimmed) : null
  const isWebOrigin =
    (url?.protocol === 'https:' || url?.protocol === 'http:') && url.href === `${url.origin}/`
  if (!url || !isWebOrigin) {
    throw new Error('SITE_URL must be an address without a path, starting with https://')
  }
  return url.origin
}

export function linkPreviewTags(siteOrigin: string | null): HtmlTagDescriptor[] {
  const properties: Record<string, string> = {
    'og:type': 'website',
    'og:title': '우리 모임 막차 계산기',
    'og:description': '내 집만 입력하면 몇 시까지 놀 수 있는지 알려줘요',
    ...(siteOrigin && {
      'og:image': `${siteOrigin}${imagePath}`,
      'og:image:width': '1200',
      'og:image:height': '630',
      'og:image:alt': '밤하늘의 달과 막차 계산기 이름',
    }),
  }
  return Object.entries(properties).map(([property, content]) => ({
    tag: 'meta',
    attrs: { property, content },
    injectTo: 'head',
  }))
}

export function linkPreview(siteUrl: string | undefined): Plugin {
  const siteOrigin = readSiteOrigin(siteUrl)
  return {
    name: 'link-preview',
    configResolved({ command, logger }) {
      if (command === 'build' && !siteOrigin) {
        logger.warn('SITE_URL is empty, so the link preview is built without an image.')
      }
    },
    transformIndexHtml: () => linkPreviewTags(siteOrigin),
  }
}
