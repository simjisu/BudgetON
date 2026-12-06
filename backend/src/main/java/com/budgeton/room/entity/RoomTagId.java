package com.budgeton.room.entity;

import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** room_tags의 복합 키(room_id + tag) */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Embeddable
public class RoomTagId implements Serializable {

	private Long roomId;
	private String tag;

	RoomTagId(Long roomId, String tag) {
		this.roomId = roomId;
		this.tag = tag;
	}

	@Override
	public boolean equals(Object o) {
		if (this == o) {
			return true;
		}
		if (!(o instanceof RoomTagId other)) {
			return false;
		}
		return Objects.equals(roomId, other.roomId) && Objects.equals(tag, other.tag);
	}

	@Override
	public int hashCode() {
		return Objects.hash(roomId, tag);
	}

}
