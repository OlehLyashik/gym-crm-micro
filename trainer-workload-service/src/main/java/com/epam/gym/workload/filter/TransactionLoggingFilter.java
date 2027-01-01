package com.epam.gym.workload.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Transaction-level log. Reuses the transactionId of the caller when there is one. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TransactionLoggingFilter extends OncePerRequestFilter {

    public static final String TRANSACTION_ID_HEADER = "X-Transaction-Id";
    public static final String MDC_KEY = "transactionId";

    private static final Logger log = LoggerFactory.getLogger(TransactionLoggingFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String txId = request.getHeader(TRANSACTION_ID_HEADER);
        if (txId == null || txId.isBlank()) {
            txId = UUID.randomUUID().toString();
        }
        MDC.put(MDC_KEY, txId);
        response.setHeader(TRANSACTION_ID_HEADER, txId);

        ContentCachingRequestWrapper wrappedRequest = new ContentCachingRequestWrapper(request);
        ContentCachingResponseWrapper wrappedResponse = new ContentCachingResponseWrapper(response);
        try {
            log.info("[TX START] method={} uri={}", request.getMethod(), request.getRequestURI());
            chain.doFilter(wrappedRequest, wrappedResponse);
        } finally {
            log.info("[REST CALL] method={} uri={} status={} requestBody={} responseBody={}",
                    request.getMethod(), request.getRequestURI(), wrappedResponse.getStatus(),
                    text(wrappedRequest.getContentAsByteArray()), text(wrappedResponse.getContentAsByteArray()));
            wrappedResponse.copyBodyToResponse();
            MDC.remove(MDC_KEY);
        }
    }

    private static String text(byte[] content) {
        return content.length == 0
                ? "<empty>"
                : new String(content, StandardCharsets.UTF_8).replaceAll("\\s+", " ").trim();
    }
}
