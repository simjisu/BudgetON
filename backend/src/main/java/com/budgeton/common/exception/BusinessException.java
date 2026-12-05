package com.budgeton.common.exception;

import com.budgeton.common.dto.FieldErrorDto;
import java.util.List;

/**
 * 업무 규칙 오류. 예: throw new BusinessException(ErrorCode.ROOM_FULL);
 */
public class BusinessException extends RuntimeException {

	private final ErrorCode errorCode;
	private final List<FieldErrorDto> fieldErrors;
	private final NotFoundReason notFoundReason;
	private final Long joinableRoomId;

	public BusinessException(ErrorCode errorCode) {
		this(errorCode, List.of(), null, null);
	}

	/** 입력란 밑에 보여 줄 오류가 있을 때 */
	public BusinessException(ErrorCode errorCode, List<FieldErrorDto> fieldErrors) {
		this(errorCode, fieldErrors, null, null);
	}

	/** 404 화면의 이유가 있을 때. joinableRoomId는 ROOM_NOT_FOUND에서 참여할 수 있는 공개방일 때만 */
	public BusinessException(ErrorCode errorCode, NotFoundReason notFoundReason, Long joinableRoomId) {
		this(errorCode, List.of(), notFoundReason, joinableRoomId);
	}

	private BusinessException(ErrorCode errorCode, List<FieldErrorDto> fieldErrors,
			NotFoundReason notFoundReason, Long joinableRoomId) {
		super(errorCode.getDefaultMessage());
		this.errorCode = errorCode;
		this.fieldErrors = fieldErrors;
		this.notFoundReason = notFoundReason;
		this.joinableRoomId = joinableRoomId;
	}

	public ErrorCode getErrorCode() {
		return errorCode;
	}

	public List<FieldErrorDto> getFieldErrors() {
		return fieldErrors;
	}

	public NotFoundReason getNotFoundReason() {
		return notFoundReason;
	}

	public Long getJoinableRoomId() {
		return joinableRoomId;
	}

}
