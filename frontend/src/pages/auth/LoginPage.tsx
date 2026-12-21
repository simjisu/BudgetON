import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import type { FormEvent } from 'react'
import { Link, useLocation, useNavigate } from 'react-router'
import { clearSession, isWrongCredentials, login } from '../../api/authApi'
import { ApiError } from '../../api/client'
import { getMe, ME_QUERY_KEY, registerMe } from '../../api/userApi'
import { useToast } from '../../components/toast/toastContext'
import type { MeResponse } from '../../types/user'
import { safeReturnPath } from './loginState'
import type { LoginState } from './loginState'

const WRONG = '아이디(이메일) 또는 비밀번호가 맞지 않아요. 다시 확인해 주세요.'
const RETRY = '잠시 문제가 생겼어요. 다시 시도해 주세요.'

/** 로그인한 회원의 내 정보. 처음 로그인이라 아직 등록 전이면 가입 등록(USR-01)을 부른 뒤 받는다 */
async function loadMe(): Promise<MeResponse> {
  try {
    return await getMe()
  } catch (error) {
    if (error instanceof ApiError && error.code === 'USER_NOT_REGISTERED') return registerMe()
    throw error
  }
}

type Fields = { email: string; password: string; keep: boolean }

/** SYS-001 로그인 */
export default function LoginPage() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const toast = useToast()
  const state = (useLocation().state ?? {}) as LoginState
  const inviteReturn = safeReturnPath(state.from).startsWith('/join/')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [keep, setKeep] = useState(false)
  const [emailError, setEmailError] = useState('')
  const [passwordError, setPasswordError] = useState('')
  const [formError, setFormError] = useState('')

  const loginMutation = useMutation({
    mutationFn: async ({ email, password, keep }: Fields) => {
      const step = await login(email, password, keep)
      if (step !== 'DONE') return { step, me: null }
      return { step, me: await loadMe() }
    },
    onSuccess: ({ step, me }) => {
      if (step === 'CONFIRM_SIGN_UP') {
        navigate('/signup/verify', { state: { email: email.trim(), from: state.from } })
        return
      }
      if (me === null) {
        setFormError(RETRY)
        void clearSession()
        return
      }
      // 이전 사용자·둘러보기 때 불러 둔 화면 데이터를 지우고 새 사용자로 시작한다
      queryClient.clear()
      queryClient.setQueryData(ME_QUERY_KEY, me)
      toast(`${me.name} 님, 반가워요`)
      navigate(safeReturnPath(state.from), { replace: true })
    },
    onError: (error) => {
      if (isWrongCredentials(error)) {
        setEmailError(WRONG)
        setPassword('')
        return
      }
      // Cognito 로그인은 됐는데 내 정보·가입 등록에 실패하면 로그인 정보를 지우고 다시 시도하게 한다
      setFormError(RETRY)
      void clearSession()
    },
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    setEmailError('')
    setPasswordError('')
    setFormError('')
    const trimmed = email.trim()
    if (!trimmed || !password) {
      if (!trimmed) setEmailError('아이디(이메일)를 입력해 주세요')
      if (!password) setPasswordError('비밀번호를 입력해 주세요')
      return
    }
    loginMutation.mutate({ email: trimmed, password, keep })
  }

  const input =
    'h-[50px] w-full rounded-xl border border-line bg-surface px-4 text-[15px] text-fg outline-none focus:border-accent focus:ring-[3px] focus:ring-accent-soft'

  return (
    <div className="min-h-full bg-bg">
      <header className="flex h-[68px] items-center border-b border-line px-10">
        <Link to="/" className="text-[24px] font-bold tracking-[-.5px] text-fg no-underline">
          <b className="text-accent">Budget</b>:ON
        </Link>
        <Link
          to="/"
          className="ml-auto flex h-[38px] items-center gap-1.5 rounded-[19px] border border-line bg-surface px-4 text-[14px] font-bold text-fg no-underline"
        >
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
            <path d="M3 11l9-7 9 7" />
            <path d="M5 10v10h14V10" />
          </svg>
          홈으로
        </Link>
      </header>
      <main className="mx-auto w-[min(548px,calc(100%-32px))] pt-[60px] pb-16">
        <form onSubmit={submit} noValidate className="rounded-3xl border border-line bg-surface px-11 pt-10 pb-9 shadow-card">
          <h1 className="m-0 mb-2 text-[32px] font-bold tracking-[-.8px]">로그인</h1>
          <p className="m-0 mb-[30px] text-[15px] text-muted">아이디(이메일)와 비밀번호로 로그인해 주세요.</p>
          {state.expired && (
            <div className="-mt-3.5 mb-[22px] rounded-xl bg-warn-soft px-3.5 py-3 text-[12px]">
              로그인이 만료됐어요. 다시 로그인해 주세요. 로그인하면 보던 화면으로 돌아가요.
            </div>
          )}
          {inviteReturn && (
            <div className="-mt-3.5 mb-[22px] rounded-xl bg-accent-soft px-3.5 py-3 text-[12px]">
              초대 링크로 들어왔어요. 로그인하면 바로 챌린지 참여 여부를 물어봐요.
            </div>
          )}
          <div className="mb-[18px]">
            <label htmlFor="liEmail" className="mb-2 block text-[14px] font-bold">아이디 (이메일)</label>
            <input
              id="liEmail"
              type="email"
              autoComplete="username"
              className={input}
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              aria-invalid={emailError !== ''}
            />
            {emailError && <p className="m-0 mt-[7px] text-[13px] text-danger">{emailError}</p>}
          </div>
          <div className="mb-[18px]">
            <label htmlFor="liPw" className="mb-2 block text-[14px] font-bold">비밀번호</label>
            <input
              id="liPw"
              type="password"
              autoComplete="current-password"
              className={input}
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              aria-invalid={passwordError !== ''}
            />
            {passwordError && <p className="m-0 mt-[7px] text-[13px] text-danger">{passwordError}</p>}
          </div>
          <label className="mt-1 mb-3 flex cursor-pointer items-center gap-2.5 text-[14px]">
            <input type="checkbox" className="size-5 accent-accent" checked={keep} onChange={(e) => setKeep(e.target.checked)} />
            로그인 상태 유지
            <span className="ml-1 text-[12px] text-muted">체크하면 30일 동안 유지돼요</span>
          </label>
          <p className="m-0 min-h-[18px] text-[13px] text-danger" role="alert">{formError}</p>
          <button
            type="submit"
            disabled={loginMutation.isPending}
            className="mt-1.5 h-[54px] w-full rounded-[27px] border-0 bg-btn text-[17px] font-bold text-btn-fg disabled:opacity-60"
          >
            로그인
          </button>
          <nav className="mt-[22px] flex justify-center gap-4 text-[14px] text-muted">
            <Link to="/find-id" className="text-muted no-underline">아이디 찾기</Link>
            <span>|</span>
            <Link to="/find-password" className="text-muted no-underline">비밀번호 찾기</Link>
            <span>|</span>
            <Link to="/signup" state={{ from: state.from }} className="font-bold text-accent no-underline">회원가입</Link>
          </nav>
        </form>
      </main>
    </div>
  )
}
