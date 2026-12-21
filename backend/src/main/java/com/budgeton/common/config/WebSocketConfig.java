package com.budgeton.common.config;

import com.budgeton.common.websocket.StompErrorHandler;
import com.budgeton.common.websocket.WebSocketAuthInterceptor;
import com.budgeton.common.websocket.WebSocketOutboundFilter;
import com.budgeton.common.websocket.WebSocketSessionTracker;
import jakarta.annotation.PreDestroy;
import org.springframework.boot.task.ThreadPoolTaskSchedulerBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;

/**
 * WSK-01: 연결 주소 /ws, 구독 주소 /topic/rooms/{roomId}. 서버에서 화면으로만 보낸다.
 * 허용 출처는 기본값(같은 출처)을 그대로 둔다.
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

	private static final long HEARTBEAT_MILLIS = 10_000;

	private final WebSocketAuthInterceptor authInterceptor;
	private final WebSocketOutboundFilter outboundFilter;
	private final WebSocketSessionTracker sessionTracker;
	/** 하트비트 전용. 빈으로 등록하지 않아 @Scheduled 작업이 쓰는 스케줄러에 섞이지 않는다. */
	private final ThreadPoolTaskScheduler heartbeatScheduler = new ThreadPoolTaskScheduler();

	public WebSocketConfig(WebSocketAuthInterceptor authInterceptor, WebSocketOutboundFilter outboundFilter,
			WebSocketSessionTracker sessionTracker) {
		this.authInterceptor = authInterceptor;
		this.outboundFilter = outboundFilter;
		this.sessionTracker = sessionTracker;
		heartbeatScheduler.setThreadNamePrefix("ws-heartbeat-");
		heartbeatScheduler.setDaemon(true);
		heartbeatScheduler.initialize();
	}

	/**
	 * @Scheduled 작업(BT-01·02)용 기본 스케줄러. WebSocket을 켜면 브로커용 스케줄러 빈이 생겨 Spring Boot가
	 * 기본 스케줄러를 만들지 않으므로, 같은 설정(spring.task.scheduling)으로 여기서 만든다.
	 */
	@Bean
	ThreadPoolTaskScheduler taskScheduler(ThreadPoolTaskSchedulerBuilder builder) {
		return builder.build();
	}

	@Override
	public void registerStompEndpoints(StompEndpointRegistry registry) {
		registry.addEndpoint("/ws");
		registry.setErrorHandler(new StompErrorHandler());
	}

	@Override
	public void configureMessageBroker(MessageBrokerRegistry registry) {
		registry.enableSimpleBroker("/topic")
				.setHeartbeatValue(new long[] { HEARTBEAT_MILLIS, HEARTBEAT_MILLIS })
				.setTaskScheduler(heartbeatScheduler);
	}

	@Override
	public void configureClientInboundChannel(ChannelRegistration registration) {
		registration.interceptors(authInterceptor);
	}

	@Override
	public void configureClientOutboundChannel(ChannelRegistration registration) {
		registration.interceptors(outboundFilter);
	}

	@Override
	public void configureWebSocketTransport(WebSocketTransportRegistration registration) {
		registration.addDecoratorFactory(sessionTracker);
	}

	@PreDestroy
	void stopHeartbeat() {
		heartbeatScheduler.shutdown();
	}

}
