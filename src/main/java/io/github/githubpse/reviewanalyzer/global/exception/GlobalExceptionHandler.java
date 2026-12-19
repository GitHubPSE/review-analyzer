package io.github.githubpse.reviewanalyzer.global.exception;

import io.github.githubpse.reviewanalyzer.global.common.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

	/**
	 * DispatcherServlet은 예외 처리 전에 Content-Type을 지우는데, Tomcat에서는 이때 필터가 지정한 charset도 함께 지워진다.
	 * 에러 응답에도 UTF-8이 붙도록 여기서 직접 지정한다.
	 */
	private static final MediaType JSON_UTF8 = new MediaType(MediaType.APPLICATION_JSON, StandardCharsets.UTF_8);

	@ExceptionHandler(BusinessException.class)
	public ResponseEntity<ErrorResponse> handleBusiness(BusinessException ex) {
		return respond(ex.getErrorCode(), ex.getMessage());
	}

	/** @RequestBody 검증 실패 */
	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
		String message = ex.getBindingResult().getFieldErrors().stream()
			.findFirst()
			.map(FieldError::getDefaultMessage)
			.orElse(ErrorCode.INVALID_REQUEST.defaultMessage());
		return respond(ErrorCode.INVALID_REQUEST, message);
	}

	/** @RequestParam / @PathVariable 제약(@Min, @Pattern 등) 위반 */
	@ExceptionHandler(HandlerMethodValidationException.class)
	public ResponseEntity<ErrorResponse> handleMethodValidation(HandlerMethodValidationException ex) {
		String message = ex.getAllErrors().stream()
			.findFirst()
			.map(error -> error.getDefaultMessage())
			.orElse(ErrorCode.INVALID_REQUEST.defaultMessage());
		return respond(ErrorCode.INVALID_REQUEST, message);
	}

	/** 타입 변환 실패. 예: /api/games/abc */
	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
		return respond(ErrorCode.INVALID_REQUEST, "'" + ex.getName() + "' 값의 형식이 올바르지 않습니다.");
	}

	@ExceptionHandler(NoResourceFoundException.class)
	public ResponseEntity<ErrorResponse> handleNoResource(NoResourceFoundException ex) {
		return respond(ErrorCode.NOT_FOUND, ErrorCode.NOT_FOUND.defaultMessage());
	}

	@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
	public ResponseEntity<ErrorResponse> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
		return respond(ErrorCode.METHOD_NOT_ALLOWED, ErrorCode.METHOD_NOT_ALLOWED.defaultMessage());
	}

	/**
	 * 위에서 따로 잡지 않은 Spring MVC 의 요청 오류(406, 415, 필수 파라미터 없음 등, 상태를 들고 있는 예외).
	 * 상태는 예외가 정한 그대로 돌려준다. 밖에서 요청만으로 ERROR 로그를 늘릴 수 없게 4xx 는 WARN 한 줄만 남기고,
	 * 요청 값·예외 메시지는 찍지 않는다.
	 */
	private ResponseEntity<ErrorResponse> handleSpringError(Exception ex, HttpStatusCode status,
			HttpServletRequest request) {
		if (status.is5xxServerError()) {
			log.error("[api] 처리되지 않은 예외", ex);
			return respond(status, ErrorCode.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_SERVER_ERROR.defaultMessage());
		}
		log.warn("[api] 요청 오류 종류={} 상태={} 메서드={} 경로={}", ex.getClass().getSimpleName(), status.value(),
				request.getMethod(), request.getRequestURI());
		if (status.value() == HttpStatus.NOT_ACCEPTABLE.value()) {
			// 클라이언트가 JSON 을 받지 않겠다고 했으므로 본문 없이 상태만 돌려준다
			return ResponseEntity.status(status).build();
		}
		if (status.value() == HttpStatus.UNSUPPORTED_MEDIA_TYPE.value()) {
			return respond(ErrorCode.UNSUPPORTED_MEDIA_TYPE, ErrorCode.UNSUPPORTED_MEDIA_TYPE.defaultMessage());
		}
		return respond(status, ErrorCode.INVALID_REQUEST,
				ErrorCode.INVALID_REQUEST.defaultMessage() + " (상태 " + status.value() + ")");
	}

	/** 진짜 버그는 500 + ERROR. 상태를 들고 있는 Spring 예외만 따로 보낸다(인터페이스라 @ExceptionHandler 로 직접 못 잡는다) */
	@ExceptionHandler(Exception.class)
	public ResponseEntity<ErrorResponse> handleException(Exception ex, HttpServletRequest request) {
		if (ex instanceof org.springframework.web.ErrorResponse spring) {
			return handleSpringError(ex, spring.getStatusCode(), request);
		}
		log.error("[api] 처리되지 않은 예외", ex);
		return respond(ErrorCode.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_SERVER_ERROR.defaultMessage());
	}

	private ResponseEntity<ErrorResponse> respond(ErrorCode code, String message) {
		return respond(code.status(), code, message);
	}

	/** 상태가 ErrorCode 의 기본 상태와 다를 때(그 밖의 4xx 를 INVALID_REQUEST 로 묶을 때) */
	private ResponseEntity<ErrorResponse> respond(HttpStatusCode status, ErrorCode code, String message) {
		return ResponseEntity.status(status).contentType(JSON_UTF8).body(ErrorResponse.of(code.name(), message));
	}
}
