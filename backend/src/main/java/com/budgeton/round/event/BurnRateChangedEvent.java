package com.budgeton.round.event;

/**
 * 방의 소진율이 바뀌었다는 알림(EV-02 WebSocket 전송 요청).
 * 지출 변경·LIM-02·LIM-03·투표 통과·나가기에서 트랜잭션 안에서 발행하고, 커밋 뒤 RoomUpdatePublisher가 처리한다.
 */
public record BurnRateChangedEvent(Long roomId, Long roundId) {
}
