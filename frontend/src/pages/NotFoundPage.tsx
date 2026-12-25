import { Link } from 'react-router'
import { primaryButton } from '../components/buttonStyles'
import { MessageScreen } from '../components/MessageScreen'

export function NotFoundPage() {
  return (
    <MessageScreen title="페이지를 찾을 수 없어요" description="주소가 맞는지 확인해 주세요.">
      <Link to="/" viewTransition className={primaryButton}>
        처음으로
      </Link>
    </MessageScreen>
  )
}
