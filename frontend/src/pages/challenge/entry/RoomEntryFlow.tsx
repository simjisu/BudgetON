import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router'
import { createRoom, joinRoom, previewByRoom } from '../../../api/roomApi'
import { useToast } from '../../../components/toast/toastContext'
import type { JoinPreview } from '../../../types/room'
import { INCOME_TOP } from '../public/searchQuery'
import CreateRoomModal from './CreateRoomModal'
import { newDraft } from './roomDraft'
import type { RoomDraft } from './roomDraft'
import { RETRY } from './entryText'
import InviteCodeModal from './InviteCodeModal'
import JoinConfirmModal from './JoinConfirmModal'
import MyLimitModal from './MyLimitModal'

/** 어디서 시작하는지: 방 만들기(CHL-102), 초대 코드(CHL-104), 공개방 참여하기(JON-02 → CHL-105) */
export type EntryStart =
  | { kind: 'create'; draft?: Partial<RoomDraft> }
  | { kind: 'code' }
  | { kind: 'publicRoom'; roomId: number }

type Step =
  | { step: 'create'; draft: RoomDraft }
  | { step: 'createLimit'; draft: RoomDraft }
  | { step: 'code' }
  | { step: 'publicRoom'; roomId: number }
  | { step: 'confirm'; preview: JoinPreview; fromCode: boolean }
  | { step: 'joinLimit'; preview: JoinPreview; fromCode: boolean }

function firstStep(start: EntryStart): Step {
  switch (start.kind) {
    case 'create':
      return { step: 'create', draft: newDraft(start.draft) }
    case 'code':
      return { step: 'code' }
    case 'publicRoom':
      return { step: 'publicRoom', roomId: start.roomId }
  }
}

type RoomEntryFlowProps = {
  start: EntryStart
  /** 만들기·참여 없이 닫았을 때 */
  onClose: () => void
  /** 만들기·참여가 끝났을 때(방 화면으로 가기 직전). 없으면 onClose를 부른다 */
  onFinish?: () => void
}

/** 방 만들기·참여 팝업 흐름. 끝나면 방 화면(/rooms/{roomId})으로 간다. */
export default function RoomEntryFlow({ start, onClose, onFinish }: RoomEntryFlowProps) {
  const [s, setS] = useState<Step>(() => firstStep(start))
  const navigate = useNavigate()
  const toast = useToast()
  const queryClient = useQueryClient()

  const finish = (roomId: number, message: string) => {
    void queryClient.invalidateQueries({ queryKey: ['publicRooms'] })
    // 공개방 참여 확인을 방 화면(/rooms/{roomId})에서 띄웠으면 그 화면을 다시 불러온다.
    void queryClient.invalidateQueries({ queryKey: ['room', roomId] })
    const done = onFinish ?? onClose
    done()
    toast(message)
    navigate(`/rooms/${roomId}`)
  }

  switch (s.step) {
    case 'create':
      return <CreateRoomModal initial={s.draft} onClose={onClose} onNext={(draft) => setS({ step: 'createLimit', draft })} />
    case 'createLimit': {
      const { draft } = s
      const fixed = draft.limitMethod === 'FIXED'
      const range = draft.roomType === 'PUBLIC' && !fixed
      return (
        <MyLimitModal
          mode="make"
          room={{
            name: draft.name,
            limitMethod: draft.limitMethod,
            fixedLimit: fixed ? Number(draft.fixedLimit) : null,
            incomeMin: range ? draft.incomeMin : null,
            incomeMax: range ? Math.min(draft.incomeMax, INCOME_TOP) : null,
          }}
          submit={(myLimit) =>
            createRoom({
              name: draft.name,
              roomType: draft.roomType,
              limitMethod: draft.limitMethod,
              fixedLimit: fixed ? Number(draft.fixedLimit) : null,
              incomeMin: range ? draft.incomeMin : null,
              incomeMax: range ? draft.incomeMax : null,
              capacity: draft.capacity,
              startDate: draft.startDate,
              tags: draft.tags,
              rules: draft.rules,
              myLimit,
            })
          }
          onDone={(roomId) => finish(roomId, draft.roomType === 'PUBLIC' ? '공개방을 만들었어요' : '방을 만들었어요')}
          onBack={() => setS({ step: 'create', draft })}
          onClose={onClose}
        />
      )
    }
    case 'code':
      return <InviteCodeModal onClose={onClose} onPreview={(preview) => setS({ step: 'confirm', preview, fromCode: true })} />
    case 'publicRoom':
      return (
        <PublicRoomPreview
          roomId={s.roomId}
          onClose={onClose}
          onLoaded={(preview) => setS({ step: 'confirm', preview, fromCode: false })}
        />
      )
    case 'confirm':
      return (
        <JoinConfirmModal
          preview={s.preview}
          backText={s.fromCode ? '코드 다시 입력' : '취소'}
          onBack={s.fromCode ? () => setS({ step: 'code' }) : onClose}
          onJoin={() => setS({ step: 'joinLimit', preview: s.preview, fromCode: s.fromCode })}
          onClose={onClose}
        />
      )
    case 'joinLimit': {
      const { preview, fromCode } = s
      return (
        <MyLimitModal
          mode="join"
          room={preview}
          submit={(myLimit) => joinRoom(preview.roomId, { inviteCode: preview.inviteCode, myLimit })}
          onDone={(roomId) => finish(roomId, `${preview.name}에 참여했어요`)}
          onBack={() => setS({ step: 'confirm', preview, fromCode })}
          onClose={onClose}
        />
      )
    }
  }
}

/** JON-02로 공개방 정보를 불러온 뒤 참여 확인을 연다. 불러오지 못하면 안내하고 닫는다. */
function PublicRoomPreview({ roomId, onLoaded, onClose }: {
  roomId: number
  onLoaded: (preview: JoinPreview) => void
  onClose: () => void
}) {
  const toast = useToast()
  const { data, isError } = useQuery({ queryKey: ['joinPreview', roomId], queryFn: () => previewByRoom(roomId) })
  useEffect(() => {
    if (data) onLoaded(data)
  }, [data, onLoaded])
  useEffect(() => {
    if (isError) {
      toast(RETRY)
      onClose()
    }
  }, [isError, toast, onClose])
  return null
}
