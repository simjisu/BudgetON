package com.budgeton.room.entity;

import com.budgeton.common.entity.BaseCreatedEntity;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "rooms")
public class Room extends BaseCreatedEntity {

	private static final int MAX_TAGS = 5;
	private static final int MAX_TAG_LENGTH = 10;
	private static final int MAX_RULES = 5;
	/** 참여 수입 범위의 맨 끝. 상한이 이 값이면 '500만+'라서 위쪽 제한이 없다. */
	private static final long INCOME_TOP = 5_000_000;

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String name;

	@Enumerated(EnumType.STRING)
	private RoomType roomType;

	@Enumerated(EnumType.STRING)
	private LimitMethod limitMethod;

	private Long fixedLimit;
	private Long incomeMin;
	private Long incomeMax;
	private short capacity;

	@Enumerated(EnumType.STRING)
	private RoomStatus status;

	private OffsetDateTime expiryNotifiedAt;
	private OffsetDateTime dissolvedAt;

	@OneToMany(mappedBy = "room", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("sortOrder")
	private List<RoomTag> tags = new ArrayList<>();

	@OneToMany(mappedBy = "room", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("sortOrder")
	private List<RoomRule> rules = new ArrayList<>();

	/** 방 만들기 */
	public static Room create(String name, RoomType roomType, LimitMethod limitMethod, Long fixedLimit,
			Long incomeMin, Long incomeMax, short capacity) {
		Room room = new Room();
		room.name = name;
		room.roomType = roomType;
		room.limitMethod = limitMethod;
		room.fixedLimit = fixedLimit;
		room.incomeMin = incomeMin;
		room.incomeMax = incomeMax;
		room.capacity = capacity;
		room.status = RoomStatus.ACTIVE;
		return room;
	}

	/** 태그를 받은 순서대로 바꾼다. 5개·10자 이하 */
	public void replaceTags(List<String> newTags) {
		if (newTags.size() > MAX_TAGS || newTags.stream().anyMatch(tag -> tag.length() > MAX_TAG_LENGTH)) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}
		tags.clear();
		for (int i = 0; i < newTags.size(); i++) {
			tags.add(RoomTag.of(this, newTags.get(i), (short) i));
		}
	}

	/** 규칙 추가. 투표로 추가한 것을 포함해 5개 이하 */
	public RoomRule addRule(String content) {
		if (rules.size() >= MAX_RULES) {
			throw new BusinessException(ErrorCode.RULE_LIMIT_REACHED);
		}
		RoomRule rule = RoomRule.of(this, content, (short) rules.size());
		rules.add(rule);
		return rule;
	}

	/** 공개방 수입 비율형의 참여 수입 범위 안인지. 범위가 없는 방은 항상 true, 상한이 500만 원이면 '500만+' */
	public boolean acceptsIncome(long baseIncome) {
		if (incomeMin == null) {
			return true;
		}
		return incomeMin <= baseIncome && (incomeMax == INCOME_TOP || baseIncome <= incomeMax);
	}

	public void markExpiryNotified(OffsetDateTime now) {
		this.expiryNotifiedAt = now;
	}

	public void dissolve(OffsetDateTime now) {
		this.status = RoomStatus.DISSOLVED;
		this.dissolvedAt = now;
	}

	public boolean isPublic() {
		return roomType == RoomType.PUBLIC;
	}

	public boolean isActive() {
		return status == RoomStatus.ACTIVE;
	}

}
