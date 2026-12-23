import { Link } from 'react-router'

export function NotFoundPage() {
  return (
    <>
      <h1 className="font-bold text-2xl">페이지를 찾을 수 없어요</h1>
      <p className="mt-3 mb-10 text-white/70">주소가 맞는지 확인해 주세요.</p>
      <Link
        to="/"
        viewTransition
        className="flex h-14 items-center justify-center rounded-2xl bg-moon font-semibold text-night transition-transform duration-150 motion-safe:active:scale-[0.98]"
      >
        처음으로
      </Link>
    </>
  )
}
