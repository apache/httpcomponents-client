/*
 * ====================================================================
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 * ====================================================================
 *
 * This software consists of voluntary contributions made by many
 * individuals on behalf of the Apache Software Foundation.  For more
 * information on the Apache Software Foundation, please see
 * <http://www.apache.org/>.
 *
 */

package org.apache.hc.client5.http.impl;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.UnknownHostException;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import javax.net.ssl.SSLException;

import org.apache.hc.client5.http.RequestRetryStrategy;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.protocol.HttpClientContext;
import org.apache.hc.client5.http.utils.DateUtils;
import org.apache.hc.core5.annotation.Contract;
import org.apache.hc.core5.annotation.ThreadingBehavior;
import org.apache.hc.core5.concurrent.CancellableDependency;
import org.apache.hc.core5.http.ConnectionClosedException;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.HttpHeaders;
import org.apache.hc.core5.http.HttpRequest;
import org.apache.hc.core5.http.HttpResponse;
import org.apache.hc.core5.http.HttpStatus;
import org.apache.hc.core5.http.Method;
import org.apache.hc.core5.http.protocol.HttpContext;
import org.apache.hc.core5.util.Args;
import org.apache.hc.core5.util.TimeValue;
import org.apache.hc.core5.util.Timeout;

/**
 * Default implementation of the {@link RequestRetryStrategy} interface.
 *
 * @since 5.7
 */
@Contract(threading = ThreadingBehavior.STATELESS)
public class DefaultRequestRetryStrategy implements RequestRetryStrategy {

    private static final TimeValue DEFAULT_TIMEOUT = TimeValue.ofSeconds(1);

    public static final DefaultRequestRetryStrategy INSTANCE = new DefaultRequestRetryStrategy(1, DEFAULT_TIMEOUT);

    private static final List<Class<? extends IOException>> NON_RETRIABLE_ERRORS_LIST =
            Arrays.asList(
                    InterruptedIOException.class,
                    UnknownHostException.class,
                    ConnectException.class,
                    ConnectionClosedException.class,
                    NoRouteToHostException.class,
                    SSLException.class);
    private static final Set<Class<? extends IOException>> NON_RETRIABLE_ERRORS_SET =
            new HashSet<>(NON_RETRIABLE_ERRORS_LIST);

    private final int maxRetries;
    private final TimeValue defaultIoRetryInterval;
    private final TimeValue defaultResponseRetryInterval;

    /**
     * Create the HTTP request retry strategy using the following list of
     * non-retriable exception:<br>
     * <ul>
     * <li>{@link InterruptedIOException}</li>
     * <li>{@link UnknownHostException}</li>
     * <li>{@link ConnectException}</li>
     * <li>{@link ConnectionClosedException}</li>
     * <li>{@link NoRouteToHostException}</li>
     * <li>{@link SSLException}</li>
     * </ul>
     * and retriable HTTP status codes:<br>
     * <ul>
     * <li>SC_TOO_MANY_REQUESTS (429)</li>
     * <li>SC_SERVICE_UNAVAILABLE (503)</li>
     * </ul>
     * Non-idempotent requests are re-sent on those status codes only if the
     * response carries a {@code Retry-After} header.
     * @param maxRetries how many times to retry; 0 means no retries
     * @param defaultIoRetryInterval the default I/O error retry interval between
     * subsequent retries.
     * @param defaultResponseRetryInterval the default response retry interval between
     * subsequent retries if the {@code Retry-After} header is not set
     * or invalid.
     */
    public DefaultRequestRetryStrategy(
            final int maxRetries,
            final TimeValue defaultIoRetryInterval,
            final TimeValue defaultResponseRetryInterval) {
        Args.notNegative(maxRetries, "maxRetries");
        Args.notNull(defaultIoRetryInterval, "defaultIoRetryInterval");
        Args.notNull(defaultResponseRetryInterval, "defaultResponseRetryInterval");
        Args.check(TimeValue.isNonNegative(defaultIoRetryInterval), "Default I/O error retry interval is negative");
        Args.check(TimeValue.isNonNegative(defaultResponseRetryInterval), "Default response retry interval is negative");
        this.maxRetries = maxRetries;
        this.defaultIoRetryInterval = defaultIoRetryInterval;
        this.defaultResponseRetryInterval = defaultResponseRetryInterval;
    }

