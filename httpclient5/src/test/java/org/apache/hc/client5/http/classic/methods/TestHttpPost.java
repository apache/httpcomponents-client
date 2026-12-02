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
package org.apache.hc.client5.http.classic.methods;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.stream.Stream;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

@Disabled("Requires httpcore5 5.5.1")
class TestHttpPost {

    static Stream<String> argsRequestUris() {
        // @formatter:off
        return Stream.of(
                "[::]",
                "[::1]",
                "[2001:db8::1]",
                "[2001:db8::]",
                "[0:0:0:0:0:0:0:1]",
                "[0000:0000:0000:0000:0000:0000:0000:0001]",
                "[2001:DB8:ABCD:12:3456:789A:BCDE:F012]",
                "[::ffff:192.0.2.1]",
                "[fe80::1%25eth0]",
                "[fe80::1%251]",
                "[fe80::1%2525]",
                "[fe80::1%eth0]",
                "[fe80::1%1]",
                "127.0.0.1",
                "example.com")
                .flatMap(host -> Stream.of("http", "https")
                        .flatMap(scheme -> Stream.of("", "user:pa%40ss@")
                                .flatMap(userInfo -> Stream.of("", ":0", ":8080", ":65535")
                                        .flatMap(port -> Stream.of("", "/", "/path%20name?q=%2F", "?q=value", "/#fragment")
                                                .map(path -> scheme + "://" + userInfo + host + port + path)))));
        // @formatter:on
    }

    private static void assertRequestUri(final URI uri, final HttpPost request) throws URISyntaxException {
        assertEquals(uri.getRawAuthority(), request.getAuthority().toString());
        assertEquals(uri.getRawUserInfo(), request.getAuthority().getUserInfo());
        assertEquals(uri.getPort(), request.getAuthority().getPort());
        assertEquals(uri.getScheme(), request.getScheme());
        final URI rebuilt = request.getUri();
        assertEquals(uri.getHost(), rebuilt.getHost());
        assertEquals(uri.getPort(), rebuilt.getPort());
        assertEquals(uri.getScheme(), rebuilt.getScheme());
        assertEquals(uri.getRawPath().isEmpty() ? "/" : uri.getRawPath(), rebuilt.getRawPath());
        assertEquals(uri.getRawQuery(), rebuilt.getRawQuery());
        assertNull(rebuilt.getRawUserInfo());
        assertNull(rebuilt.getRawFragment());
    }

    @ParameterizedTest
    @MethodSource("argsRequestUris")
    void testAuthority(final String str) throws URISyntaxException {
        final URI uri = new URI(str);
        final HttpPost reused = new HttpPost("https://old:password@example.org:1234/old?old=yes");
        reused.getUri(); // Populate the cached URI before replacing it.
        reused.setUri(uri);
        assertRequestUri(uri, new HttpPost(uri));
        assertRequestUri(uri, new HttpPost(str));
        assertRequestUri(uri, reused);
    }

    @ParameterizedTest
    @CsvSource({"'', /", "/, /", "/path?q=value, /path?q=value", "?q=value, /?q=value"})
    void testRelativeUriClearsAuthority(final String str, final String expected) throws URISyntaxException {
        final HttpPost request = new HttpPost("http://[::1]:8080/old");
        request.getUri();
        request.setUri(new URI(str));
        assertNull(request.getAuthority());
        assertNull(request.getScheme());
        assertEquals(new URI(expected), request.getUri());
        assertEquals(expected, request.getRequestUri());
    }
}
