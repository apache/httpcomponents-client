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
package org.apache.hc.core5.websocket.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URISyntaxException;

import org.apache.hc.core5.http.HttpHeaders;
import org.apache.hc.core5.http.HttpRequest;
import org.apache.hc.core5.http.message.BasicHttpRequest;
import org.apache.hc.core5.net.URIAuthority;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class WebSocketOriginPolicyTest {

    private static HttpRequest request(final String scheme, final String host) throws URISyntaxException {
        final BasicHttpRequest request = new BasicHttpRequest("GET", "/ws");
        request.setScheme(scheme);
        request.setAuthority(URIAuthority.create(host));
        return request;
    }

    @ParameterizedTest
    @CsvSource({
            "https://example.com,       https, example.com,      true",
            "https://EXAMPLE.com,       https, example.com,      true",
            "https://example.com,       https, example.com:443,  true",
            "https://example.com:443,   https, example.com,      true",
            "http://example.com,        http,  example.com:80,   true",
            "http://example.com:8080,   http,  example.com:8080, true",
            "http://[::1]:8080,         http,  [::1]:8080,       true",
            "https://my_host.example.com, https, my_host.example.com, true",
            "https://xn--bcher-kva.example, https, xn--bcher-kva.example, true",
            "https://xn--bcher-kva.example, https, XN--BCHER-KVA.example, true",
            "https://xn--bcher-kva.example, https, b\u00fccher.example, true",
            "https://www.xn--bcher-kva.example, https, www.xn--bcher-kva.example, true",
            // TLS ends at a proxy
            "https://example.com,       http,  example.com,      true",
            "https://evil.org,          https, example.com,      false",
            "https://www.example.com,   https, example.com,      false",
            "https://example.com.evil.org, https, example.com,   false",
            "https://evil.org#example.com, https, example.com,   false",
            "https://example.com@evil.org, https, example.com,   false",
            "https://user@example.com,  https, example.com,      false",
            "https://example.com/,      https, example.com,      false",
            "https://example.com:99999, https, example.com,      false",
            "https://my_host.example.com, https, myhost.example.com, false",
            // Decoded, this name only differs from iple.example in a dotless i, which Java regards as the
            // same letter as i if the case is ignored
            "https://xn--ple-iua.example, https, iple.example,   false",
            "https://example.com:8443,  https, example.com,      false",
            "http://example.com:8081,   http,  example.com:8080, false",
            // This page may have been changed on the network
            "http://example.com,        https, example.com,      false",
            "null,                      https, example.com,      false",
            "example.com,               https, example.com,      false",
            "file://,                   https, example.com,      false",
            "http://exa mple.com,       http,  example.com,      false"
    })
    void sameOrigin(final String origin, final String scheme, final String host, final boolean allowed) throws Exception {
        assertEquals(allowed, WebSocketOriginPolicy.SAME_ORIGIN.isAllowed(origin, request(scheme, host)));
    }

    @Test
    void usesHostHeaderIfThereIsNoAuthority() {
        final BasicHttpRequest request = new BasicHttpRequest("GET", "/ws");
        assertFalse(WebSocketOriginPolicy.SAME_ORIGIN.isAllowed("http://example.com", request));
        request.setHeader(HttpHeaders.HOST, "example.com");
        assertTrue(WebSocketOriginPolicy.SAME_ORIGIN.isAllowed("http://example.com", request));
        assertFalse(WebSocketOriginPolicy.SAME_ORIGIN.isAllowed("http://evil.org", request));
    }

    @Test
    void refusesMissingAndInvalidNames() throws Exception {
        assertFalse(WebSocketOriginPolicy.SAME_ORIGIN.isAllowed(null, request("https", "example.com")));
        final BasicHttpRequest request = new BasicHttpRequest("GET", "/ws");
        request.setHeader(HttpHeaders.HOST, "example.com:99999");
        assertFalse(WebSocketOriginPolicy.SAME_ORIGIN.isAllowed("http://example.com", request));
    }

    @Test
    void sameOriginOrOthers() throws Exception {
        final WebSocketOriginPolicy policy = WebSocketOriginPolicy.sameOriginOr("https://app.example.com");
        final HttpRequest request = request("https", "example.com");
        assertTrue(policy.isAllowed("https://example.com", request));
        assertTrue(policy.isAllowed("https://app.example.com", request));
        assertFalse(policy.isAllowed("https://app.example.com:8443", request));
        assertFalse(policy.isAllowed("http://app.example.com", request));
        assertFalse(policy.isAllowed("https://evil.org", request));
        assertFalse(policy.isAllowed("null", request));
        assertFalse(policy.isAllowed(null, request));
    }

    @ParameterizedTest
    @CsvSource({
            "https://app.example.org:443,     https://app.example.org",
            "http://app.example.org:80,       http://app.example.org",
            "HTTPS://App.Example.org,         https://app.example.org",
            "https://b\u00fccher.example,     https://xn--bcher-kva.example",
            "chrome-extension://abcdefghijkl, chrome-extension://abcdefghijkl"
    })
    void comparesOtherOriginsInTheSameForm(final String allowed, final String origin) throws Exception {
        assertTrue(WebSocketOriginPolicy.sameOriginOr(allowed).isAllowed(origin, request("https", "example.com")));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "", "*", "null", "example.com", "https://", "https://example.com/", "https://example.com/app",
            "https://example.com:port", "https://user@example.com", "https://a b"})
    void refusesInvalidOrigins(final String origin) {
        assertThrows(IllegalArgumentException.class, () -> WebSocketOriginPolicy.sameOriginOr(origin));
    }

    @Test
    void checksTheHeader() throws Exception {
        final HttpRequest request = request("https", "example.com");
        assertTrue(WebSocketOriginSupport.isAllowed(request, WebSocketOriginPolicy.SAME_ORIGIN));
        request.addHeader("Origin", "https://example.com");
        assertTrue(WebSocketOriginSupport.isAllowed(request, WebSocketOriginPolicy.SAME_ORIGIN));
        request.addHeader("Origin", "https://evil.org");
        assertFalse(WebSocketOriginSupport.isAllowed(request, WebSocketOriginPolicy.SAME_ORIGIN));
        assertFalse(WebSocketOriginSupport.isAllowed(request, WebSocketOriginPolicy.ANY));
        request.removeHeaders("Origin");
        request.addHeader("Origin", "https://evil.org");
        assertFalse(WebSocketOriginSupport.isAllowed(request, WebSocketOriginPolicy.SAME_ORIGIN));
        assertTrue(WebSocketOriginSupport.isAllowed(request, WebSocketOriginPolicy.ANY));
    }

}
