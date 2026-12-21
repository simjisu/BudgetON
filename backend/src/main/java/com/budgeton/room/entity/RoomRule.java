package com.budgeton.room.entity;

import com.budgeton.common.entity.BaseTimeEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 방 규칙. 새로 만들 때는 Room.addRule을 쓴다. */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "room_rules")
public class RoomRule extends BaseTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "room_id")
	private Room room;

	private String content;

	private short sortOrder;

	static RoomRule of(Room room, String content, short sortOrder) {
		RoomRule rule = new RoomRule();
		rule.room = room;
		rule.content = content;
		rule.sortOrder = sortOrder;
		return rule;
	}

	/** 규칙 바꾸기 투표가 통과했을 때 */
	public void changeContent(String content) {
		this.content = content;
	}

}
