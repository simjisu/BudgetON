package com.budgeton.common.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

class AsyncConfigTest {

	@Test
	void AI_리포트_실행기는_스레드_1개로_차례대로_한다() throws Exception {
		ThreadPoolTaskExecutor executor = (ThreadPoolTaskExecutor) new AsyncConfig().aiReportExecutor();
		executor.initialize();
		try {
			Set<String> threads = Collections.synchronizedSet(new java.util.HashSet<>());
			List<Integer> order = Collections.synchronizedList(new ArrayList<>());
			AtomicInteger running = new AtomicInteger();
			AtomicInteger maxRunning = new AtomicInteger();
			CountDownLatch done = new CountDownLatch(5);
			for (int i = 0; i < 5; i++) {
				int n = i;
				executor.execute(() -> {
					maxRunning.accumulateAndGet(running.incrementAndGet(), Math::max);
					threads.add(Thread.currentThread().getName());
					sleep(20);
					order.add(n);
					running.decrementAndGet();
					done.countDown();
				});
			}
			assertThat(done.await(5, TimeUnit.SECONDS)).isTrue();

			assertThat(threads).hasSize(1).allMatch(name -> name.startsWith("ai-report-"));
			assertThat(maxRunning.get()).isEqualTo(1);
			assertThat(order).containsExactly(0, 1, 2, 3, 4);
		} finally {
			executor.shutdown();
		}
	}

	@Test
	void 빈_이름은_aiReportExecutor이다() throws Exception {
		assertThat(AsyncConfig.AI_REPORT_EXECUTOR).isEqualTo("aiReportExecutor");
		assertThat(AsyncConfig.class.getMethod("aiReportExecutor").getAnnotation(
				org.springframework.context.annotation.Bean.class).name()).containsExactly("aiReportExecutor");
		assertThat((Executor) new AsyncConfig().aiReportExecutor()).isNotNull();
	}

	private static void sleep(long ms) {
		try {
			Thread.sleep(ms);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
