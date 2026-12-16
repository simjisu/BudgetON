import { Client } from '@stomp/stompjs'
import { useQueryClient } from '@tanstack/react-query'
import { fetchAuthSession } from 'aws-amplify/auth'
import { useEffect } from 'react'

/** 하트비트 10초, 끊기면 2초 뒤 새 토큰으로 다시 연결(지수님 CHL-004 규격) */
const HEARTBEAT_MS = 10_000
const RECONNECT_MS = 2_000

/**
 * CHL-004 실시간 갱신(WSK-01). 방 화면(진행 중)에 있는 동안 /topic/rooms/{roomId}를 구독하고,
 * 메시지가 오면 방 정보(ROM-03)를 다시 부른다. 메시지 안의 값은 쓰지 않는다(내 금액은 API로만).
 * 서버가 ROOM_NOT_FOUND로 거절하면(나갔거나 방이 사라짐) 다시 구독하지 않고 방 정보를 다시 불러온다.
 */
export function useRoomLive(roomId: number, enabled: boolean) {
  const queryClient = useQueryClient()

  useEffect(() => {
    if (!enabled) return
    const refresh = () => void queryClient.invalidateQueries({ queryKey: ['room', roomId] })
    const scheme = window.location.protocol === 'https:' ? 'wss' : 'ws'
    const client = new Client({
      brokerURL: `${scheme}://${window.location.host}/ws`,
      heartbeatIncoming: HEARTBEAT_MS,
      heartbeatOutgoing: HEARTBEAT_MS,
      reconnectDelay: RECONNECT_MS,
      // 연결할 때마다 최신 토큰을 붙인다(60분 뒤 끊겨도 새 토큰으로 다시 연결)
      beforeConnect: async (stomp) => {
        stomp.connectHeaders = {}
        try {
          const token = (await fetchAuthSession()).tokens?.accessToken?.toString()
          if (token) stomp.connectHeaders = { Authorization: `Bearer ${token}` }
        } catch {
          // 토큰을 못 받아도 멈추지 않는다. 토큰 없이 연결하면 서버가 UNAUTHORIZED로 끊고, 2초 뒤 다시 시도한다.
        }
      },
      onConnect: () => {
        client.subscribe(`/topic/rooms/${roomId}`, refresh)
      },
      onStompError: (frame) => {
        if (frame.headers.message === 'ROOM_NOT_FOUND') {
          void client.deactivate()
          refresh()
        }
      },
    })
    client.activate()
    return () => void client.deactivate()
  }, [roomId, enabled, queryClient])
}
