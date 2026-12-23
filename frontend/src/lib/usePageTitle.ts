import { useEffect } from 'react'

const serviceName = '막차 계산기'

export function usePageTitle(pageTitle?: string) {
  useEffect(() => {
    document.title = pageTitle ? `${pageTitle} · ${serviceName}` : serviceName
  }, [pageTitle])
}
