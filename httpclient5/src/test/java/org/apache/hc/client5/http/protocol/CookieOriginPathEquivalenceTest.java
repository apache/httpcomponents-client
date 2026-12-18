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

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Random;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Proves that {@code pr}, {@code a1} and {@code a2} in
 * {@link CookieOriginPathBenchmark}, and {@link RequestAddCookies#normalizeRequestPath}
 * itself, are behavior-equivalent, both against a fixed correctness table and
 * against a large randomized differential check. {@code a1} is the gate/resolver
 * pair shipped in {@code normalizeRequestPath}.
 */
class CookieOriginPathEquivalenceTest {

    private static String repeat(final String s, final int times) {
        final StringBuilder buf = new StringBuilder(s.length() * times);
        for (int i = 0; i < times; i++) {
            buf.append(s);
        }
        return buf.toString();
    }

    static Stream<Arguments> correctnessTable() {
        return Stream.of(
                // Blank/root
                Arguments.of(null, "/"),
                Arguments.of("", "/"),
                Arguments.of("  ", "/"),
                Arguments.of("/", "/"),
                Arguments.of("?foo", "/"),
                Arguments.of("#frag", "/"),
                // PR's own existing cases
                Arguments.of("/stuff#bar?foo", "/stuff"),
                Arguments.of("/stuff/", "/stuff/"),
                Arguments.of("/stuff/?foo", "/stuff/"),
                Arguments.of("/stuff/../private/data", "/private/data"),
                Arguments.of("/stuff/./data", "/stuff/data"),
                Arguments.of("/stuff/..", "/"),
                Arguments.of("/..", "/"),
                Arguments.of("/stuff/../private?foo", "/private"),
                Arguments.of("/stuff/../private#frag", "/private"),
                Arguments.of("/stuff?foo=../bar", "/stuff"),
                Arguments.of("/stuff/file.txt", "/stuff/file.txt"),
                Arguments.of("/.well-known/stuff", "/.well-known/stuff"),
                Arguments.of("/stuff/...", "/stuff/..."),
                // Trailing dot segments
                Arguments.of("/.", "/"),
                Arguments.of("/./", "/"),
                Arguments.of("/a/.", "/a/"),
                Arguments.of("/a/./", "/a/"),
                Arguments.of("/a/../", "/"),
                Arguments.of("/a/b/..", "/a/"),
                // Above root
                Arguments.of("/../..", "/"),
                Arguments.of("/../../a", "/a"),
                Arguments.of("/a/b/../../../c", "/c"),
                // Dots next to query/fragment
                Arguments.of("/a/..?x", "/"),
                Arguments.of("/a/.#f", "/a/"),
                Arguments.of("/a/..#f?x", "/"),
                Arguments.of("/a?x=/../y", "/a"),
                Arguments.of("/a#/../y", "/a"),
                // Literal dots, no dot segment
                Arguments.of("/file...txt", "/file...txt"),
                Arguments.of("/..a/b", "/..a/b"),
                Arguments.of("/a/..b", "/a/..b"),
                Arguments.of("/a/.b./c", "/a/.b./c"),
                Arguments.of("/a/..;x/b", "/a/..;x/b"),
                Arguments.of("/static/app.min.js", "/static/app.min.js"),
                Arguments.of("/%2e%2e/x", "/%2e%2e/x"),
                Arguments.of("/a/%2E/b", "/a/%2E/b"),
                // Mixed
                Arguments.of("/.../..", "/"),
                Arguments.of("/.a./..", "/"),
                Arguments.of("/.well-known/../x", "/x"),
                // Empty segments
                Arguments.of("/a//b", "/a//b"),
                Arguments.of("/a//b/./c", "/a/b/c"),
                Arguments.of("/a//../b", "/b"),
                // Not absolute
                Arguments.of("*", "*"),
                Arguments.of("../a", "../a"),
                Arguments.of("a/../b", "a/../b"),
                Arguments.of(" /a/../b", " /a/../b"),
                // Many dot segments
                Arguments.of(
                        repeat("/a/./b/../c/./d/../e", 20),
                        repeat("/a/c/e", 20)),
                Arguments.of(repeat("/..", 50), "/")
        );
    }

    @ParameterizedTest
    @MethodSource("correctnessTable")
    void testCorrectnessTable(final String input, final String expected) {
        final String prResult = CookieOriginPathBenchmark.pr(input);
        assertEquals(expected, prResult, () -> "pr() disagrees with table for input: " + input);
        assertEquals(expected, CookieOriginPathBenchmark.a1(input), () -> "a1() mismatch for input: " + input);
        assertEquals(expected, CookieOriginPathBenchmark.a2(input), () -> "a2() mismatch for input: " + input);
        assertEquals(expected, RequestAddCookies.normalizeRequestPath(input),
                () -> "RequestAddCookies.normalizeRequestPath() mismatch for input: " + input);
    }

    @org.junit.jupiter.api.Test
    void testLongPathNoDots() {
        final StringBuilder buf = new StringBuilder(2000);
        for (int i = 0; i < 500; i++) {
            buf.append("/seg");
        }
        final String longPath = buf.toString();
        assertEquals(2000, longPath.length());

        final String prResult = CookieOriginPathBenchmark.pr(longPath);
        assertEquals(longPath, prResult);
        assertEquals(prResult, CookieOriginPathBenchmark.a1(longPath));
        assertEquals(prResult, CookieOriginPathBenchmark.a2(longPath));
        assertEquals(prResult, RequestAddCookies.normalizeRequestPath(longPath));
    }

    @org.junit.jupiter.api.Test
    void testLongPathWithTrailingDotDot() {
        final StringBuilder buf = new StringBuilder(2000);
        for (int i = 0; i < 500; i++) {
            buf.append("/seg");
        }
        final String longPath = buf.toString();
        final String withDotDot = longPath + "/..";
        // removing the last "/seg" segment leaves a trailing slash, same as "/a/b/.." -> "/a/"
        final String expected = longPath.substring(0, longPath.length() - 3);

        final String prResult = CookieOriginPathBenchmark.pr(withDotDot);
        assertEquals(expected, prResult);
        assertEquals(prResult, CookieOriginPathBenchmark.a1(withDotDot));
        assertEquals(prResult, CookieOriginPathBenchmark.a2(withDotDot));
        assertEquals(prResult, RequestAddCookies.normalizeRequestPath(withDotDot));
        assertEquals(1997, prResult.length());
    }

    @org.junit.jupiter.api.Test
    void testRandomizedDifferential() {
        final char[] alphabet = {'/', '.', 'a', '?', '#', ' ', '%'};
        final Random random = new Random(42L);
        final int iterations = 2_000_000;

        assertEquals("/", CookieOriginPathBenchmark.pr((String) null));
        assertEquals("/", CookieOriginPathBenchmark.a1((String) null));
        assertEquals("/", CookieOriginPathBenchmark.a2((String) null));
        assertEquals("/", RequestAddCookies.normalizeRequestPath(null));

        for (int n = 0; n < iterations; n++) {
            final int len = random.nextInt(41);
            final StringBuilder buf = new StringBuilder(len);
            for (int i = 0; i < len; i++) {
                buf.append(alphabet[random.nextInt(alphabet.length)]);
            }
            final String input = buf.toString();

            final String prResult = CookieOriginPathBenchmark.pr(input);
            final String a1Result = CookieOriginPathBenchmark.a1(input);
            final String a2Result = CookieOriginPathBenchmark.a2(input);
            final String shippedResult = RequestAddCookies.normalizeRequestPath(input);

            if (!prResult.equals(a1Result) || !prResult.equals(a2Result) || !prResult.equals(shippedResult)) {
                throw new AssertionError(String.format(
                        "Mismatch at iteration %d for input [%s]: pr=[%s] a1=[%s] a2=[%s] shipped=[%s]",
                        n, input, prResult, a1Result, a2Result, shippedResult));
            }
        }
    }

}
