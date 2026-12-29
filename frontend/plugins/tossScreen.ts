import type { Plugin } from 'vite'

const replacements = [
  ['<html lang="ko">', '<html lang="ko" data-screen="toss">'],
  ['viewport-fit=cover', 'viewport-fit=cover, maximum-scale=1, user-scalable=no'],
  ['name="theme-color" content="#000000"', 'name="theme-color" content="#ffffff"'],
  ['name="color-scheme" content="dark"', 'name="color-scheme" content="light"'],
] as const

export function toTossDocument(html: string) {
  return replacements.reduce((document, [webText, tossText]) => {
    if (!document.includes(webText)) {
      throw new Error(`index.html no longer contains ${webText}`)
    }
    return document.replace(webText, tossText)
  }, html)
}

export function tossScreen(mode: string): Plugin {
  return {
    name: 'toss-screen',
    transformIndexHtml: {
      order: 'pre',
      handler: (html) => (mode === 'toss' ? toTossDocument(html) : html),
    },
  }
}
