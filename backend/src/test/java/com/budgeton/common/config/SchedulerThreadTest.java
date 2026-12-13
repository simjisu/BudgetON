package com.budgeton.common.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.Scheduled;

// @Scheduled 작업(BT-01·02)이 쓰는 스레드가 WebSocket 설정 때문에 바뀌지 않는지 확인한다.
@SpringBootTest
class SchedulerThreadTest {

	static class Probe {

		final CompletableFuture<String> threadName = new CompletableFuture<>();

		@Scheduled(fixedDelay = 3_600_000)
		void run() {
			threadName.complete(Thread.currentThread().getName());
		}
	}

	@TestConfiguration
	static class ProbeConfig {

		@Bean
		Probe probe() {
			return new Probe();
		}
	}

	@Autowired
	Probe probe;

	@Test
	void 예약_작업은_Spring_Boot_기본_스케줄러에서_돈다() throws Exception {
		assertThat(probe.threadName.get(5, TimeUnit.SECONDS)).startsWith("scheduling-");
	}

}
