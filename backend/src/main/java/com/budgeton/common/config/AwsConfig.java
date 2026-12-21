package com.budgeton.common.config;

import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import software.amazon.awssdk.auth.credentials.AnonymousCredentialsProvider;
import software.amazon.awssdk.awscore.retry.AwsRetryStrategy;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClientBuilder;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * AWS SDK 객체. 자격 증명은 SDK 기본 방식으로 찾는다(EC2에서는 LabRole).
 * 자격 증명은 서명할 때 찾으므로, 자격 증명·버킷 설정이 없는 로컬에서도 서버는 켜진다.
 */
@Configuration
public class AwsConfig {

	/** S3 서명 주소용. 서명은 S3에 요청하지 않지만, 자격 증명을 찾거나 갱신할 때 네트워크를 쓸 수 있다. */
	@Bean
	public S3Presigner s3Presigner(AwsProperties aws) {
		return S3Presigner.builder().region(Region.of(aws.region())).build();
	}

	/** S3 파일 지우기용(USR-05·10). 자격 증명은 S3를 부를 때 찾는다. */
	@Bean
	public S3Client s3Client(AwsProperties aws) {
		return S3Client.builder().region(Region.of(aws.region())).build();
	}

	/**
	 * DeleteUser(USR-10) 호출 제한. 탈퇴는 방·회차·투표 잠금을 쥔 채 이 호출을 하므로 오래 기다리지 않게 하고, Nginx /api의
	 * 75초보다 훨씬 짧게 둔다. 전체 제한과 시도 제한을 같게 해서 시간 초과 뒤 남은 시간에 다시 시도하지 않게 한다.
	 */
	/** 삭제 전용 클라이언트 빈 이름 */
	public static final String COGNITO_DELETE_CLIENT = "cognitoDeleteClient";

	static final Duration COGNITO_DELETE_TIMEOUT = Duration.ofSeconds(10);

	/** Cognito GetUser용. 회원 본인의 access token으로 부르는 API라 AWS 자격 증명을 쓰지 않는다(AT-09). SDK 기본 재시도를 쓴다. */
	@Bean
	@Primary
	public CognitoIdentityProviderClient cognitoIdentityProviderClient(AwsProperties aws) {
		return CognitoIdentityProviderClient.builder()
				.region(Region.of(aws.region()))
				.credentialsProvider(AnonymousCredentialsProvider.create())
				.build();
	}

	/**
	 * Cognito DeleteUser(USR-10) 전용. 자동 재시도를 끄고 호출 전체·시도 제한을 모두 10초로 둔다. 삭제가 서버에서는 끝났는데
	 * 응답만 잃은 경우 재시도하면 NotAuthorized가 와서, Cognito 계정은 지워졌는데 DB만 되돌리게 되기 때문이다.
	 * 요청 단위로는 재시도를 끌 수 없어(SDK는 클라이언트 단위만) 삭제용 클라이언트를 따로 둔다. GetUser는 위 클라이언트를 쓴다.
	 */
	@Bean(COGNITO_DELETE_CLIENT)
	public CognitoIdentityProviderClient cognitoDeleteClient(AwsProperties aws) {
		return cognitoDeleteClientBuilder(aws).build();
	}

	/** 시험이 같은 설정으로 주소만 바꿔 쓸 수 있게 빌더를 따로 둔다 */
	static CognitoIdentityProviderClientBuilder cognitoDeleteClientBuilder(AwsProperties aws) {
		return CognitoIdentityProviderClient.builder()
				.region(Region.of(aws.region()))
				.credentialsProvider(AnonymousCredentialsProvider.create())
				.overrideConfiguration(o -> o.retryStrategy(AwsRetryStrategy.doNotRetry())
						.apiCallTimeout(COGNITO_DELETE_TIMEOUT)
						.apiCallAttemptTimeout(COGNITO_DELETE_TIMEOUT));
	}
}
