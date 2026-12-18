package com.budgeton.ai.repository;

import com.budgeton.ai.entity.AiChat;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AiChatRepository extends JpaRepository<AiChat, Long> {

	/** from 이후(from 정각 포함) 답을 받은(DONE) 질문 수. 하루·한 달 사용 횟수에 쓴다. FAILED는 세지 않는다 */
	@Query("select count(c) from AiChat c where c.user.id = :userId and c.status = 'DONE' and c.createdAt >= :from")
	long countDone(@Param("userId") Long userId, @Param("from") OffsetDateTime from);

	/** 이전 분석 기록: DONE만 최신순 12개 */
	@Query("select c from AiChat c where c.user.id = :userId and c.status = 'DONE'"
			+ " order by c.createdAt desc, c.id desc limit 12")
	List<AiChat> findTop12DoneByUserId(@Param("userId") Long userId);
}
