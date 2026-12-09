import { useNavigate } from 'react-router'
import NotFoundPage from '../pages/status/NotFoundPage'

/** 등록되지 않은 주소 → CMM-009 */
export default function NotFoundRoute() {
  const navigate = useNavigate()
  return <NotFoundPage onGoHome={() => navigate('/')} />
}
