import type { Plugin } from 'vite'

type BuildEnvironment = Record<string, string | undefined>

const settings = {
  VITE_OPERATOR_NAME: () => true,
  VITE_CONTACT_EMAIL: isEmailAddress,
  VITE_PRIVACY_EFFECTIVE_DATE: isCalendarDate,
}

export function findMissingSettings(environment: BuildEnvironment) {
  return Object.keys(settings).filter((name) => !environment[name]?.trim())
}

export function requireOperatorNotice(environment: BuildEnvironment) {
  const missing = findMissingSettings(environment)
  if (environment.VERCEL_ENV === 'production' && missing.length > 0) {
    throw new Error(`The production build needs ${missing.join(', ')}`)
  }
  for (const [name, isValid] of Object.entries(settings)) {
    const value = environment[name]?.trim()
    if (value && !isValid(value)) {
      throw new Error(`${name} has an invalid format`)
    }
  }
}

export function operatorNotice(environment: BuildEnvironment): Plugin {
  return {
    name: 'operator-notice',
    apply: 'build',
    configResolved({ logger }) {
      requireOperatorNotice(environment)
      const missing = findMissingSettings(environment)
      if (missing.length > 0) {
        logger.warn(`The privacy policy is built as a draft without ${missing.join(', ')}.`)
      }
    },
  }
}

function isEmailAddress(value: string) {
  return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value)
}

function isCalendarDate(value: string) {
  const midnight = new Date(`${value}T00:00:00Z`)
  return (
    /^\d{4}-\d{2}-\d{2}$/.test(value) &&
    !Number.isNaN(midnight.getTime()) &&
    midnight.toISOString().startsWith(value)
  )
}
