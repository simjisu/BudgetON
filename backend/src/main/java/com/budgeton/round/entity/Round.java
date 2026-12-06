package com.budgeton.round.entity;

import com.budgeton.common.entity.BaseCreatedEntity;
import com.budgeton.room.entity.Room;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 회차(30일) */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "rounds")
public class Round extends BaseCreatedEntity {

	/** 종료일 = 시작일 + 29일 */
	private static final int LAST_DAY_OFFSET = 29;

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "room_id")
	private Room room;

	private int roundNo;
	private LocalDate startDate;
	private LocalDate endDate;

	/** DB 타입이 CHAR(6)이다. 공개방은 null */
	@JdbcTypeCode(SqlTypes.CHAR)
	@Column(length = 6)
	private String inviteCode;

	@Enumerated(EnumType.STRING)
	private JudgeStatus judgeStatus;

	private Boolean teamSuccess;
	private Short targetCount;
	private Short successCount;
	private OffsetDateTime judgedAt;

	/** 1회차 */
	public static Round first(Room room, LocalDate startDate, String inviteCode) {
		return create(room, 1, startDate, inviteCode);
	}

	/** 다음 회차. 시작일 = 이전 종료일 + 1 */
	public static Round next(Round prev, String inviteCode) {
		return create(prev.room, prev.roundNo + 1, prev.endDate.plusDays(1), inviteCode);
	}

	private static Round create(Room room, int roundNo, LocalDate startDate, String inviteCode) {
		Round round = new Round();
		round.room = room;
		round.roundNo = roundNo;
		round.startDate = startDate;
		round.endDate = startDate.plusDays(LAST_DAY_OFFSET);
		round.inviteCode = inviteCode;
		round.judgeStatus = JudgeStatus.PENDING;
		return round;
	}

	/** PENDING → JUDGING */
	public void startJudging() {
		this.judgeStatus = JudgeStatus.JUDGING;
	}

	/** JUDGING → JUDGED */
	public void judged(boolean teamSuccess, short targetCount, short successCount, OffsetDateTime now) {
		this.teamSuccess = teamSuccess;
		this.targetCount = targetCount;
		this.successCount = successCount;
		this.judgeStatus = JudgeStatus.JUDGED;
		this.judgedAt = now;
	}

	/** 시연 '이 기간 종료하기': 종료일 = 어제, 시작일 = 어제 − 29일 */
	public void moveEndToYesterday(LocalDate today) {
		this.endDate = today.minusDays(1);
		this.startDate = endDate.minusDays(LAST_DAY_OFFSET);
	}

}
