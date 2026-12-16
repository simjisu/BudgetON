package com.budgeton.common.security;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import io.github.bucket4j.Bucket;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * 공개 API(아이디 찾기·가입 전 중복 확인)를 IP당 1분 10회로 제한한다(AT-07).
 * 서버 1대 기준이라 횟수는 서버 메모리에만 둔다. 서버를 다시 켜면 처음부터 센다.
 */
@Component
public class PublicApiRateLimiter {

	private static final int LIMIT_PER_MINUTE = 10;

	/** 이 수를 넘으면 가득 찬(= 최근에 안 쓴) 칸을 치워 메모리가 계속 늘지 않게 한다 */
	private static final int CLEANUP_THRESHOLD = 10_000;

	private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

	/** 한도 안이면 그냥 돌아오고, 넘으면 RATE_LIMITED(429)를 던진다 */
	public void check(String ip) {
		if (buckets.size() > CLEANUP_THRESHOLD) {
			buckets.values().removeIf(bucket -> bucket.getAvailableTokens() >= LIMIT_PER_MINUTE);
		}
		Bucket bucket = buckets.computeIfAbsent(ip, key -> Bucket.builder()
				.addLimit(limit -> limit.capacity(LIMIT_PER_MINUTE).refillIntervally(LIMIT_PER_MINUTE, Duration.ofMinutes(1)))
				.build());
		if (!bucket.tryConsume(1)) {
			throw new BusinessException(ErrorCode.RATE_LIMITED);
		}
	}
}
