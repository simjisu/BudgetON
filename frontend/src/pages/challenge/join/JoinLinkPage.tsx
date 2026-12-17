import { useQuery } from '@tanstack/react-query'
import { Navigate, useLocation, useNavigate, useParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { previewByCode } from '../../../api/roomApi'
import { useMe } from '../../../api/userApi'
import type { LoginState } from '../../auth/loginState'
import ErrorPage from '../../status/ErrorPage'
import JoinBlockedModal from '../entry/JoinBlockedModal'
import RoomEntryFlow from '../entry/RoomEntryFlow'
import { LINK_BLOCK_TEXT } from '../entry/entryText'
import ChallengeHomePage from '../home/ChallengeHomePage'

const CODE = /^[A-Z0-9]{6}$/

/**
 * CHL-009 초대 링크로 들어옴 (/join/:code). 챌린지 홈 위에 팝업을 띄운다.
 * 로그인 전이면 로그인 화면으로 보내고, 로그인(또는 가입·인증) 뒤 이 주소로 돌아온다.
 * 참여할 수 있으면 참여 확인(CHL-105), 없으면 참여할 수 없는 링크(CHL-106).
 */
export default function JoinLinkPage() {
  const navigate = useNavigate()
  const location = useLocation()
  const code = (useParams().code ?? '').toUpperCase()
  const validCode = CODE.test(code)
  const me = useMe()
  const preview = useQuery({
    queryKey: ['joinPreview', 'code', code],
    queryFn: () => previewByCode(code),
    enabled: validCode && !!me.data,
    // 참여한 뒤 뒤로 가기로 다시 오면 '이미 참여 중'이 보이도록, 지난 결과를 남기지 않고 매번 새로 묻는다
    gcTime: 0,
  })

  // 로그인이 만료되면(401) App.tsx가 만료 안내를 들고 로그인 화면으로 옮긴다. 그때 또 보내면 안내가 지워지므로 보내지 않는다
  if (me.data === null && window.location.pathname !== '/login') {
    const state: LoginState = { from: location.pathname }
    return <Navigate to="/login" replace state={state} />
  }
  if (me.isError) return <ErrorPage onRetry={() => void me.refetch()} />

  const notFound = preview.error instanceof ApiError && preview.error.code === 'INVITE_CODE_NOT_FOUND'
  if (preview.error && !notFound) return <ErrorPage onRetry={() => void preview.refetch()} />

  // 닫으면 챌린지 홈으로. 뒤로 가기로 이 링크에 다시 오지 않게 바꿔 넣는다
  const goHome = () => navigate('/challenges', { replace: true })
  const p = preview.data
  // 모양이 틀린 코드와 없는 코드는 지난 링크와 같은 문구(레퍼런스)
  let layer = null
  if (!validCode || notFound) layer = <JoinBlockedModal text={LINK_BLOCK_TEXT.CODE_EXPIRED} onClose={goHome} />
  else if (p && !p.joinable) {
    layer = <JoinBlockedModal text={LINK_BLOCK_TEXT[p.blockReason ?? 'CODE_EXPIRED']} onClose={goHome} />
  } else if (p) {
    // 참여하면 RoomEntryFlow가 방 화면으로 옮기므로, 끝났을 때는 따로 이동하지 않는다
    layer = <RoomEntryFlow start={{ kind: 'link', preview: p }} onClose={goHome} onFinish={() => {}} />
  }

  return (
    <>
      <ChallengeHomePage />
      {layer}
    </>
  )
}
