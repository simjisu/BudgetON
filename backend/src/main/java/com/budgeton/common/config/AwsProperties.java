package com.budgeton.common.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** AWS 설정 값(budgeton.aws.*). Cognito ID는 인증 기능을 만들 때 .env에 채운다. */
@ConfigurationProperties(prefix = "budgeton.aws")
public record AwsProperties(
		String region,
		String s3Bucket,
		String cognitoUserPoolId,
		String cognitoClientId,
		Duration presignDuration) {
}
