package com.budgeton.room.entity;

import com.budgeton.user.entity.User;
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
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "room_members")
public class RoomMember {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "room_id")
	private Room room;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "user_id")
	private User user;

	@Column(name = "is_owner")
	private boolean owner;

	private OffsetDateTime joinedAt;
	private OffsetDateTime leftAt;

	@Enumerated(EnumType.STRING)
	private LeaveType leaveType;

	public static RoomMember join(Room room, User user, boolean owner, OffsetDateTime now) {
		RoomMember member = new RoomMember();
		member.room = room;
		member.user = user;
		member.owner = owner;
		member.joinedAt = now;
		return member;
	}

	/** 나가기·탈퇴·방 소멸 */
	public void leave(LeaveType leaveType, OffsetDateTime now) {
		this.leaveType = leaveType;
		this.leftAt = now;
	}

	public void becomeOwner() {
		this.owner = true;
	}

	public void releaseOwner() {
		this.owner = false;
	}

	public boolean isActive() {
		return leftAt == null;
	}

}
