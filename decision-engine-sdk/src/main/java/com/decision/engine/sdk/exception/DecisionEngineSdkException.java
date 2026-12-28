package com.decision.engine.sdk.exception;

/**
 * SDK level failure. Either carries an HTTP error response from the engine or describes a
 * transport failure after retries (in which case {@code httpStatus} is {@code null}).
 */
public class DecisionEngineSdkException extends RuntimeException {

    private final Integer httpStatus;
    private final String errorCode;

    public DecisionEngineSdkException(String message, Throwable cause) {
        super(message, cause);
        this.httpStatus = null;
        this.errorCode = "TRANSPORT_ERROR";
    }

    public DecisionEngineSdkException(String message) {
        super(message);
        this.httpStatus = null;
        this.errorCode = "TRANSPORT_ERROR";
    }

    public DecisionEngineSdkException(String message, Integer httpStatus, String errorCode) {
        super(message);
        this.httpStatus = httpStatus;
        this.errorCode = errorCode;
    }

    public Integer getHttpStatus() {
        return httpStatus;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
