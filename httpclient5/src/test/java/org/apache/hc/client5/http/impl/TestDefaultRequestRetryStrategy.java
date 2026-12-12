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

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.stream.Stream;

import javax.net.ssl.SSLException;
import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLProtocolException;

import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.protocol.HttpClientContext;
import org.apache.hc.client5.http.utils.DateUtils;
import org.apache.hc.core5.http.ConnectionClosedException;
import org.apache.hc.core5.http.HttpHeaders;
import org.apache.hc.core5.http.HttpRequest;
import org.apache.hc.core5.http.HttpResponse;
import org.apache.hc.core5.http.Method;
import org.apache.hc.core5.http.message.BasicHttpRequest;
import org.apache.hc.core5.http.message.BasicHttpResponse;
import org.apache.hc.core5.util.TimeValue;
import org.apache.hc.core5.util.Timeout;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

class TestDefaultRequestRetryStrategy {

    private static final TimeValue TIMEOUT = TimeValue.ofMilliseconds(1234L);

    private DefaultRequestRetryStrategy retryStrategy;

    @BeforeEach
    void setup() {
        retryStrategy = new DefaultRequestRetryStrategy(3, TIMEOUT);
    }

    private static Stream<Arguments> nonRecoverableExceptions() {
        return Stream.of(
                Arguments.arguments(new SocketTimeoutException()),
                Arguments.arguments(new ConnectException()),
                Arguments.arguments(new ConnectionClosedException()),
                Arguments.arguments(new NoRouteToHostException()),
                Arguments.arguments(new SSLException("boom")),
                Arguments.arguments(new SSLHandshakeException("boom")),
                Arguments.arguments(new SSLProtocolException("boom")),
                Arguments.arguments(new UnknownHostException())
        );
    }

    @ParameterizedTest
    @MethodSource("nonRecoverableExceptions")
    void testNonRetriableException(final IOException exception) {
        assertThat(retryStrategy.isRetriable(exception)).isFalse();
    }

