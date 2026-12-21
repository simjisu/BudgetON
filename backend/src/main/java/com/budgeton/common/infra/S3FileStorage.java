package com.budgeton.common.infra;

import com.budgeton.common.config.AwsProperties;
import java.time.Duration;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

/** S3 파일 저장소. 버킷은 공개하지 않고 서명 주소로만 읽게 한다. */
@Component
public class S3FileStorage implements FileStorage {

	private final S3Client s3;
	private final S3Presigner presigner;
	private final String bucket;

	public S3FileStorage(S3Client s3, S3Presigner presigner, AwsProperties aws) {
		this.s3 = s3;
		this.presigner = presigner;
		this.bucket = aws.s3Bucket();
	}

	@Override
	public void put(String key, byte[] content, String contentType) {
		s3.putObject(PutObjectRequest.builder().bucket(bucket).key(key).contentType(contentType).build(),
				RequestBody.fromBytes(content));
	}

	@Override
	public String presignedGetUrl(String key, Duration duration) {
		GetObjectPresignRequest request = GetObjectPresignRequest.builder()
				.signatureDuration(duration)
				.getObjectRequest(get -> get.bucket(bucket).key(key))
				.build();
		return presigner.presignGetObject(request).url().toString();
	}

	@Override
	public void delete(String key) {
		s3.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build());
	}
}
