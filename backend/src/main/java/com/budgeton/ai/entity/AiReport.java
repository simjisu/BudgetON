package com.budgeton.ai.entity;

import com.budgeton.common.entity.BaseCreatedEntity;
import com.budgeton.round.entity.RoundResult;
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
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import tools.jackson.databind.JsonNode;

/** AI 리포트. 판정 결과 하나에 리포트 하나 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "ai_reports")
public class AiReport extends BaseCreatedEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@OneToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "result_id")
	private RoundResult result;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "user_id")
	private User user;

	@Enumerated(EnumType.STRING)
	private ReportStatus status;

	private short attemptCount;

	/** 숫자(figures)와 AI 문장(narrative). DONE일 때만 있다 */
	@JdbcTypeCode(SqlTypes.JSON)
	private JsonNode content;

	private String model;
	private OffsetDateTime completedAt;

	public static AiReport making(RoundResult result, User user) {
		AiReport report = new AiReport();
		report.result = result;
		report.user = user;
		report.status = ReportStatus.MAKING;
		return report;
	}

	public void complete(JsonNode content, String model, OffsetDateTime now) {
		this.status = ReportStatus.DONE;
		this.content = content;
		this.model = model;
		this.completedAt = now;
	}

	public void fail() {
		this.attemptCount++;
		this.status = ReportStatus.FAILED;
	}

	/** 직접 다시 시도 */
	public void restart() {
		this.status = ReportStatus.MAKING;
	}

	/** 동의 여부는 여기서 보지 않는다(ReportStatusDto·서비스에서 함께 판단) */
	public boolean canRetry() {
		return status == ReportStatus.FAILED;
	}

}
