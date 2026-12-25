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
package org.apache.hc.client5.http.protocol;

import org.apache.hc.client5.http.impl.RequestSupport;
import org.apache.hc.core5.http.HttpRequest;
import org.apache.hc.core5.http.message.BasicHttpRequest;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class TestRequestPath {

    @Test
    void testSameInstanceForUnchangedPath() {
        final HttpClientContext context = HttpClientContext.create();
        final HttpRequest request = new BasicHttpRequest("GET", "/a/b");

        final RequestPath first = RequestPath.of(context, request);
        final RequestPath second = RequestPath.of(context, request);

        Assertions.assertSame(first, second);
    }

    @Test
    void testDifferentInstanceAfterPathChanges() {
        final HttpClientContext context = HttpClientContext.create();
        final HttpRequest request = new BasicHttpRequest("GET", "/a/b");

        final RequestPath first = RequestPath.of(context, request);
        request.setPath("/a/c");
        final RequestPath second = RequestPath.of(context, request);

        Assertions.assertNotSame(first, second);
    }

    @Test
    void testDifferentInstanceForDifferentRequest() {
        final HttpClientContext context = HttpClientContext.create();
        final HttpRequest request1 = new BasicHttpRequest("GET", "/a/b");
        final HttpRequest request2 = new BasicHttpRequest("GET", "/c/d");

        final RequestPath first = RequestPath.of(context, request1);
        final RequestPath second = RequestPath.of(context, request2);

        Assertions.assertNotSame(first, second);
    }

    @Test
    void testNullPathDoesNotThrowOnCreationOrNormalization() {
        final HttpClientContext context = HttpClientContext.create();
        final HttpRequest request = new BasicHttpRequest("GET", (String) null);

        Assertions.assertNull(request.getPath());

        final RequestPath requestPath = RequestPath.of(context, request);
        Assertions.assertEquals("/", requestPath.getNormalized());
        // Pre-existing RequestSupport.extractPathPrefix contract: no null-path guard.
        Assertions.assertThrows(NullPointerException.class, requestPath::getPathPrefix);
    }

    @Test
    void testCookieOriginAndAuthPrefixDivergeForDotSegmentPercentEncoding() {
        final String rawPath = "/a/%2e%2e/c";

        final String cookieOriginPath = RequestAddCookies.normalizeRequestPath(rawPath);
        final String authPathPrefix = RequestSupport.extractPathPrefix(rawPath);

        Assertions.assertEquals("/a/%2e%2e/c", cookieOriginPath);
        Assertions.assertEquals("/", authPathPrefix);
        Assertions.assertNotEquals(cookieOriginPath, authPathPrefix);

        final HttpClientContext context = HttpClientContext.create();
        final HttpRequest request = new BasicHttpRequest("GET", rawPath);
        final RequestPath requestPath = RequestPath.of(context, request);

        Assertions.assertEquals(cookieOriginPath, requestPath.getNormalized());
        Assertions.assertEquals(authPathPrefix, requestPath.getPathPrefix());
    }

}
