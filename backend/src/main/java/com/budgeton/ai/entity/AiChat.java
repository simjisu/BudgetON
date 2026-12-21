package com.budgeton.ai.entity;

import com.budgeton.common.entity.BaseCreatedEntity;
import com.budgeton.user.entity.User;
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
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** AI 도우미 질문·답변(클래스설계서 6.15). 답을 받은 질문 1개가 DONE 1행이고, 실패한 시도는 FAILED로만 남는다. */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "ai_chats")
public class AiChat extends BaseCreatedEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "user_id")
	private User user;

	private String question;

	/** DONE일 때만 있다 */
	private String answer;

	@Enumerated(EnumType.STRING)
	private ChatStatus status;

	/** 실제로 답한 모델. FAILED는 null */
	private String model;

	public static AiChat done(User user, String question, String answer, String model) {
		AiChat chat = new AiChat();
		chat.user = user;
		chat.question = question;
		chat.answer = answer;
		chat.status = ChatStatus.DONE;
		chat.model = model;
		return chat;
	}

	public static AiChat failed(User user, String question) {
		AiChat chat = new AiChat();
		chat.user = user;
		chat.question = question;
		chat.status = ChatStatus.FAILED;
		return chat;
	}
}
