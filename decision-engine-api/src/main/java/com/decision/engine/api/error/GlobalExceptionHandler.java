package com.decision.engine.api.error;

import com.decision.engine.api.dto.DecisionResponse;
import com.decision.engine.core.domain.ErrorCode;
import com.decision.engine.core.domain.ValidationProblem;
import com.decision.engine.core.domain.exception.AsyncCapacityExceededException;
import com.decision.engine.core.domain.exception.DecisionEngineException;
import com.decision.engine.core.domain.exception.DecisionInProgressException;
import com.decision.engine.core.domain.exception.DecisionResultNotFoundException;
import com.decision.engine.core.domain.exception.DuplicateStrategyVersionException;
import com.decision.engine.core.domain.exception.IdempotencyConflictException;
import com.decision.engine.core.domain.exception.InfrastructureUnavailableException;
import com.decision.engine.core.domain.exception.InputValidationException;
import com.decision.engine.core.domain.exception.InvalidDecisionRequestException;
import com.decision.engine.core.domain.exception.NoRollbackTargetException;
import com.decision.engine.core.domain.exception.RuleCompilationException;
import com.decision.engine.core.domain.exception.StrategyNotFoundException;
import com.decision.engine.core.domain.exception.StrategyReleaseNotFoundException;
import com.decision.engine.core.domain.exception.StrategyValidationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import javax.validation.ConstraintViolation;
import javax.validation.ConstraintViolationException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Maps domain errors to stable HTTP semantics and a single response shape.
 *
 * <p>Internal exception messages are never echoed to clients; only curated messages and
 * machine-readable error codes are returned. Unexpected errors are logged with full details.</p>
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(InvalidDecisionRequestException.class)
    public ResponseEntity<DecisionResponse> handleInvalidRequest(InvalidDecisionRequestException e) {
        return error(HttpStatus.BAD_REQUEST, e);
    }

    @ExceptionHandler(InputValidationException.class)
    public ResponseEntity<DecisionResponse> handleInputValidation(InputValidationException e) {
        return error(HttpStatus.BAD_REQUEST, e);
    }

    @ExceptionHandler(StrategyValidationException.class)
    public ResponseEntity<DecisionResponse> handleStrategyValidation(StrategyValidationException e) {
        return error(HttpStatus.BAD_REQUEST, e);
    }

    @ExceptionHandler({StrategyNotFoundException.class, StrategyReleaseNotFoundException.class,
            DecisionResultNotFoundException.class})
    public ResponseEntity<DecisionResponse> handleNotFound(DecisionEngineException e) {
        return error(HttpStatus.NOT_FOUND, e);
    }

    @ExceptionHandler({DuplicateStrategyVersionException.class, NoRollbackTargetException.class,
            DecisionInProgressException.class, IdempotencyConflictException.class})
    public ResponseEntity<DecisionResponse> handleConflict(DecisionEngineException e) {
        return error(HttpStatus.CONFLICT, e);
    }

    @ExceptionHandler(AsyncCapacityExceededException.class)
    public ResponseEntity<DecisionResponse> handleCapacity(AsyncCapacityExceededException e) {
        return error(HttpStatus.TOO_MANY_REQUESTS, e);
    }

    @ExceptionHandler(InfrastructureUnavailableException.class)
    public ResponseEntity<DecisionResponse> handleInfrastructure(InfrastructureUnavailableException e) {
        log.error("Decision engine infrastructure unavailable: {}", e.getMessage(), e);
        return build(HttpStatus.SERVICE_UNAVAILABLE, e.getErrorCode(),
                "dependency temporarily unavailable", List.of());
    }

    @ExceptionHandler(RuleCompilationException.class)
    public ResponseEntity<DecisionResponse> handleRuleCompilation(RuleCompilationException e) {
        return error(HttpStatus.UNPROCESSABLE_ENTITY, e);
    }

    @ExceptionHandler(DecisionEngineException.class)
    public ResponseEntity<DecisionResponse> handleDomain(DecisionEngineException e) {
        log.error("Unhandled decision engine error: {}", e.getMessage(), e);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, e.getErrorCode(),
                "internal error", List.of());
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<DecisionResponse> handleConstraintViolation(ConstraintViolationException e) {
        List<ValidationProblem> problems = new ArrayList<>();
        for (ConstraintViolation<?> violation : e.getConstraintViolations()) {
            problems.add(new ValidationProblem(
                    String.valueOf(violation.getPropertyPath()), violation.getMessage()));
        }
        return build(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REQUEST,
                "request validation failed", problems);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<DecisionResponse> handleUnexpected(Exception e) {
        log.error("Unexpected API error", e);
        return build(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR,
                "internal error", List.of());
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers,
            HttpStatus status, WebRequest request) {
        List<ValidationProblem> problems = new ArrayList<>();
        BindingResult bindingResult = ex.getBindingResult();
        for (FieldError fieldError : bindingResult.getFieldErrors()) {
            problems.add(new ValidationProblem(fieldError.getField(), fieldError.getDefaultMessage()));
        }
        for (var globalError : bindingResult.getGlobalErrors()) {
            problems.add(new ValidationProblem(globalError.getObjectName(), globalError.getDefaultMessage()));
        }
        DecisionResponse body = body(ErrorCode.INVALID_REQUEST, "request validation failed", problems);
        return new ResponseEntity<>(body, headers, HttpStatus.BAD_REQUEST);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex, HttpHeaders headers,
            HttpStatus status, WebRequest request) {
        DecisionResponse body = body(ErrorCode.INVALID_REQUEST,
                "malformed request body", List.of());
        return new ResponseEntity<>(body, headers, HttpStatus.BAD_REQUEST);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex, Object body, HttpHeaders headers,
            HttpStatus status, WebRequest request) {
        ErrorCode code = status.is4xxClientError()
                ? ErrorCode.INVALID_REQUEST : ErrorCode.INTERNAL_ERROR;
        DecisionResponse response = body(code, status.getReasonPhrase(), List.of());
        return new ResponseEntity<>(response, headers, status);
    }

    private ResponseEntity<DecisionResponse> error(HttpStatus status, DecisionEngineException e) {
        if (status.is5xxServerError()) {
            log.error("Request failed with {}: {}", e.getErrorCode(), e.getMessage(), e);
        } else {
            log.debug("Request rejected with {}: {}", e.getErrorCode(), e.getMessage());
        }
        return build(status, e.getErrorCode(), e.getMessage(), e.getProblems());
    }

    private ResponseEntity<DecisionResponse> build(HttpStatus status, ErrorCode code,
                                                   String message, List<ValidationProblem> problems) {
        return ResponseEntity.status(status).body(body(code, message, problems));
    }

    private DecisionResponse body(ErrorCode code, String message, List<ValidationProblem> problems) {
        return DecisionResponse.builder()
                .status("FAILED")
                .errorCode(code.name())
                .errorMessage(message)
                .errors(problems == null || problems.isEmpty() ? null : problems)
                .responseTime(Instant.now())
                .build();
    }
}
