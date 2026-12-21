import { useEffect, useRef, useState } from 'react'
import type { ChangeEvent, ReactNode } from 'react'
import { useNavigate } from 'react-router'
import { ApiError } from '../../api/client'
import { useResetProfileImage, useUpdateProfile, useUploadProfileImage } from '../../api/settingApi'
import { useMe } from '../../api/userApi'
import { useToast } from '../../components/toast/toastContext'
import type { MeResponse } from '../../types/user'
import PasswordChangeModal from '../auth/PasswordChangeModal'
import ErrorPage from '../status/ErrorPage'
import { BTN, BTN_SM, CHIP, ERR, GHOST, INPUT, INPUT_FIXED, LABEL, PRIMARY, SKELETON } from '../home/styles'
import { Avatar, PageHead } from './SettingsParts'
import { isExpired, RETRY, useGoLogin } from './settingsShared'

const NAME_REQUIRED = '이름을 입력해 주세요'
const PHONE_CHECK = '전화번호를 확인해 주세요'
const PHONE_DUPLICATED = '이미 다른 계정에서 쓰는 전화번호예요'
/** API 설계서 USR-03: 하이픈·공백을 뺀 숫자가 ^01\d{8,9}$ */
const PHONE = /^01\d{8,9}$/
/** 프로필 사진은 10MiB까지(서버 한도와 같다). 정확히 10MiB는 올릴 수 있다 */
const MAX_IMAGE_BYTES = 10 * 1024 * 1024
/** 05_에러코드 INVALID_IMAGE */
const IMAGE_INVALID = '10MB 이하 사진만 올릴 수 있어요'

type Errors = { nickname?: string; name?: string; phone?: string; form?: string }

/** 입력란 하나(레퍼런스 f(): .label·.input·.err·안내 문구) */
function Field(props: { id: string; label: ReactNode; error?: string; note?: string; children: ReactNode }) {
  return (
    <div>
      <label className={LABEL} htmlFor={props.id}>
        {props.label}
      </label>
      {props.children}
      <div className={`${ERR} mt-1`} id={`${props.id}Err`}>
        {props.error}
      </div>
      {props.note && <div className="mt-1.5 text-[12px] text-muted">{props.note}</div>}
    </div>
  )
}

/** 서버 입력란 오류(fieldErrors) → 화면 문구 */
function serverErrors(error: ApiError): Errors {
  const errors: Errors = {}
  for (const f of error.fieldErrors) {
    if (f.field === 'phone') errors.phone = f.code === 'PHONE_DUPLICATED' ? PHONE_DUPLICATED : PHONE_CHECK
    else if (f.field === 'name') errors.name = f.code === 'TOO_LONG' ? f.message : NAME_REQUIRED
    else if (f.field === 'nickname') errors.nickname = f.message
  }
  return errors
}

