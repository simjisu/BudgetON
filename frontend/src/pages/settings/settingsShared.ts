import { useNavigate } from 'react-router'
import { ApiError } from '../../api/client'
import { useToast } from '../../components/toast/toastContext'
import type { LoginState } from '../auth/loginState'

// SET-001·002가 함께 쓰는 값과 함수 (화면 부품은 SettingsParts.tsx)

export const RETRY = '잠시 문제가 생겼어요. 다시 시도해 주세요.'

/** 로그인 만료(401)는 App.tsx가 로그인 화면으로 보내므로 화면에서 따로 오류를 보이지 않는다 */
export const isExpired = (error: unknown) => error instanceof ApiError && error.status === 401

/** 로그인 전에 로그인이 필요한 곳을 누르면: 토스트 + 로그인 화면. 로그인하면 from으로 돌아온다 */
export function useGoLogin() {
  const navigate = useNavigate()
  const toast = useToast()
  return (from: string) => {
    toast('로그인 후 이용할 수 있어요.')
    const state: LoginState = { from }
    navigate('/login', { state })
  }
}
