package com.budgeton.ai.repository;

import com.budgeton.ai.entity.AiReport;
import com.budgeton.ai.entity.ReportStatus;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AiReportRepository extends JpaRepository<AiReport, Long> {

	Optional<AiReport> findByResultId(Long resultId);

	/** 리포트를 FOR UPDATE로 잠그고 읽는다(처리 결과 저장). @Transactional 안에서만 부른다. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select a from AiReport a where a.id = :id")
	Optional<AiReport> findByIdForUpdate(@Param("id") Long id);

	/** 결과의 리포트를 FOR UPDATE로 잠그고 읽는다(다시 시도 중복 접수·처리 시작 확인). @Transactional 안에서만 부른다. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select a from AiReport a where a.result.id = :resultId")
	Optional<AiReport> findByResultIdForUpdate(@Param("resultId") Long resultId);

	/** 기록 목록·알림 목록에서 결과마다 따로 조회하지 않게 한 번에 */
	List<AiReport> findByResultIdIn(Collection<Long> resultIds);

	/** 서버가 켜질 때 만들다 멈춘 리포트(MAKING) 찾기 */
	List<AiReport> findByStatus(ReportStatus status);

	List<AiReport> findByUserIdOrderByCreatedAtDesc(Long userId);

}
