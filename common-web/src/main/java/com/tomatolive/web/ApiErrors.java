package com.tomatolive.web;

import com.tomatolive.common.ApiError;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatusCode;

final class ApiErrors {
    private ApiErrors() {}

    static ApiError of(HttpStatusCode status, String code, String message,
                       HttpServletRequest request, List<String> details) {
        return new ApiError(Instant.now(), status.value(), code, message, request.getRequestURI(),
                (String) request.getAttribute(CorrelationIdFilter.HEADER), details);
    }
}
