package com.budgeton.common.exception;

import com.budgeton.common.dto.ApiResultDto;
import com.budgeton.common.dto.ErrorResponseDto;
import com.budgeton.common.dto.FieldErrorDto;
import java.lang.reflect.Array;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** 모든 오류를 ApiResultDto 실패 형식으로 바꾼다. */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	@ExceptionHandler(BusinessException.class)
	public ResponseEntity<ApiResultDto<Void>> handleBusiness(BusinessException e) {
		ErrorCode code = e.getErrorCode();
		return ResponseEntity.status(code.getStatus())
				.body(body(code, e.getFieldErrors(), e.getNotFoundReason(), e.getJoinableRoomId()));
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ApiResultDto<Void>> handleUnknown(Exception e) {
		// 오류 문장에는 이메일·금액 같은 개인정보가 섞일 수 있어 종류와 위치만 남긴다.
		log.error("예상하지 못한 오류: {}\n{}", e.getClass().getName(),
				Arrays.stream(e.getStackTrace()).map(String::valueOf).collect(Collectors.joining("\n")));
		return ResponseEntity.status(ErrorCode.INTERNAL_ERROR.getStatus())
				.body(body(ErrorCode.INTERNAL_ERROR, List.of(), null, null));
	}

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		return invalidInput(e.getBindingResult().getFieldErrors().stream().map(this::toDto).toList());
	}

	@Override
	protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException e,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		List<FieldErrorDto> fieldErrors = e.getParameterValidationResults().stream()
				.flatMap(result -> result instanceof ParameterErrors errors
						? errors.getFieldErrors().stream().map(this::toDto)
						: result.getResolvableErrors().stream()
								.map(error -> toDto(result.getMethodParameter().getParameterName(),
										result.getArgument(), error)))
				.toList();
		return invalidInput(fieldErrors);
	}

	@Override
	protected ResponseEntity<Object> handleMissingServletRequestParameter(MissingServletRequestParameterException e,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		return invalidInput(List.of(new FieldErrorDto(e.getParameterName(), "필수 값입니다", "REQUIRED")));
	}

	@Override
	protected ResponseEntity<Object> handleTypeMismatch(TypeMismatchException e,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		String field = e instanceof MethodArgumentTypeMismatchException mismatch
				? mismatch.getName() : e.getPropertyName();
		return invalidInput(List.of(new FieldErrorDto(field, "형식이 올바르지 않습니다", "FORMAT")));
	}

	/** 업로드가 multipart 크기 한도(application.yml)를 넘었다. 업로드 API는 프로필 사진(USR-04)뿐이라 INVALID_IMAGE로 바꾼다. */
	@Override
	protected ResponseEntity<Object> handleMaxUploadSizeExceededException(MaxUploadSizeExceededException e,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		return ResponseEntity.status(ErrorCode.INVALID_IMAGE.getStatus())
				.body(body(ErrorCode.INVALID_IMAGE, List.of(), null, null));
	}

	/** 위에서 따로 다루지 않은 Spring 기본 오류. 상태 코드는 그대로 두고, 맞는 오류 코드가 있을 때만 본문을 채운다. */
	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception e, Object ignored,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		Object body = null;
		if (status.value() == HttpStatus.BAD_REQUEST.value()) {
			body = body(ErrorCode.INVALID_INPUT, List.of(), null, null);
		} else if (status.value() == HttpStatus.NOT_FOUND.value()) {
			body = body(ErrorCode.PAGE_NOT_FOUND, List.of(), NotFoundReason.PAGE, null);
		} else if (status.is5xxServerError()) {
			log.error("서버 오류: {}", e.getClass().getName());
			body = body(ErrorCode.INTERNAL_ERROR, List.of(), null, null);
		}
		return new ResponseEntity<>(body, headers, status);
	}

	private ResponseEntity<Object> invalidInput(List<FieldErrorDto> fieldErrors) {
		return ResponseEntity.status(ErrorCode.INVALID_INPUT.getStatus())
				.body(body(ErrorCode.INVALID_INPUT, fieldErrors, null, null));
	}

	private ApiResultDto<Void> body(ErrorCode code, List<FieldErrorDto> fieldErrors,
			NotFoundReason notFoundReason, Long joinableRoomId) {
		return ApiResultDto.fail(new ErrorResponseDto(
				code.name(), code.getDefaultMessage(), fieldErrors, notFoundReason, joinableRoomId));
	}

	private FieldErrorDto toDto(FieldError error) {
		return toDto(error.getField(), error.getRejectedValue(), error);
	}

	private FieldErrorDto toDto(String field, Object value, MessageSourceResolvable error) {
		String[] codes = error.getCodes();
		String constraint = codes == null || codes.length == 0 ? "" : codes[codes.length - 1];
		String reason = switch (constraint) {
			case "NotNull", "NotBlank", "NotEmpty" -> "REQUIRED";
			case "Size" -> sizeReason(value, error);
			case "Min", "Max", "DecimalMin", "DecimalMax", "Positive", "PositiveOrZero" -> "OUT_OF_RANGE";
			default -> "FORMAT";
		};
		return new FieldErrorDto(field, error.getDefaultMessage(), reason);
	}

	/** @Size 위반: 최대보다 길면 TOO_LONG, 최소보다 짧으면 OUT_OF_RANGE */
	private String sizeReason(Object value, MessageSourceResolvable error) {
		// @Size의 arguments는 [입력란 이름, max, min] 순서다.
		int max = (Integer) error.getArguments()[1];
		int size = switch (value) {
			case CharSequence text -> text.length();
			case Collection<?> items -> items.size();
			case Map<?, ?> map -> map.size();
			default -> Array.getLength(value);
		};
		return size > max ? "TOO_LONG" : "OUT_OF_RANGE";
	}

}
