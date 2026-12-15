package com.budgeton.ai.repository;

import com.budgeton.ai.entity.AiReport;
import com.budgeton.ai.entity.ReportStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AiReportRepository extends JpaRepository<AiReport, Long> {

	Optional<AiReport> findByResultId(Long resultId);

	/** 기록 목록·알림 목록에서 결과마다 따로 조회하지 않게 한 번에 */
	List<AiReport> findByResultIdIn(Collection<Long> resultIds);

	/** 서버가 켜질 때 만들다 멈춘 리포트(MAKING) 찾기 */
	List<AiReport> findByStatus(ReportStatus status);

	List<AiReport> findByUserIdOrderByCreatedAtDesc(Long userId);

}