    @Test
    void testRetriableException() {
        assertThat(retryStrategy.isRetriable(new IOException())).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = Method.class, mode = EnumSource.Mode.INCLUDE,
            names = {"GET", "HEAD", "PUT", "DELETE", "TRACE", "OPTIONS", "QUERY"})
    void testIdempotentRequest(final Method httpMethod) {
        assertThat(retryStrategy.isIdempotent(new BasicHttpRequest(httpMethod, "/")))
                .isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = Method.class, mode = EnumSource.Mode.INCLUDE,
            names = {"POST", "CONNECT", "PATCH"})
    void testNonIdempotentRequest(final Method httpMethod) {
        assertThat(retryStrategy.isIdempotent(new BasicHttpRequest(httpMethod, "/")))
                .isFalse();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2, 3})
    void testNonRetriableExecCount(final int execCount) {
        assertThat(retryStrategy.isRetriable(execCount)).isTrue();
    }

    @Test
    void testRetriableExecCount() {
        assertThat(retryStrategy.isRetriable(4)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(ints = {429, 503})
    void testRecoverableResponse(final int code) {
        assertThat(retryStrategy.isRecoverable(new BasicHttpResponse(code))).isTrue();
    }

    @ParameterizedTest
    @ValueSource(ints = {300, 400, 500})
    void testNonRecoverableResponse(final int code) {
        assertThat(retryStrategy.isRecoverable(new BasicHttpResponse(code))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(ints = {300, 400, 401, 403, 404, 429, 500, 503})
    void testRetryRequestByResponseStatus(final int code) {
        final HttpGet request = new HttpGet("/");
        final HttpResponse response = new BasicHttpResponse(code, "Oopsie");
        final Optional<TimeValue> retryInterval = retryStrategy.retryRequest(request, response, 1, null);

        if (retryStrategy.isRecoverable(response)) {
            assertThat(retryInterval).isPresent().hasValue(TIMEOUT);
        } else {
            assertThat(retryInterval).isNotPresent();
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2, 3, 4, 10})
    void testRetryRequestByExecCount(final int execCount) {
        final HttpGet request = new HttpGet("/");
        final HttpResponse response = new BasicHttpResponse(503, "Oopsie");
        final Optional<TimeValue> retryInterval = retryStrategy.retryRequest(request, response, execCount, null);

        if (retryStrategy.isRetriable(execCount)) {
            assertThat(retryInterval).isPresent().hasValue(TIMEOUT);
        } else {
            assertThat(retryInterval).isNotPresent();
        }
    }

    @Test
    void testRetryRequestNoRetryOnAbortedRequests() {
        final HttpGet request = new HttpGet("/");
        request.cancel();

        final Optional<TimeValue> retryInterval = retryStrategy.retryRequest(request, new IOException(), 1, null);
        assertThat(retryInterval).isNotPresent();
    }

    @ParameterizedTest
    @MethodSource("nonRecoverableExceptions")
    void testRetryRequestNoRetryByNonRecoverableException(final IOException exception) {
        final HttpGet request = new HttpGet("/");

        final Optional<TimeValue> retryInterval = retryStrategy.retryRequest(request, exception, 1, null);
        assertThat(retryInterval).isNotPresent();
    }

    @Test
    void testRetryRequestRetryOnRecoverableException() {
        final HttpGet request = new HttpGet("/");

        final Optional<TimeValue> retryInterval = retryStrategy.retryRequest(request, new IOException(), 1, null);
        assertThat(retryInterval).isPresent().hasValue(TIMEOUT);
    }

    @ParameterizedTest
    @EnumSource(value = Method.class, mode = EnumSource.Mode.MATCH_ALL)
    void testRetryRequestRetryOnMethod(final Method httpMethod) {
        final HttpRequest request = new BasicHttpRequest(httpMethod, "/");

        final Optional<TimeValue> retryInterval = retryStrategy.retryRequest(request, new IOException(), 1, null);
        if (retryStrategy.isIdempotent(request)) {
            assertThat(retryInterval).isPresent().hasValue(TIMEOUT);
        } else {
            assertThat(retryInterval).isNotPresent();
        }
    }

    @ParameterizedTest
    @EnumSource(value = Method.class, mode = EnumSource.Mode.MATCH_ALL)
    void testRetryRequestByResponseOnMethod(final Method httpMethod) {
        final HttpRequest request = new BasicHttpRequest(httpMethod, "/");
        final HttpResponse response = new BasicHttpResponse(503, "Oopsie");

        final Optional<TimeValue> retryInterval = retryStrategy.retryRequest(request, response, 1, null);
        if (retryStrategy.isIdempotent(request)) {
            assertThat(retryInterval).isPresent().hasValue(TIMEOUT);
        } else {
            assertThat(retryInterval).isNotPresent();
        }
    }

    @ParameterizedTest
    @EnumSource(value = Method.class, mode = EnumSource.Mode.INCLUDE, names = {"POST", "PATCH"})
    void testRetryRequestByResponseOnNonIdempotentMethodWithRetryAfter(final Method httpMethod) {
        final HttpRequest request = new BasicHttpRequest(httpMethod, "/");
        final HttpResponse response = new BasicHttpResponse(503, "Oopsie");
        response.setHeader(HttpHeaders.RETRY_AFTER, "2");

        final Optional<TimeValue> retryInterval = retryStrategy.retryRequest(request, response, 1, null);
        assertThat(retryInterval).isPresent().hasValue(TimeValue.ofSeconds(2));
    }

    @Test
    void testParseRetryAfterNoHeader() {
        final HttpResponse response = new BasicHttpResponse(503, "Oopsie");

        final TimeValue timeValue = retryStrategy.parseRetryAfter(response);
        assertThat(timeValue).isEqualTo(TIMEOUT);
    }

    @Test
    void testParseRetryAfterAsLong() {
        final HttpResponse response = new BasicHttpResponse(503, "Oopsie");
        response.setHeader(HttpHeaders.RETRY_AFTER, "321");

        final TimeValue timeValue = retryStrategy.parseRetryAfter(response);
        assertThat(timeValue).isEqualTo(TimeValue.ofSeconds(321));
    }

    @Test
    void testParseRetryAfterAsDate() {
        final HttpResponse response = new BasicHttpResponse(503, "Oopsie");
        response.setHeader(HttpHeaders.RETRY_AFTER, DateUtils.formatStandardDate(Instant.now().plus(100, ChronoUnit.SECONDS)));

        final TimeValue timeValue = retryStrategy.parseRetryAfter(response);
        assertThat(timeValue).isGreaterThan(TimeValue.ZERO_MILLISECONDS).isNotEqualByComparingTo(TIMEOUT);
    }

    @Test
    void testRetryAfterHeaderAsPastDate() {
        final HttpResponse response = new BasicHttpResponse(503, "Oopsie");
        response.setHeader(HttpHeaders.RETRY_AFTER, DateUtils.formatStandardDate(Instant.now().minus(100, ChronoUnit.SECONDS)));

        final TimeValue timeValue = retryStrategy.parseRetryAfter(response);
        assertThat(timeValue).isEqualTo(TIMEOUT);
    }

    @Test
    void testRetryAfterHeaderInvalidHeader() {
        final HttpResponse response = new BasicHttpResponse(503, "Oopsie");
        response.setHeader(HttpHeaders.RETRY_AFTER, "Stuff");

        final TimeValue timeValue = retryStrategy.parseRetryAfter(response);
        assertThat(timeValue).isEqualTo(TIMEOUT);
    }

    @Test
    void testRetryRequestByResponseWithRetryAfter() {
        final HttpGet request = new HttpGet("/");
        final HttpResponse response = new BasicHttpResponse(503, "Oopsie");
        response.setHeader(HttpHeaders.RETRY_AFTER, "321");

        final Optional<TimeValue> retryInterval = retryStrategy.retryRequest(request, response, 1, null);
        assertThat(retryInterval).isPresent().hasValue(TimeValue.ofSeconds(321));
    }

    @Test
    void testRetryRequestByResponseWithNoResponseTimeout() {
        final HttpGet request = new HttpGet("/");
        final HttpResponse response = new BasicHttpResponse(503, "Oopsie");
        response.setHeader(HttpHeaders.RETRY_AFTER, "321");

        final Optional<TimeValue> retryInterval = retryStrategy.retryRequest(request, response, 1, null);
        assertThat(retryInterval).isPresent().hasValue(TimeValue.ofSeconds(321));
    }

    @Test
    void testRetryRequestByResponseWithResponseTimeout() {
        final HttpGet request = new HttpGet("/");
        final HttpResponse response = new BasicHttpResponse(503, "Oopsie");
        response.setHeader(HttpHeaders.RETRY_AFTER, "321");

        final Optional<TimeValue> retryInterval = retryStrategy.retryRequest(request, response, 1, null);
        assertThat(retryInterval).isPresent().hasValue(TimeValue.ofSeconds(321));
    }

    @Test
    void testRetryRequestWithResponseTimeoutLessRetryAfter() {
        final HttpGet request = new HttpGet("/");
        final HttpResponse response = new BasicHttpResponse(503, "Oopsie");
        response.setHeader(HttpHeaders.RETRY_AFTER, "321");

        final HttpClientContext context = HttpClientContext.create();
        context.setRequestConfig(RequestConfig.custom()
                .setResponseTimeout(Timeout.ofSeconds(10))
                .build());

        final Optional<TimeValue> retryInterval = retryStrategy.retryRequest(request, response, 1, context);
        assertThat(retryInterval).isNotPresent();
    }

    @Test
    void testRetryRequestWithResponseTimeoutLessDefaultInterval() {
        final HttpGet request = new HttpGet("/");
        final HttpResponse response = new BasicHttpResponse(503, "Oopsie");

        final HttpClientContext context = HttpClientContext.create();
        context.setRequestConfig(RequestConfig.custom()
                .setResponseTimeout(Timeout.ofSeconds(1))
                .build());

        final Optional<TimeValue> retryInterval = retryStrategy.retryRequest(request, response, 1, context);
        assertThat(retryInterval).isNotPresent();
    }

    @Test
    void testRetryRequestWithResponseTimeoutGreaterRetryAfter() {
        final HttpGet request = new HttpGet("/");
        final HttpResponse response = new BasicHttpResponse(503, "Oopsie");
        response.setHeader(HttpHeaders.RETRY_AFTER, "321");

        final HttpClientContext context = HttpClientContext.create();
        context.setRequestConfig(RequestConfig.custom()
                .setResponseTimeout(Timeout.ofSeconds(322))
                .build());

        final Optional<TimeValue> retryInterval = retryStrategy.retryRequest(request, response, 1, context);
        assertThat(retryInterval).isPresent().hasValue(TimeValue.ofSeconds(321));
    }

}
