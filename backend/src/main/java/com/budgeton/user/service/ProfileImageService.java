package com.budgeton.user.service;

import com.budgeton.common.config.AwsProperties;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.infra.FileStorage;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** 프로필 사진. 화면 주소(urlOf)와 지우기(USR-05)가 있다(올리기는 USR-04에서 추가). */
@Service
public class ProfileImageService {

	private static final Logger log = LoggerFactory.getLogger(ProfileImageService.class);

	private final FileStorage fileStorage;
	private final UserRepository userRepository;
	private final AwsProperties aws;

	public ProfileImageService(FileStorage fileStorage, UserRepository userRepository, AwsProperties aws) {
		this.fileStorage = fileStorage;
		this.userRepository = userRepository;
		this.aws = aws;
	}

	/** 사진 키의 서명 주소(유효 시간 presign-duration, 1시간). 사진이 없으면(key null) null */
	public String urlOf(String key) {
		return key == null ? null : fileStorage.presignedGetUrl(key, aws.presignDuration());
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
