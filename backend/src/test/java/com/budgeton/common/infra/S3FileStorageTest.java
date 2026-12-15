package com.budgeton.common.infra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.budgeton.common.config.AwsProperties;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

// 가짜 자격 증명으로 서명만 한다. 서명은 S3에 요청하지 않으므로 네트워크·AWS 계정이 필요 없다.
class S3FileStorageTest {

	S3Presigner presigner = S3Presigner.builder()
			.region(Region.US_EAST_1)
			.credentialsProvider(StaticCredentialsProvider.create(
					AwsBasicCredentials.create("test-access-key", "test-secret-key")))
			.build();

	S3Client s3 = mock(S3Client.class);

	S3FileStorage storage = new S3FileStorage(s3, presigner,
			new AwsProperties("us-east-1", "test-bucket", null, null, Duration.ofHours(1)));

	@AfterEach
	void close() {
		presigner.close();
	}

	@Test
	void 버킷과_키로_1시간짜리_읽기_서명_주소를_만든다() {
		String url = storage.presignedGetUrl("profiles/1/abc.jpg", Duration.ofHours(1));

		assertThat(url).startsWith("https://test-bucket.s3.amazonaws.com/profiles/1/abc.jpg?");
		assertThat(url).contains("X-Amz-Expires=3600");
		assertThat(url).contains("X-Amz-Credential=test-access-key");
		assertThat(url).contains("X-Amz-Signature=");
	}

	@Test
	void 유효_시간은_받은_값을_쓴다() {
		assertThat(storage.presignedGetUrl("profiles/1/abc.jpg", Duration.ofMinutes(5)))
				.contains("X-Amz-Expires=300");
	}

	@Test
	void 삭제는_버킷과_키로_DeleteObject를_부른다() {
		storage.delete("profiles/1/abc.jpg");

		verify(s3).deleteObject(DeleteObjectRequest.builder()
				.bucket("test-bucket").key("profiles/1/abc.jpg").build());
	}
}