    public DefaultRequestRetryStrategy(
            final int maxRetries,
            final TimeValue defaultRetryInterval) {
        this(maxRetries, defaultRetryInterval, defaultRetryInterval);
    }

    @Override
    public Optional<TimeValue> retryRequest(
            final HttpRequest request,
            final IOException exception,
            final int execCount,
            final HttpContext context) {
        Args.notNull(request, "request");
        Args.notNull(exception, "exception");

        if (!isCancelled(request) && isRetriable(execCount) && isIdempotent(request) && isRetriable(exception)) {
            return Optional.of(defaultIoRetryInterval);
        }
        return Optional.empty();
    }

    @Override
    public Optional<TimeValue> retryRequest(
            final HttpRequest request,
            final HttpResponse response,
            final int execCount,
            final HttpContext context) {
        Args.notNull(request, "request");
        Args.notNull(response, "response");
        if (!isCancelled(request) && isRetriable(execCount) && isRecoverable(response)
                && (isIdempotent(request) || response.containsHeader(HttpHeaders.RETRY_AFTER))) {
            final TimeValue retryInterval = parseRetryAfter(response);
            if (context != null) {
                final HttpClientContext clientContext = HttpClientContext.cast(context);
                final RequestConfig requestConfig = clientContext.getRequestConfigOrDefault();
                final Timeout responseTimeout = requestConfig.getResponseTimeout();
                if (TimeValue.isPositive(responseTimeout) && retryInterval.compareTo(responseTimeout) > 0) {
                    return Optional.empty();
                }
            }
            return Optional.of(retryInterval);
        }
        return Optional.empty();
    }

    private boolean isCancelled(final HttpRequest request) {
        return request instanceof CancellableDependency && ((CancellableDependency) request).isCancelled();
    }

    /**
     * Determines if the request with the given execution count is retriable.
     */
    protected boolean isRetriable(final int execCount) {
        // Do not retry if over max retries
        return execCount <= this.maxRetries;
    }

    protected TimeValue parseRetryAfter(final HttpResponse response) {
        final Header header = response.getFirstHeader(HttpHeaders.RETRY_AFTER);
        TimeValue retryAfter = null;
        if (header != null) {
            final String value = header.getValue();
            try {
                retryAfter = TimeValue.ofSeconds(Long.parseLong(value));
            } catch (final NumberFormatException ignore) {
                final Instant retryAfterDate = DateUtils.parseStandardDate(value);
                if (retryAfterDate != null) {
                    retryAfter =
                            TimeValue.ofMilliseconds(retryAfterDate.toEpochMilli() - System.currentTimeMillis());
                }
            }

            if (TimeValue.isPositive(retryAfter)) {
                return retryAfter;
            }
        }
        return this.defaultResponseRetryInterval;
    }

    /**
     * Determines if the given exception is retriable.
     * The following exceptions are considered non-retriable:<br>
     * <ul>
     * <li>{@link InterruptedIOException}</li>
     * <li>{@link UnknownHostException}</li>
     * <li>{@link ConnectException}</li>
     * <li>{@link ConnectionClosedException}</li>
     * <li>{@link NoRouteToHostException}</li>
     * <li>{@link SSLException}</li>
     * </ul>
     */
    protected boolean isRetriable(final Exception exception) {
        if (NON_RETRIABLE_ERRORS_SET.contains(exception.getClass())) {
            return false;
        }
        for (final Class<? extends IOException> rejectException : NON_RETRIABLE_ERRORS_LIST) {
            if (rejectException.isInstance(exception)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Determines if the given request is considered idempotent.
     * Handles methods defined as idempotent in the HTTP specification as idempotent.
     *
     * @see Method
     */
    protected boolean isIdempotent(final HttpRequest request) {
        return Method.isIdempotent(request.getMethod());
    }

    /**
     * Determines if the given response is recoverable.
     * The following response status codes are considered recoverable:<br>
     * <ul>
     * <li>SC_TOO_MANY_REQUESTS (429)</li>
     * <li>SC_SERVICE_UNAVAILABLE (503)</li>
     * </ul>
     */
    protected boolean isRecoverable(final HttpResponse response) {
        final int code = response.getCode();
        return code == HttpStatus.SC_TOO_MANY_REQUESTS || code == HttpStatus.SC_SERVICE_UNAVAILABLE;
    }

}
