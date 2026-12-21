package com.budgeton.user.entity;

import com.budgeton.common.entity.BaseTimeEntity;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.DynamicUpdate;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@DynamicUpdate
@Table(name = "users")
public class User extends BaseTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	private String cognitoSub;
	private String email;
	private String name;
	private String nickname;
	private String phone;
	private String profileImageKey;
	private boolean notifyAll;
	private boolean notifyAiAlert;
	private boolean aiConsent;
	private OffsetDateTime aiConsentAt;
	private OffsetDateTime termsAgreedAt;
	private boolean guideDone;

	/** 가입 등록 */
	public static User create(String cognitoSub, String email, String name, String nickname,
			String phone, OffsetDateTime termsAgreedAt) {
		User user = new User();
		user.cognitoSub = cognitoSub;
		user.email = email;
		user.name = name;
		user.nickname = nickname;
		user.phone = phone;
		user.termsAgreedAt = termsAgreedAt;
		user.notifyAll = true;
		user.notifyAiAlert = true;
		return user;
	}

	/** 닉네임이 없으면 이름 */
	public String displayName() {
		return nickname != null ? nickname : name;
	}

	public void changeProfile(String nickname, String phone, String name) {
		this.nickname = nickname;
		this.phone = phone;
		this.name = name;
	}

	public void changeProfileImage(String key) {
		this.profileImageKey = key;
	}

	public void removeProfileImage() {
		this.profileImageKey = null;
	}

	/** 전체 알림이 바뀌면 AI 경고 알림도 같은 값, 그대로면 AI 경고 알림만 바꾼다(AT-13). */
	public void changeNotifySettings(boolean notifyAll, boolean notifyAiAlert) {
		this.notifyAiAlert = this.notifyAll != notifyAll ? notifyAll : notifyAiAlert;
		this.notifyAll = notifyAll;
	}

	public void changeAiConsent(boolean consent, OffsetDateTime now) {
		this.aiConsent = consent;
		if (consent) {
			this.aiConsentAt = now;
		}
	}

	public void completeGuide() {
		this.guideDone = true;
	}

}
