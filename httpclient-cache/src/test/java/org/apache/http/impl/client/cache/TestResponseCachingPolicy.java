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
package org.apache.http.impl.client.cache;

import java.util.Date;
import java.util.Random;

import org.apache.http.HttpRequest;
import org.apache.http.HttpResponse;
import org.apache.http.HttpStatus;
import org.apache.http.HttpVersion;
import org.apache.http.ProtocolVersion;
import org.apache.http.client.methods.HttpOptions;
import org.apache.http.client.utils.DateUtils;
import org.apache.http.message.BasicHttpRequest;
import org.apache.http.message.BasicHttpResponse;
import org.apache.http.message.BasicStatusLine;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TestResponseCachingPolicy {

    private static final ProtocolVersion HTTP_1_1 = new ProtocolVersion("HTTP", 1, 1);
    private ResponseCachingPolicy policy;
    private HttpResponse response;
    private HttpRequest request;
    private final int[] acceptableCodes = new int[] { HttpStatus.SC_OK,
            HttpStatus.SC_NON_AUTHORITATIVE_INFORMATION, HttpStatus.SC_MULTIPLE_CHOICES,
            HttpStatus.SC_MOVED_PERMANENTLY, HttpStatus.SC_GONE };
    private Date now;
    private Date tenSecondsFromNow;
    private Date sixSecondsAgo;

    @BeforeEach
    void setUp() throws Exception {
        now = new Date();
        sixSecondsAgo = new Date(now.getTime() - 6 * 1000L);
        tenSecondsFromNow = new Date(now.getTime() + 10 * 1000L);

        policy = new ResponseCachingPolicy(0, true, false, false);
        request = new BasicHttpRequest("GET","/",HTTP_1_1);
        response = new BasicHttpResponse(
                new BasicStatusLine(HTTP_1_1, HttpStatus.SC_OK, ""));
        response.setHeader("Date", DateUtils.formatDate(new Date()));
        response.setHeader("Content-Length", "0");
    }

    @Test
    void testIsGetCacheable() {
        Assertions.assertTrue(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testIsHeadCacheable() {
        policy = new ResponseCachingPolicy(0, true, false, false);
        Assertions.assertTrue(policy.isResponseCacheable("HEAD", response));
    }

    @Test
    void testResponsesToRequestsWithAuthorizationHeadersAreNotCacheableBySharedCache() {
        request = new BasicHttpRequest("GET","/",HTTP_1_1);
        request.setHeader("Authorization","Basic dXNlcjpwYXNzd2Q=");
        Assertions.assertFalse(policy.isResponseCacheable(request,response));
    }

    @Test
    void testResponsesToRequestsWithAuthorizationHeadersAreCacheableByNonSharedCache() {
        policy = new ResponseCachingPolicy(0, false, false, false);
        request = new BasicHttpRequest("GET","/",HTTP_1_1);
        request.setHeader("Authorization","Basic dXNlcjpwYXNzd2Q=");
        Assertions.assertTrue(policy.isResponseCacheable(request,response));
    }

    @Test
    void testAuthorizedResponsesWithSMaxAgeAreCacheable() {
        request = new BasicHttpRequest("GET","/",HTTP_1_1);
        request.setHeader("Authorization","Basic dXNlcjpwYXNzd2Q=");
        response.setHeader("Cache-Control","s-maxage=3600");
        Assertions.assertTrue(policy.isResponseCacheable(request,response));
    }

    @Test
    void testAuthorizedResponsesWithMustRevalidateAreCacheable() {
        request = new BasicHttpRequest("GET","/",HTTP_1_1);
        request.setHeader("Authorization","Basic dXNlcjpwYXNzd2Q=");
        response.setHeader("Cache-Control","must-revalidate");
        Assertions.assertTrue(policy.isResponseCacheable(request,response));
    }

    @Test
    void testAuthorizedResponsesWithCacheControlPublicAreCacheable() {
        request = new BasicHttpRequest("GET","/",HTTP_1_1);
        request.setHeader("Authorization","Basic dXNlcjpwYXNzd2Q=");
        response.setHeader("Cache-Control","public");
        Assertions.assertTrue(policy.isResponseCacheable(request,response));
    }

    @Test
    void testAuthorizedResponsesWithCacheControlMaxAgeAreNotCacheable() {
        request = new BasicHttpRequest("GET","/",HTTP_1_1);
        request.setHeader("Authorization","Basic dXNlcjpwYXNzd2Q=");
        response.setHeader("Cache-Control","max-age=3600");
        Assertions.assertFalse(policy.isResponseCacheable(request,response));
    }

    @Test
    void test203ResponseCodeIsCacheable() {
        response.setStatusCode(HttpStatus.SC_NON_AUTHORITATIVE_INFORMATION);
        Assertions.assertTrue(policy.isResponseCacheable("GET", response));
    }

    @Test
    void test206ResponseCodeIsNotCacheable() {
        response.setStatusCode(HttpStatus.SC_PARTIAL_CONTENT);
        Assertions.assertFalse(policy.isResponseCacheable("GET", response));
    }

    @Test
    void test206ResponseCodeIsNotCacheableUsingSharedPublicCache() {
        policy = new ResponseCachingPolicy(0, true, false, false);

        request.setHeader("Authorization", "Basic QWxhZGRpbjpvcGVuIHNlc2FtZQ==");
        response.setStatusCode(HttpStatus.SC_PARTIAL_CONTENT);
        response.setHeader("Cache-Control", "public");
        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void test300ResponseCodeIsCacheable() {
        response.setStatusCode(HttpStatus.SC_MULTIPLE_CHOICES);
        Assertions.assertTrue(policy.isResponseCacheable("GET", response));
    }

    @Test
    void test301ResponseCodeIsCacheable() {
        response.setStatusCode(HttpStatus.SC_MOVED_PERMANENTLY);
        Assertions.assertTrue(policy.isResponseCacheable("GET", response));
    }

    @Test
    void test410ResponseCodeIsCacheable() {
        response.setStatusCode(HttpStatus.SC_GONE);
        Assertions.assertTrue(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testPlain302ResponseCodeIsNotCacheable() {
        response.setStatusCode(HttpStatus.SC_MOVED_TEMPORARILY);
        response.removeHeaders("Expires");
        response.removeHeaders("Cache-Control");
        Assertions.assertFalse(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testPlain303ResponseCodeIsNotCacheableUnderDefaultBehavior() {
        response.setStatusCode(HttpStatus.SC_SEE_OTHER);
        response.removeHeaders("Expires");
        response.removeHeaders("Cache-Control");
        Assertions.assertFalse(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testPlain303ResponseCodeIsNotCacheableEvenIf303CachingEnabled() {
        policy = new ResponseCachingPolicy(0, true, false, true);
        response.setStatusCode(HttpStatus.SC_SEE_OTHER);
        response.removeHeaders("Expires");
        response.removeHeaders("Cache-Control");
        Assertions.assertFalse(policy.isResponseCacheable("GET", response));
    }


    @Test
    void testPlain307ResponseCodeIsNotCacheable() {
        response.setStatusCode(HttpStatus.SC_TEMPORARY_REDIRECT);
        response.removeHeaders("Expires");
        response.removeHeaders("Cache-Control");
        Assertions.assertFalse(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testNon206WithExplicitExpiresIsCacheable() {
        final int status = getRandomStatus();
        response.setStatusCode(status);
        response.setHeader("Expires", DateUtils.formatDate(new Date()));
        Assertions.assertTrue(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testNon206WithMaxAgeIsCacheable() {
        final int status = getRandomStatus();
        response.setStatusCode(status);
        response.setHeader("Cache-Control", "max-age=0");
        Assertions.assertTrue(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testNon206WithSMaxAgeIsCacheable() {
        final int status = getRandomStatus();
        response.setStatusCode(status);
        response.setHeader("Cache-Control", "s-maxage=0");
        Assertions.assertTrue(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testNon206WithMustRevalidateIsCacheable() {
        final int status = getRandomStatus();
        response.setStatusCode(status);
        response.setHeader("Cache-Control", "must-revalidate");
        Assertions.assertTrue(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testNon206WithProxyRevalidateIsCacheable() {
        final int status = getRandomStatus();
        response.setStatusCode(status);
        response.setHeader("Cache-Control", "proxy-revalidate");
        Assertions.assertTrue(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testNon206WithPublicCacheControlIsCacheable() {
        final int status = getRandomStatus();
        response.setStatusCode(status);
        response.setHeader("Cache-Control", "public");
        Assertions.assertTrue(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testNon206WithPrivateCacheControlIsNotCacheableBySharedCache() {
        final int status = getRandomStatus();
        response.setStatusCode(status);
        response.setHeader("Cache-Control", "private");
        Assertions.assertFalse(policy.isResponseCacheable("GET", response));
    }

    @Test
    void test200ResponseWithPrivateCacheControlIsCacheableByNonSharedCache() {
        policy = new ResponseCachingPolicy(0, false, false, false);
        response.setStatusCode(HttpStatus.SC_OK);
        response.setHeader("Cache-Control", "private");
        Assertions.assertTrue(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testIsGetWithNoCacheCacheable() {
        response.addHeader("Cache-Control", "no-cache");

        Assertions.assertFalse(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testIsHeadWithNoCacheCacheable() {
        response.addHeader("Cache-Control", "no-cache");

        Assertions.assertFalse(policy.isResponseCacheable("HEAD", response));
    }

    @Test
    void testIsGetWithNoStoreCacheable() {
        response.addHeader("Cache-Control", "no-store");

        Assertions.assertFalse(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testIsHeadWithNoStoreCacheable() {
        response.addHeader("Cache-Control", "no-store");

        Assertions.assertFalse(policy.isResponseCacheable("HEAD", response));
    }

    @Test
    void testIsGetWithNoStoreEmbeddedInListCacheable() {
        response.addHeader("Cache-Control", "public, no-store");

        Assertions.assertFalse(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testIsHeadWithNoStoreEmbeddedInListCacheable() {
        response.addHeader("Cache-Control", "public, no-store");

        Assertions.assertFalse(policy.isResponseCacheable("HEAD", response));
    }

    @Test
    void testIsGetWithNoCacheEmbeddedInListCacheable() {
        response.addHeader("Cache-Control", "public, no-cache");

        Assertions.assertFalse(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testIsHeadWithNoCacheEmbeddedInListCacheable() {
        response.addHeader("Cache-Control", "public, no-cache");

        Assertions.assertFalse(policy.isResponseCacheable("HEAD", response));
    }

    @Test
    void testIsGetWithNoCacheEmbeddedInListAfterFirstHeaderCacheable() {
        response.addHeader("Cache-Control", "max-age=20");
        response.addHeader("Cache-Control", "public, no-cache");

        Assertions.assertFalse(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testIsHeadWithNoCacheEmbeddedInListAfterFirstHeaderCacheable() {
        response.addHeader("Cache-Control", "max-age=20");
        response.addHeader("Cache-Control", "public, no-cache");

        Assertions.assertFalse(policy.isResponseCacheable("HEAD", response));
    }

    @Test
    void testIsGetWithNoStoreEmbeddedInListAfterFirstHeaderCacheable() {
        response.addHeader("Cache-Control", "max-age=20");
        response.addHeader("Cache-Control", "public, no-store");

        Assertions.assertFalse(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testIsHeadWithNoStoreEmbeddedInListAfterFirstHeaderCacheable() {
        response.addHeader("Cache-Control", "max-age=20");
        response.addHeader("Cache-Control", "public, no-store");

        Assertions.assertFalse(policy.isResponseCacheable("HEAD", response));
    }

    @Test
    void testIsGetWithAnyCacheControlCacheable() {
        response.addHeader("Cache-Control", "max=10");

        Assertions.assertTrue(policy.isResponseCacheable("GET", response));

        response = new BasicHttpResponse(
                new BasicStatusLine(HTTP_1_1, HttpStatus.SC_OK, ""));
        response.setHeader("Date", DateUtils.formatDate(new Date()));
        response.addHeader("Cache-Control", "no-transform");
        response.setHeader("Content-Length", "0");

        Assertions.assertTrue(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testIsHeadWithAnyCacheControlCacheable() {
        policy = new ResponseCachingPolicy(0, true, false, false);
        response.addHeader("Cache-Control", "max=10");

        Assertions.assertTrue(policy.isResponseCacheable("HEAD", response));

        response = new BasicHttpResponse(
                new BasicStatusLine(HTTP_1_1, HttpStatus.SC_OK, ""));
        response.setHeader("Date", DateUtils.formatDate(new Date()));
        response.addHeader("Cache-Control", "no-transform");
        response.setHeader("Content-Length", "0");

        Assertions.assertTrue(policy.isResponseCacheable("HEAD", response));
    }

    @Test
    void testIsGetWithout200Cacheable() {
        HttpResponse response404 = new BasicHttpResponse(new BasicStatusLine(HTTP_1_1,
                HttpStatus.SC_NOT_FOUND, ""));

        Assertions.assertFalse(policy.isResponseCacheable("GET", response404));

        response404 = new BasicHttpResponse(new BasicStatusLine(HTTP_1_1,
                HttpStatus.SC_GATEWAY_TIMEOUT, ""));

        Assertions.assertFalse(policy.isResponseCacheable("GET", response404));
    }

    @Test
    void testIsHeadWithout200Cacheable() {
        HttpResponse response404 = new BasicHttpResponse(new BasicStatusLine(HTTP_1_1,
                HttpStatus.SC_NOT_FOUND, ""));

        Assertions.assertFalse(policy.isResponseCacheable("HEAD", response404));

        response404 = new BasicHttpResponse(new BasicStatusLine(HTTP_1_1,
                HttpStatus.SC_GATEWAY_TIMEOUT, ""));

        Assertions.assertFalse(policy.isResponseCacheable("HEAD", response404));
    }

    @Test
    void testVaryStarIsNotCacheable() {
        response.setHeader("Vary", "*");
        Assertions.assertFalse(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testVaryStarIsNotCacheableUsingSharedPublicCache() {
        policy = new ResponseCachingPolicy(0, true, false, false);

        request.setHeader("Authorization", "Basic QWxhZGRpbjpvcGVuIHNlc2FtZQ==");
        response.setHeader("Cache-Control", "public");
        response.setHeader("Vary", "*");
        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void testIsGetWithVaryHeaderCacheable() {
        response.addHeader("Vary", "Accept-Encoding");
        Assertions.assertTrue(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testIsHeadWithVaryHeaderCacheable() {
        policy = new ResponseCachingPolicy(0, true, false, false);
        response.addHeader("Vary", "Accept-Encoding");
        Assertions.assertTrue(policy.isResponseCacheable("HEAD", response));
    }

    @Test
    void testIsArbitraryMethodCacheable() {

        Assertions.assertFalse(policy.isResponseCacheable("PUT", response));

        Assertions.assertFalse(policy.isResponseCacheable("get", response));
    }

    @Test
    void testIsArbitraryMethodCacheableUsingSharedPublicCache() {
        policy = new ResponseCachingPolicy(0, true, false, false);

        request = new HttpOptions("http://foo.example.com/");
        request.setHeader("Authorization", "Basic QWxhZGRpbjpvcGVuIHNlc2FtZQ==");
        response.setStatusCode(HttpStatus.SC_NO_CONTENT);
        response.setHeader("Cache-Control", "public");

        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void testResponsesToRequestsWithNoStoreAreNotCacheable() {
        request.setHeader("Cache-Control","no-store");
        response.setHeader("Cache-Control","public");
        Assertions.assertFalse(policy.isResponseCacheable(request,response));
    }

    @Test
    void testResponsesWithMultipleAgeHeadersAreNotCacheable() {
        response.addHeader("Age", "3");
        response.addHeader("Age", "5");
        Assertions.assertFalse(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testResponsesWithMultipleAgeHeadersAreNotCacheableUsingSharedPublicCache() {
        policy = new ResponseCachingPolicy(0, true, false, false);

        request.setHeader("Authorization", "Basic QWxhZGRpbjpvcGVuIHNlc2FtZQ==");
        response.setHeader("Cache-Control", "public");
        response.addHeader("Age", "3");
        response.addHeader("Age", "5");
        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void testResponsesWithMultipleDateHeadersAreNotCacheable() {
        response.addHeader("Date", DateUtils.formatDate(now));
        response.addHeader("Date", DateUtils.formatDate(sixSecondsAgo));
        Assertions.assertFalse(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testResponsesWithMultipleDateHeadersAreNotCacheableUsingSharedPublicCache() {
        policy = new ResponseCachingPolicy(0, true, false, false);

        request.setHeader("Authorization", "Basic QWxhZGRpbjpvcGVuIHNlc2FtZQ==");
        response.setHeader("Cache-Control", "public");
        response.addHeader("Date", DateUtils.formatDate(now));
        response.addHeader("Date", DateUtils.formatDate(sixSecondsAgo));
        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void testResponsesWithMalformedDateHeadersAreNotCacheable() {
        response.addHeader("Date", "garbage");
        Assertions.assertFalse(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testResponsesWithMalformedDateHeadersAreNotCacheableUsingSharedPublicCache() {
        policy = new ResponseCachingPolicy(0, true, false, false);

        request.setHeader("Authorization", "Basic QWxhZGRpbjpvcGVuIHNlc2FtZQ==");
        response.setHeader("Cache-Control", "public");
        response.addHeader("Date", "garbage");
        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void testResponsesWithMultipleExpiresHeadersAreNotCacheable() {
        response.addHeader("Expires", DateUtils.formatDate(now));
        response.addHeader("Expires", DateUtils.formatDate(sixSecondsAgo));
        Assertions.assertFalse(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testResponsesWithMultipleExpiresHeadersAreNotCacheableUsingSharedPublicCache() {
        policy = new ResponseCachingPolicy(0, true, false, false);

        request.setHeader("Authorization", "Basic QWxhZGRpbjpvcGVuIHNlc2FtZQ==");
        response.setHeader("Cache-Control", "public");
        response.addHeader("Expires", DateUtils.formatDate(now));
        response.addHeader("Expires", DateUtils.formatDate(sixSecondsAgo));
        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void testResponsesWithoutDateHeadersAreNotCacheable() {
        response.removeHeaders("Date");
        Assertions.assertFalse(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testResponseThatHasTooMuchContentIsNotCacheable() {
        response.setHeader("Content-Length", "9000");
        Assertions.assertFalse(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testResponseThatHasTooMuchContentIsNotCacheableUsingSharedPublicCache() {
        policy = new ResponseCachingPolicy(0, true, false, false);

        request.setHeader("Authorization", "Basic QWxhZGRpbjpvcGVuIHNlc2FtZQ==");
        response.setHeader("Cache-Control", "public");
        response.setHeader("Content-Length", "9000");
        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void testResponsesThatAreSmallEnoughAreCacheable() {
        response.setHeader("Content-Length", "0");
        Assertions.assertTrue(policy.isResponseCacheable("GET", response));
    }

    @Test
    void testResponsesToGETWithQueryParamsButNoExplicitCachingAreNotCacheable() {
        request = new BasicHttpRequest("GET", "/foo?s=bar");
        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void testResponsesToHEADWithQueryParamsButNoExplicitCachingAreNotCacheable() {
        request = new BasicHttpRequest("HEAD", "/foo?s=bar");
        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void testResponsesToGETWithQueryParamsButNoExplicitCachingAreNotCacheableEvenWhen1_0QueryCachingDisabled() {
        policy = new ResponseCachingPolicy(0, true, true, false);
        request = new BasicHttpRequest("GET", "/foo?s=bar");
        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void testResponsesToHEADWithQueryParamsButNoExplicitCachingAreNotCacheableEvenWhen1_0QueryCachingDisabled() {
        policy = new ResponseCachingPolicy(0, true, true, false);
        request = new BasicHttpRequest("HEAD", "/foo?s=bar");
        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void testResponsesToGETWithQueryParamsAndExplicitCachingAreCacheable() {
        request = new BasicHttpRequest("GET", "/foo?s=bar");
        response.setHeader("Date", DateUtils.formatDate(now));
        response.setHeader("Expires", DateUtils.formatDate(tenSecondsFromNow));
        Assertions.assertTrue(policy.isResponseCacheable(request, response));
    }

    @Test
    void testResponsesToHEADWithQueryParamsAndExplicitCachingAreCacheable() {
        policy = new ResponseCachingPolicy(0, true, false, false);
        request = new BasicHttpRequest("HEAD", "/foo?s=bar");
        response.setHeader("Date", DateUtils.formatDate(now));
        response.setHeader("Expires", DateUtils.formatDate(tenSecondsFromNow));
        Assertions.assertTrue(policy.isResponseCacheable(request, response));
    }

    @Test
    void testResponsesToGETWithQueryParamsAndExplicitCachingAreCacheableEvenWhen1_0QueryCachingDisabled() {
        policy = new ResponseCachingPolicy(0, true, true, false);
        request = new BasicHttpRequest("GET", "/foo?s=bar");
        response.setHeader("Date", DateUtils.formatDate(now));
        response.setHeader("Expires", DateUtils.formatDate(tenSecondsFromNow));
        Assertions.assertTrue(policy.isResponseCacheable(request, response));
    }

    @Test
    void testResponsesToHEADWithQueryParamsAndExplicitCachingAreCacheableEvenWhen1_0QueryCachingDisabled() {
        policy = new ResponseCachingPolicy(0, true, true, false);
        request = new BasicHttpRequest("HEAD", "/foo?s=bar");
        response.setHeader("Date", DateUtils.formatDate(now));
        response.setHeader("Expires", DateUtils.formatDate(tenSecondsFromNow));
        Assertions.assertTrue(policy.isResponseCacheable(request, response));
    }

    @Test
    void getsWithQueryParametersDirectlyFrom1_0OriginsAreNotCacheable() {
        request = new BasicHttpRequest("GET", "/foo?s=bar");
        response = new BasicHttpResponse(HttpVersion.HTTP_1_0, HttpStatus.SC_OK, "OK");
        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void headsWithQueryParametersDirectlyFrom1_0OriginsAreNotCacheable() {
        request = new BasicHttpRequest("HEAD", "/foo?s=bar");
        response = new BasicHttpResponse(HttpVersion.HTTP_1_0, HttpStatus.SC_OK, "OK");
        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void getsWithQueryParametersDirectlyFrom1_0OriginsAreNotCacheableEvenWithSetting() {
        policy = new ResponseCachingPolicy(0, true, true, false);
        request = new BasicHttpRequest("GET", "/foo?s=bar");
        response = new BasicHttpResponse(HttpVersion.HTTP_1_0, HttpStatus.SC_OK, "OK");
        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void headsWithQueryParametersDirectlyFrom1_0OriginsAreNotCacheableEvenWithSetting() {
        policy = new ResponseCachingPolicy(0, true, true, false);
        request = new BasicHttpRequest("HEAD", "/foo?s=bar");
        response = new BasicHttpResponse(HttpVersion.HTTP_1_0, HttpStatus.SC_OK, "OK");
        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void getsWithQueryParametersDirectlyFrom1_0OriginsAreCacheableWithExpires() {
        request = new BasicHttpRequest("GET", "/foo?s=bar");
        response = new BasicHttpResponse(HttpVersion.HTTP_1_0, HttpStatus.SC_OK, "OK");
        response.setHeader("Date", DateUtils.formatDate(now));
        response.setHeader("Expires", DateUtils.formatDate(tenSecondsFromNow));
        Assertions.assertTrue(policy.isResponseCacheable(request, response));
    }

    @Test
    void headsWithQueryParametersDirectlyFrom1_0OriginsAreCacheableWithExpires() {
        policy = new ResponseCachingPolicy(0, true, false, false);
        request = new BasicHttpRequest("HEAD", "/foo?s=bar");
        response = new BasicHttpResponse(HttpVersion.HTTP_1_0, HttpStatus.SC_OK, "OK");
        response.setHeader("Date", DateUtils.formatDate(now));
        response.setHeader("Expires", DateUtils.formatDate(tenSecondsFromNow));
        Assertions.assertTrue(policy.isResponseCacheable(request, response));
    }

    @Test
    void getsWithQueryParametersDirectlyFrom1_0OriginsCanBeNotCacheableEvenWithExpires() {
        policy = new ResponseCachingPolicy(0, true, true, false);
        request = new BasicHttpRequest("GET", "/foo?s=bar");
        response = new BasicHttpResponse(HttpVersion.HTTP_1_0, HttpStatus.SC_OK, "OK");
        response.setHeader("Date", DateUtils.formatDate(now));
        response.setHeader("Expires", DateUtils.formatDate(tenSecondsFromNow));
        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void headsWithQueryParametersDirectlyFrom1_0OriginsCanBeNotCacheableEvenWithExpires() {
        policy = new ResponseCachingPolicy(0, true, true, false);
        request = new BasicHttpRequest("HEAD", "/foo?s=bar");
        response = new BasicHttpResponse(HttpVersion.HTTP_1_0, HttpStatus.SC_OK, "OK");
        response.setHeader("Date", DateUtils.formatDate(now));
        response.setHeader("Expires", DateUtils.formatDate(tenSecondsFromNow));
        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void getsWithQueryParametersFrom1_0OriginsViaProxiesAreNotCacheable() {
        request = new BasicHttpRequest("GET", "/foo?s=bar");
        response.setHeader("Via", "1.0 someproxy");
        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void headsWithQueryParametersFrom1_0OriginsViaProxiesAreNotCacheable() {
        request = new BasicHttpRequest("HEAD", "/foo?s=bar");
        response.setHeader("Via", "1.0 someproxy");
        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void getsWithQueryParametersFrom1_0OriginsViaProxiesAreCacheableWithExpires() {
        request = new BasicHttpRequest("GET", "/foo?s=bar");
        response.setHeader("Date", DateUtils.formatDate(now));
        response.setHeader("Expires", DateUtils.formatDate(tenSecondsFromNow));
        response.setHeader("Via", "1.0 someproxy");
        Assertions.assertTrue(policy.isResponseCacheable(request, response));
    }

    @Test
    void headsWithQueryParametersFrom1_0OriginsViaProxiesAreCacheableWithExpires() {
        policy = new ResponseCachingPolicy(0, true, false, false);
        request = new BasicHttpRequest("HEAD", "/foo?s=bar");
        response.setHeader("Date", DateUtils.formatDate(now));
        response.setHeader("Expires", DateUtils.formatDate(tenSecondsFromNow));
        response.setHeader("Via", "1.0 someproxy");
        Assertions.assertTrue(policy.isResponseCacheable(request, response));
    }

    @Test
    void getsWithQueryParametersFrom1_0OriginsViaProxiesCanNotBeCacheableEvenWithExpires() {
        policy = new ResponseCachingPolicy(0, true, true, true);
        request = new BasicHttpRequest("GET", "/foo?s=bar");
        response.setHeader("Date", DateUtils.formatDate(now));
        response.setHeader("Expires", DateUtils.formatDate(tenSecondsFromNow));
        response.setHeader("Via", "1.0 someproxy");
        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void headsWithQueryParametersFrom1_0OriginsViaProxiesCanNotBeCacheableEvenWithExpires() {
        policy = new ResponseCachingPolicy(0, true, true, true);
        request = new BasicHttpRequest("HEAD", "/foo?s=bar");
        response.setHeader("Date", DateUtils.formatDate(now));
        response.setHeader("Expires", DateUtils.formatDate(tenSecondsFromNow));
        response.setHeader("Via", "1.0 someproxy");
        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void getsWithQueryParametersFrom1_0OriginsViaExplicitProxiesAreCacheableWithExpires() {
        request = new BasicHttpRequest("GET", "/foo?s=bar");
        response.setHeader("Date", DateUtils.formatDate(now));
        response.setHeader("Expires", DateUtils.formatDate(tenSecondsFromNow));
        response.setHeader("Via", "HTTP/1.0 someproxy");
        Assertions.assertTrue(policy.isResponseCacheable(request, response));
    }

    @Test
    void headsWithQueryParametersFrom1_0OriginsViaExplicitProxiesAreCacheableWithExpires() {
        policy = new ResponseCachingPolicy(0, true, false, false);
        request = new BasicHttpRequest("HEAD", "/foo?s=bar");
        response.setHeader("Date", DateUtils.formatDate(now));
        response.setHeader("Expires", DateUtils.formatDate(tenSecondsFromNow));
        response.setHeader("Via", "HTTP/1.0 someproxy");
        Assertions.assertTrue(policy.isResponseCacheable(request, response));
    }

    @Test
    void getsWithQueryParametersFrom1_0OriginsViaExplicitProxiesCanNotBeCacheableEvenWithExpires() {
        policy = new ResponseCachingPolicy(0, true, true, true);
        request = new BasicHttpRequest("GET", "/foo?s=bar");
        response.setHeader("Date", DateUtils.formatDate(now));
        response.setHeader("Expires", DateUtils.formatDate(tenSecondsFromNow));
        response.setHeader("Via", "HTTP/1.0 someproxy");
        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void headsWithQueryParametersFrom1_0OriginsViaExplicitProxiesCanNotBeCacheableEvenWithExpires() {
        policy = new ResponseCachingPolicy(0, true, true, true);
        request = new BasicHttpRequest("HEAD", "/foo?s=bar");
        response.setHeader("Date", DateUtils.formatDate(now));
        response.setHeader("Expires", DateUtils.formatDate(tenSecondsFromNow));
        response.setHeader("Via", "HTTP/1.0 someproxy");
        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void getsWithQueryParametersFrom1_1OriginsVia1_0ProxiesAreCacheableWithExpires() {
        request = new BasicHttpRequest("GET", "/foo?s=bar");
        response = new BasicHttpResponse(HttpVersion.HTTP_1_0, HttpStatus.SC_OK, "OK");
        response.setHeader("Date", DateUtils.formatDate(now));
        response.setHeader("Expires", DateUtils.formatDate(tenSecondsFromNow));
        response.setHeader("Via", "1.1 someproxy");
        Assertions.assertTrue(policy.isResponseCacheable(request, response));
    }

    @Test
    void headsWithQueryParametersFrom1_1OriginsVia1_0ProxiesAreCacheableWithExpires() {
        policy = new ResponseCachingPolicy(0, true, false, false);
        request = new BasicHttpRequest("HEAD", "/foo?s=bar");
        response = new BasicHttpResponse(HttpVersion.HTTP_1_0, HttpStatus.SC_OK, "OK");
        response.setHeader("Date", DateUtils.formatDate(now));
        response.setHeader("Expires", DateUtils.formatDate(tenSecondsFromNow));
        response.setHeader("Via", "1.1 someproxy");
        Assertions.assertTrue(policy.isResponseCacheable(request, response));
    }

    @Test
    void notCacheableIfExpiresEqualsDateAndNoCacheControl() {
        response.setHeader("Date", DateUtils.formatDate(now));
        response.setHeader("Expires", DateUtils.formatDate(now));
        response.removeHeaders("Cache-Control");
        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void notCacheableIfExpiresPrecedesDateAndNoCacheControl() {
        response.setHeader("Date", DateUtils.formatDate(now));
        response.setHeader("Expires", DateUtils.formatDate(sixSecondsAgo));
        response.removeHeaders("Cache-Control");
        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void test302WithExplicitCachingHeaders() {
        response.setStatusCode(HttpStatus.SC_MOVED_TEMPORARILY);
        response.setHeader("Date", DateUtils.formatDate(now));
        response.setHeader("Cache-Control","max-age=300");
        Assertions.assertTrue(policy.isResponseCacheable(request, response));
    }

    @Test
    void test303WithExplicitCachingHeadersUnderDefaultBehavior() {
        // RFC 2616 says: 303 should not be cached
        response.setStatusCode(HttpStatus.SC_SEE_OTHER);
        response.setHeader("Date", DateUtils.formatDate(now));
        response.setHeader("Cache-Control","max-age=300");
        Assertions.assertFalse(policy.isResponseCacheable(request, response));
    }

    @Test
    void test303WithExplicitCachingHeadersWhenPermittedByConfig() {
        // HTTPbis working group says ok if explicitly indicated by
        // response headers
        policy = new ResponseCachingPolicy(0, true, false, true);
        response.setStatusCode(HttpStatus.SC_SEE_OTHER);
        response.setHeader("Date", DateUtils.formatDate(now));
        response.setHeader("Cache-Control","max-age=300");
        Assertions.assertTrue(policy.isResponseCacheable(request, response));
    }

    @Test
    void test307WithExplicitCachingHeaders() {
        response.setStatusCode(HttpStatus.SC_TEMPORARY_REDIRECT);
        response.setHeader("Date", DateUtils.formatDate(now));
        response.setHeader("Cache-Control","max-age=300");
        Assertions.assertTrue(policy.isResponseCacheable(request, response));
    }

    @Test
    void otherStatusCodesAreCacheableWithExplicitCachingHeaders() {
        response.setStatusCode(HttpStatus.SC_NOT_FOUND);
        response.setHeader("Date", DateUtils.formatDate(now));
        response.setHeader("Cache-Control","max-age=300");
        Assertions.assertTrue(policy.isResponseCacheable(request, response));
    }

    private int getRandomStatus() {
        final int rnd = new Random().nextInt(acceptableCodes.length);

        return acceptableCodes[rnd];
    }
}
