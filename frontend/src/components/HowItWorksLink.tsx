import { Link } from 'react-router'

export function HowItWorksLink({ className }: { className: string }) {
  return (
    <Link
      to="/how-it-works"
      viewTransition
      className={`flex min-h-11 items-center text-accent ${className}`}
    >
      계산 방식 보기 ›
    </Link>
  )
}
