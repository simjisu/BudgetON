package com.budgeton.round.entity;

import com.budgeton.common.enums.Category;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.user.entity.User;
import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 회차별 개인 결과. 확정한 뒤에는 다시 계산하지 않는다. */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "round_results")
public class RoundResult {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "round_id")
	private Round round;

	/** 탈퇴하면 null → '(탈퇴한 사용자)' */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "user_id")
	private User user;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "member_id")
	private RoomMember member;

	@Enumerated(EnumType.STRING)
	@Column(name = "result")
	private ResultType result;

	private Long limitAmount;
	private Long spentAmount;

	@Column(precision = 8, scale = 2)
	private BigDecimal burnRate;

	private OffsetDateTime decidedAt;
	private OffsetDateTime popupSeenAt;

	@OneToMany(mappedBy = "result", cascade = CascadeType.ALL, orphanRemoval = true)
	private List<RoundResultCategory> categories = new ArrayList<>();

	/** 판정 결과. 카테고리별 지출은 addCategory로 넣는다. */
	public static RoundResult judged(Round round, RoomMember member, ResultType result, long limitAmount,
			long spentAmount, BigDecimal burnRate, OffsetDateTime now) {
		RoundResult roundResult = new RoundResult();
		roundResult.round = round;
		roundResult.user = member.getUser();
		roundResult.member = member;
		roundResult.result = result;
		roundResult.limitAmount = limitAmount;
		roundResult.spentAmount = spentAmount;
		roundResult.burnRate = burnRate;
		roundResult.decidedAt = now;
		return roundResult;
	}

	public void addCategory(Category category, long spentAmount, Long limitAmount) {
		categories.add(RoundResultCategory.of(this, category, spentAmount, limitAmount));
	}

	/** 회원 탈퇴: 금액을 지우고 카테고리 행을 삭제한다. 소진율과 결과는 남긴다. */
	public void eraseAmounts() {
		this.limitAmount = null;
		this.spentAmount = null;
		categories.clear();
	}

	public boolean isSuccess() {
		return result == ResultType.SUCCESS;
	}

	/** 판정 완료 팝업을 닫았을 때. 이미 있으면 그대로 둔다. */
	public void markPopupSeen(OffsetDateTime now) {
		if (popupSeenAt == null) {
			this.popupSeenAt = now;
		}
	}

}
