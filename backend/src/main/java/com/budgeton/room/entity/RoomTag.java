package com.budgeton.room.entity;

import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 방 태그. Room을 통해 저장·삭제한다. */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "room_tags")
public class RoomTag {

	@EmbeddedId
	private RoomTagId id;

	@MapsId("roomId")
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "room_id")
	private Room room;

	private short sortOrder;

	public static RoomTag of(Room room, String tag, short sortOrder) {
		RoomTag roomTag = new RoomTag();
		roomTag.id = new RoomTagId(room.getId(), tag);
		roomTag.room = room;
		roomTag.sortOrder = sortOrder;
		return roomTag;
	}

	public String getTag() {
		return id.getTag();
	}

}
