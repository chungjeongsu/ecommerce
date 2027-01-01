package com.ecommerce.project.payment.internal.infra.client;

public class PgClientException extends RuntimeException {
    private final Integer httpStatus;
    private final String errorCode;

    public PgClientException(Integer httpStatus, String errorCode) {
        super("PG request could not be confirmed");
        this.httpStatus = httpStatus;
        this.errorCode = errorCode;
    }

    public Integer getHttpStatus() { return httpStatus; }
    public String getErrorCode() { return errorCode; }
}
