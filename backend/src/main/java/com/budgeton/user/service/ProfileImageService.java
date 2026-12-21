package com.budgeton.user.service;

import com.budgeton.common.config.AwsProperties;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.infra.FileStorage;
import com.budgeton.common.infra.ProfileImageProcessor;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 프로필 사진. 화면 주소(urlOf), 올리기(USR-04), 지우기(USR-05) */
@Service
public class ProfileImageService {

	private static final Logger log = LoggerFactory.getLogger(ProfileImageService.class);

	private final FileStorage fileStorage;
	private final UserRepository userRepository;
	private final AwsProperties aws;
	private final ProfileImageProcessor processor;
	private final TransactionTemplate tx;

	public ProfileImageService(FileStorage fileStorage, UserRepository userRepository, AwsProperties aws,
			ProfileImageProcessor processor, TransactionTemplate tx) {
		this.fileStorage = fileStorage;
		this.userRepository = userRepository;
		this.aws = aws;
		this.processor = processor;
		this.tx = tx;
	}

	/** 사진 키의 서명 주소(유효 시간 presign-duration, 1시간). 사진이 없으면(key null) null */
	public String urlOf(String key) {
		return key == null ? null : fileStorage.presignedGetUrl(key, aws.presignDuration());
	}

	/**
	 * USR-04 사진 올리기. 사진 처리 → S3 올리기(트랜잭션 밖) → 짧은 트랜잭션에서 회원 행 FOR UPDATE 뒤 키 교체
	 * → 커밋 뒤 이전 파일 삭제. 처리·검사 실패는 INVALID_IMAGE, S3 실패는 EXTERNAL_CALL_FAILED.
	 * 올린 뒤 DB 저장이 실패하면(탈퇴로 회원이 사라진 경우 포함) 올린 파일을 지운다.
	 * 같은 회원의 올리기·지우기는 회원 행 잠금으로 한 줄로 서므로, 이전 키는 항상 잠근 뒤에 읽어 파일이 새지 않는다.
	 */
	public void upload(Long userId, byte[] content) {
		byte[] jpeg = processor.process(content);
		String key = "profiles/" + userId + "/" + UUID.randomUUID() + ".jpg";
		try {
			fileStorage.put(key, jpeg, "image/jpeg");
		} catch (RuntimeException e) {
			log.warn("프로필 사진 올리기 실패 key={}", key, e);
			throw new BusinessException(ErrorCode.EXTERNAL_CALL_FAILED);
		}
		try {
			tx.executeWithoutResult(status -> replace(userId, key));
		} catch (RuntimeException e) {
			deleteQuietly(key);
			throw e;
		}
	}

	private void replace(Long userId, String key) {
		User user = userRepository.findByIdForUpdate(userId)
				.orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_REGISTERED));
		String oldKey = user.getProfileImageKey();
		user.changeProfileImage(key);
		deleteFileAfterCommit(oldKey);
	}

	private void deleteQuietly(String key) {
		try {
			fileStorage.delete(key);
		} catch (RuntimeException e) {
			log.warn("올린 프로필 사진 정리 실패 key={}", key, e);
		}
	}

	/** USR-05 기본 이미지로. 키를 비우고 커밋 뒤 파일을 지운다. 사진이 없으면 아무것도 하지 않는다(멱등). */
	@Transactional
	public void delete(Long userId) {
		User user = userRepository.findByIdForUpdate(userId)
				.orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_REGISTERED));
		String key = user.getProfileImageKey();
		user.removeProfileImage();
		deleteFileAfterCommit(key);
	}

	/**
	 * 지금 트랜잭션이 커밋된 뒤에 파일을 지운다(USR-10 탈퇴에서도 쓴다). 롤백되면 지우지 않고, key가 null이면 아무것도 하지 않는다.
	 * 트랜잭션 안에서 불러야 한다. 삭제가 실패해도 DB 변경은 이미 저장됐으므로 로그만 남긴다.
	 */
	public void deleteFileAfterCommit(String key) {
		if (key == null) {
			return;
		}
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				try {
					fileStorage.delete(key);
				} catch (RuntimeException e) {
					log.warn("프로필 사진 파일 삭제 실패 key={}", key, e);
				}
			}
		});
	}
}
