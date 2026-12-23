import { BackendStatus } from '../components/BackendStatus'

export function HomePage() {
  return (
    <>
      <h1 className="font-bold text-3xl text-moon">막차 계산기</h1>
      <p className="mt-3 mb-10 text-lg text-white/70 leading-relaxed">
        모두가 막차를 탈 수 있는
        <br />
        모임 종료 시각을 알려드려요
      </p>
      <BackendStatus />
    </>
  )
}