function ProfileForm({ me }: { me: MeResponse }) {
  const navigate = useNavigate()
  const toast = useToast()
  const mutation = useUpdateProfile()
  const resetImage = useResetProfileImage()
  const uploadImage = useUploadProfileImage()
  const fileInput = useRef<HTMLInputElement>(null)
  const [nickname, setNickname] = useState(me.nickname ?? '')
  const [name, setName] = useState(me.name)
  const [phone, setPhone] = useState(me.phone)
  const [errors, setErrors] = useState<Errors>({})
  const [passwordOpen, setPasswordOpen] = useState(false)
  const busy = mutation.isPending
  // 저장·사진 변경·기본 이미지로가 겹치면 늦게 온 응답이 옛 사진을 되살려 보일 수 있어, 하나가 끝날 때까지 서로 막는다
  const blocked = busy || resetImage.isPending || uploadImage.isPending

  function save() {
    const body = { nickname: nickname.trim(), name: name.trim(), phone: phone.trim() }
    if (!body.name) return setErrors({ name: NAME_REQUIRED })
    if (!PHONE.test(body.phone.replace(/[-\s]/g, ''))) return setErrors({ phone: PHONE_CHECK })
    setErrors({})
    mutation.mutate(body, {
      onSuccess: () => {
        toast('프로필을 저장했어요')
        navigate('/settings')
      },
      onError: (e) => {
        if (isExpired(e)) return
        const fields = e instanceof ApiError ? serverErrors(e) : {}
        setErrors(Object.keys(fields).length > 0 ? fields : { form: RETRY })
      },
    })
  }

  /** 고른 파일을 바로 올린다. 입력 중인 값은 그대로 두고 사진만 바꾼다 */
  function changeImage(e: ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0]
    e.target.value = '' // 같은 파일을 다시 골라도 onChange가 불리게 비운다
    if (!file) return
    if (file.size > MAX_IMAGE_BYTES) return toast(IMAGE_INVALID)
    uploadImage.mutate(file, {
      onSuccess: () => toast('프로필 사진을 바꿨어요 · 챌린지 방에도 바로 반영돼요'),
      onError: (error) => {
        if (isExpired(error)) return
        toast(error instanceof ApiError && error.code === 'INVALID_IMAGE' ? IMAGE_INVALID : RETRY)
      },
    })
  }

  /** 입력 중인 값은 그대로 두고 사진만 바꾼다 */
  function toDefaultImage() {
    resetImage.mutate(undefined, {
      onSuccess: () => toast('기본 이미지로 바꿨어요 · 챌린지 방에도 바로 반영돼요'),
      onError: (e) => {
        if (!isExpired(e)) toast(RETRY)
      },
    })
  }

  return (
    <div className="flex w-full max-w-[640px] flex-col gap-[18px] self-center rounded-[18px] border border-line bg-surface px-[34px] py-[30px] shadow-card">
      <div className="flex items-center gap-5">
        <Avatar url={me.profileImageUrl} size={96} iconSize={44} />
        <div className="flex flex-col gap-2">
          <b>프로필 사진</b>
          <div className="flex items-center gap-2">
            <input
              ref={fileInput}
              type="file"
              aria-label="프로필 사진 파일"
              accept="image/jpeg,image/png,image/webp"
              hidden
              onChange={changeImage}
            />
            <button
              type="button"
              className={`${BTN_SM} ${GHOST}`}
              disabled={blocked}
              onClick={() => fileInput.current?.click()}
            >
              {uploadImage.isPending ? '올리는 중…' : '사진 변경'}
            </button>
            <button
              type="button"
              className={`${BTN_SM} ${GHOST}`}
              disabled={me.profileImageUrl === null || blocked}
              onClick={toDefaultImage}
            >
              기본 이미지로
            </button>
          </div>
          <span className="text-[12px] text-muted">JPG·PNG·WEBP, 10MB 이하 · 정사각형으로 잘라 저장돼요</span>
        </div>
      </div>
      <Field
        id="pfName"
        label={
          <>
            닉네임 <span className="font-normal text-muted">(선택)</span>
          </>
        }
        error={errors.nickname}
        note="챌린지 방에서 다른 참여자에게 보이는 이름이에요 · 12자까지"
      >
        <input
          id="pfName"
          className={INPUT}
          value={nickname}
          maxLength={12}
          placeholder="비우면 이름으로 표시"
          onChange={(e) => setNickname(e.target.value)}
        />
      </Field>
      <Field id="pfReal" label="이름" error={errors.name}>
        <input
          id="pfReal"
          className={INPUT}
          value={name}
          maxLength={20}
          aria-invalid={errors.name !== undefined}
          onChange={(e) => setName(e.target.value)}
        />
      </Field>
      <div>
        <span className={LABEL}>아이디 (이메일)</span>
        <div className={INPUT_FIXED}>{me.email}</div>
        <div className="mt-1.5 text-[12px] text-muted">아이디는 바꿀 수 없어요</div>
      </div>
      <Field id="pfPhone" label="전화번호" error={errors.phone} note="아이디 찾기에 쓰여요">
        <input
          id="pfPhone"
          className={INPUT}
          value={phone}
          inputMode="tel"
          aria-invalid={errors.phone !== undefined}
          onChange={(e) => setPhone(e.target.value)}
        />
      </Field>
      <div className={ERR} role="alert">
        {errors.form}
      </div>
      <div className="flex gap-2.5">
        <button type="button" className={`${BTN} ${GHOST} flex-1`} disabled={busy} onClick={() => navigate('/settings')}>
          취소
        </button>
        <button type="button" className={`${BTN} ${PRIMARY} flex-1`} disabled={blocked} onClick={save}>
          {busy ? '저장하는 중…' : '저장'}
        </button>
      </div>
      {/* 저장이 끝나면 화면이 옮겨져 열어 둔 팝업이 사라지므로, 처리하는 동안에는 열지 못하게 막는다 */}
      <button
        type="button"
        className="self-center border-0 bg-transparent p-0 text-[12px] font-medium text-muted disabled:cursor-not-allowed disabled:opacity-45"
        disabled={blocked}
        onClick={() => setPasswordOpen(true)}
      >
        비밀번호는 '비밀번호 변경'에서 바꿀 수 있어요 ›
      </button>
      {passwordOpen && <PasswordChangeModal onClose={() => setPasswordOpen(false)} />}
    </div>
  )
}

/** SET-002 프로필 수정 (로그인 필요. 로그인 전에 들어오면 로그인 화면으로 보내고, 로그인하면 이 화면으로 돌아온다) */
export default function ProfileEditPage() {
  const navigate = useNavigate()
  const goLogin = useGoLogin()
  const me = useMe()
  const sentToLogin = useRef(false)
  const guest = me.data === null

  useEffect(() => {
    if (guest && !sentToLogin.current) {
      sentToLogin.current = true
      goLogin('/settings/profile')
    }
  }, [guest, goLogin])

  if (me.isError) return <ErrorPage onRetry={() => void me.refetch()} />

  return (
    <>
      <div className="flex items-center">
        <button type="button" className={CHIP} onClick={() => navigate('/settings')}>
          ← 설정
        </button>
      </div>
      <PageHead title="프로필 수정" lead="다른 참여자에게는 프로필 사진과 닉네임만 보여요" />
      {me.data ? (
        <ProfileForm key={me.data.userId} me={me.data} />
      ) : (
        <div className={`${SKELETON} h-[560px] w-full max-w-[640px] self-center`} />
      )}
    </>
  )
}
