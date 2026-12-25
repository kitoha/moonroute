import type { HtmlTagDescriptor, Plugin } from 'vite'

type BuildEnvironment = Record<string, string | undefined>

const localHosts = ['localhost', '127.0.0.1']

export function readApiOrigin(environment: BuildEnvironment): string | null {
  const address = environment.VITE_API_BASE_URL
  const isProduction = environment.VERCEL_ENV === 'production'
  if (!address) {
    if (isProduction) {
      throw new Error('The production build needs VITE_API_BASE_URL')
    }
    return null
  }
  const url = URL.canParse(address) ? new URL(address) : null
  const isAllowedScheme =
    url?.protocol === 'https:' ||
    (url?.protocol === 'http:' && !isProduction && localHosts.includes(url.hostname))
  if (!isAllowedScheme || url?.origin !== address) {
    throw new Error(
      'VITE_API_BASE_URL must look like https://api.example.com, without a path or a trailing slash',
    )
  }
  return address
}

export function connectionPolicyTag(apiOrigin: string | null): HtmlTagDescriptor {
  return {
    tag: 'meta',
    attrs: {
      'http-equiv': 'Content-Security-Policy',
      content: ['connect-src', "'self'", apiOrigin].filter(Boolean).join(' '),
    },
    injectTo: 'head-prepend',
  }
}

export function apiServer(environment: BuildEnvironment): Plugin {
  let apiOrigin: string | null = null
  return {
    name: 'api-server',
    apply: 'build',
    configResolved() {
      apiOrigin = readApiOrigin(environment)
    },
    transformIndexHtml: () => [connectionPolicyTag(apiOrigin)],
  }
}
