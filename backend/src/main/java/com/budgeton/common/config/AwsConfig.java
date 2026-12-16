package com.budgeton.common.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AnonymousCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;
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

	/** Cognito GetUser용. 회원 본인의 access token으로 부르는 API라 AWS 자격 증명을 쓰지 않는다(AT-09). */
	@Bean
	public CognitoIdentityProviderClient cognitoIdentityProviderClient(AwsProperties aws) {
		return CognitoIdentityProviderClient.builder()
				.region(Region.of(aws.region()))
				.credentialsProvider(AnonymousCredentialsProvider.create())
				.build();
	}
}
