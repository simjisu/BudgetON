package com.budgeton.common.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.regions.Region;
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
}
