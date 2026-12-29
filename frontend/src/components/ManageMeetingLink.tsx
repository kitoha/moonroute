import { Link } from 'react-router'

export function ManageMeetingLink({ code }: { code: string }) {
  return (
    <Link
      to={`/m/${code}/edit`}
      viewTransition
      className="flex min-h-11 items-center self-center px-4 text-[15px] text-accent"
    >
      모임 수정·삭제 ›
    </Link>
  )
}
