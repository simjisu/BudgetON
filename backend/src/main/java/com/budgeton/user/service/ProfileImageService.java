package com.budgeton.user.service;

import com.budgeton.common.config.AwsProperties;
import com.budgeton.common.infra.FileStorage;
import org.springframework.stereotype.Service;

/** 프로필 사진. 지금은 화면 주소(urlOf)만 있다(올리기·지우기는 USR-04·05에서 추가). */
@Service
public class ProfileImageService {

	private final FileStorage fileStorage;
	private final AwsProperties aws;

	public ProfileImageService(FileStorage fileStorage, AwsProperties aws) {
		this.fileStorage = fileStorage;
		this.aws = aws;
	}

	/** 사진 키의 서명 주소(유효 시간 presign-duration, 1시간). 사진이 없으면(key null) null */
	public String urlOf(String key) {
		return key == null ? null : fileStorage.presignedGetUrl(key, aws.presignDuration());
	}
}
