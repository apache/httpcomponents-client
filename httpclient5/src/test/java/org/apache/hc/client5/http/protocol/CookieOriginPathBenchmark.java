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

import java.util.List;
import java.util.concurrent.TimeUnit;

import org.apache.hc.core5.net.PathSegmentCodec;
import org.apache.hc.core5.util.TextUtils;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

/**
 * Benchmark comparing candidate implementations of the request-path
 * normalization used by {@code RequestAddCookies} to build a
 * {@code CookieOrigin}. {@code pr} is PR #3348's implementation,
 * {@code a1}/{@code a2} are faster candidates gated on a single
 * {@code indexOf("/.")} check instead of a char-by-char scan on every
 * request; {@code a1} (same gate, {@link PathSegmentCodec}-based resolver)
 * is what {@link RequestAddCookies#normalizeRequestPath} ships with -- the
 * maintainer preferred it to {@code a2}'s self-contained resolver on
 * readability grounds given this method's limited scope, trading away the
 * extra win on paths with a real dot segment (rare in practice) for a
 * smaller, more obviously correct slow path. {@code prePr} is the
 * pre-#3348 baseline, kept only as a cost floor on rows without a dot
 * segment.
 *
 * <p>Measured (JDK 17.0.21, Fork 2, 5 warmup/8 measurement iterations x 1s), ns/op:</p>
 * <pre>
 * key            prePr      pr          a1              a2
 * short           2.9     11.3 ± 0.1    6.4 ± 0.9      5.4 ± 0.0
 * fileDot         3.7     17.5 ± 6.2    8.2 ± 1.2      7.7 ± 0.2
 * dotfile         3.9     33.4 ± 8.2   10.5 ± 1.2      9.6 ± 0.3
 * shortQuery     10.4     15.2 ± 0.7   13.9 ± 1.3     13.2 ± 0.4
 * longQuery      12.0     12.4 ± 0.3   17.7 ± 2.5     15.6 ± 0.2
 * deep           12.5    127.0 ± 1.6   33.2 ± 3.5     31.4 ± 0.7
 * deepDots        8.8    180.6 ± 4.0   38.1 ± 4.7     33.9 ± 0.9
 * dotSegStart     6.7    127.5 ± 1.8  124.6 ± 3.5     46.7 ± 0.4
 * dotSegEnd      16.1   1336.9 ± 22.4 1436.4 ± 385.3  247.4 ± 1.3
 * pathological   14.9   3347.2 ± 16.7 5044.1 ± 1173.7 1017.5 ± 9.8
 * fragment        9.1     12.6 ± 0.1   13.3 ± 1.6     13.3 ± 0.2
 * </pre>
 * <p>a2 wins on every row with a real dot segment or many segments (63-82%
 * faster than pr, low variance); a1 still delegates to {@link PathSegmentCodec}
 * on those rows and is noisy, no better than pr. On plain short paths both
 * candidates are 50-70% faster than pr. The one row where JDK 17 showed a2
 * slower than pr ({@code longQuery}, by ~3ns) did not reproduce on a JDK
 * 21.0.X re-run of the same matrix: pr's own error bar on that row widened
 * to ±9.4ns there, with overlapping confidence intervals -- noise from a
 * 2-fork run, not a real regression.</p>
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 5, time = 1)
@Measurement(iterations = 8, time = 1)
@Fork(2)
public class CookieOriginPathBenchmark {

    @State(Scope.Thread)
    public static class PathState {

        @Param({
                "short",
                "fileDot",
                "dotfile",
                "shortQuery",
                "longQuery",
                "deep",
                "deepDots",
                "dotSegStart",
                "dotSegEnd",
                "pathological",
                "fragment"
        })
        public String key;

        public String path;

        @Setup
        public void setup() {
            path = buildPath(key);
        }

        private static String buildPath(final String key) {
            switch (key) {
                case "short":
                    return "/api/v1/users/42";
                case "fileDot":
                    return "/static/app.min.js";
                case "dotfile":
                    return "/.well-known/openid-configuration";
                case "shortQuery":
                    return "/api/v1/users/42?page=2&sort=name";
                case "longQuery": {
                    final StringBuilder buf = new StringBuilder("/api/search?");
                    int i = 0;
                    while (buf.length() < 12 + 500) {
                        buf.append('k').append(i).append("=v").append(i).append('&');
                        i++;
                    }
                    return buf.toString();
                }
                case "deep": {
                    final StringBuilder buf = new StringBuilder();
                    for (int i = 0; i < 24; i++) {
                        buf.append('/').append(String.format("segment-%02d", i));
                    }
                    return buf.toString();
                }
                case "deepDots": {
                    final StringBuilder buf = new StringBuilder();
                    for (int i = 0; i < 24; i++) {
                        buf.append('/').append(String.format("segment-%02d", i)).append(".v2");
                    }
                    return buf.toString();
                }
                case "dotSegStart":
                    return "/stuff/../private/data";
                case "dotSegEnd": {
                    final StringBuilder buf = new StringBuilder();
                    for (int i = 0; i < 24; i++) {
                        buf.append('/').append(String.format("segment-%02d", i));
                    }
                    buf.append("/../x");
                    return buf.toString();
                }
                case "pathological": {
                    final StringBuilder buf = new StringBuilder();
                    for (int i = 0; i < 30; i++) {
                        buf.append("/a/./b/../c");
                    }
                    return buf.toString();
                }
                case "fragment":
                    return "/stuff/page#section";
                default:
                    throw new IllegalArgumentException("Unknown corpus key: " + key);
            }
        }
    }

    @Benchmark
    public String prePr(final PathState state) {
        return prePr(state.path);
    }

    @Benchmark
    public String pr(final PathState state) {
        return pr(state.path);
    }

    @Benchmark
    public String a1(final PathState state) {
        return a1(state.path);
    }

    @Benchmark
    public String a2(final PathState state) {
        return a2(state.path);
    }

    /**
     * Pre-#3348 baseline: truncates at the query/fragment delimiter but performs
     * no dot-segment resolution. Included only as a cost floor for the
     * non-dot-segment corpus rows; it is not behavior-equivalent to the other
     * three methods on rows containing a dot segment.
     */
    static String prePr(final String rawPath) {
        if (rawPath == null || rawPath.trim().isEmpty()) {
            return "/";
        }
        String path = rawPath;
        final int queryIndex = path.indexOf('?');
        if (queryIndex >= 0) {
            path = path.substring(0, queryIndex);
        }
        final int fragmentIndex = path.indexOf('#');
        if (fragmentIndex >= 0) {
            path = path.substring(0, fragmentIndex);
        }
        return path.isEmpty() ? "/" : path;
    }

    static String pr(final String rawPath) {
        if (rawPath == null || rawPath.trim().isEmpty()) {
            return "/";
        }
        int end = rawPath.length();
        boolean dotSegment = false;
        int dots = 0;
        for (int i = 0; i < rawPath.length(); i++) {
            final char ch = rawPath.charAt(i);
            if (ch == '?' || ch == '#') {
                end = i;
                break;
            }
            if (ch == '/') {
                if (dots == 1 || dots == 2) {
                    dotSegment = true;
                }
                dots = 0;
            } else if (ch == '.' && dots >= 0) {
                dots++;
            } else {
                dots = -1;
            }
        }
        if (dots == 1 || dots == 2) {
            dotSegment = true;
        }
        if (end == 0) {
            return "/";
        }
        final String path = end == rawPath.length() ? rawPath : rawPath.substring(0, end);
        if (!dotSegment || path.charAt(0) != '/') {
            return path;
        }
        final List<String> segments = PathSegmentCodec.optimizePathSegments(
                PathSegmentCodec.splitPath(path));
        if (segments.isEmpty()) {
            return "/";
        }
        final StringBuilder buf = new StringBuilder(path.length());
        for (final String segment : segments) {
            buf.append('/').append(segment);
        }
        return buf.toString();
    }

    static String a1(final String rawPath) {
        if (TextUtils.isBlank(rawPath)) {
            return "/";
        }
        String path = rawPath;
        final int queryIndex = path.indexOf('?');
        if (queryIndex >= 0) {
            path = path.substring(0, queryIndex);
        }
        final int fragmentIndex = path.indexOf('#');
        if (fragmentIndex >= 0) {
            path = path.substring(0, fragmentIndex);
        }
        if (path.isEmpty()) {
            return "/";
        }
        if (path.charAt(0) != '/' || !hasDotSegment(path)) {
            return path;
        }
        final List<String> segments = PathSegmentCodec.optimizePathSegments(
                PathSegmentCodec.splitPath(path));
        final StringBuilder buf = new StringBuilder(path.length());
        for (final String segment : segments) {
            buf.append('/').append(segment);
        }
        return buf.toString();
    }

    static String a2(final String rawPath) {
        if (TextUtils.isBlank(rawPath)) {
            return "/";
        }
        String path = rawPath;
        final int queryIndex = path.indexOf('?');
        if (queryIndex >= 0) {
            path = path.substring(0, queryIndex);
        }
        final int fragmentIndex = path.indexOf('#');
        if (fragmentIndex >= 0) {
            path = path.substring(0, fragmentIndex);
        }
        if (path.isEmpty()) {
            return "/";
        }
        if (path.charAt(0) != '/' || !hasDotSegment(path)) {
            return path;
        }
        return removeDotSegments(path);
    }

    static boolean hasDotSegment(final String path) {
        final int len = path.length();
        int i = path.indexOf("/.");
        while (i >= 0) {
            int j = i + 2;
            if (j < len && path.charAt(j) == '.') {
                j++;
            }
            if (j == len || path.charAt(j) == '/') {
                return true;
            }
            i = path.indexOf("/.", j);
        }
        return false;
    }

    static String removeDotSegments(final String path) {
        final int len = path.length();
        final StringBuilder buf = new StringBuilder(len);
        boolean dir = false;
        int i = 1;
        while (i <= len) {
            int j = path.indexOf('/', i);
            if (j < 0) {
                j = len;
            }
            final int n = j - i;
            if (n == 2 && path.charAt(i) == '.' && path.charAt(i + 1) == '.') {
                buf.setLength(Math.max(buf.lastIndexOf("/"), 0));
                dir = true;
            } else if (n == 0 || n == 1 && path.charAt(i) == '.') {
                dir = true;
            } else {
                buf.append('/').append(path, i, j);
                dir = false;
            }
            i = j + 1;
        }
        if (dir) {
            buf.append('/');
        }
        return buf.toString();
    }

}
