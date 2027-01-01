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

import java.net.URISyntaxException;

import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.HttpHeaders;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.HttpRequest;
import org.apache.hc.core5.http.URIScheme;
import org.apache.hc.core5.net.NamedEndpoint;
import org.apache.hc.core5.net.URIAuthority;
import org.apache.hc.core5.util.TextUtils;

final class WebSocketOriginSupport {

    private static final String ORIGIN = "Origin";
    private static final String SCHEME_DELIMITER = "://";

    private WebSocketOriginSupport() {
    }

    static boolean isAllowed(final HttpRequest request, final WebSocketOriginPolicy policy) {
        final Header[] headers = request.getHeaders(ORIGIN);
        if (headers.length == 0) {
            return true;
        }
        return headers.length == 1 && headers[0].getValue() != null
                && policy.isAllowed(headers[0].getValue().trim(), request);
    }

    static boolean isSameOrigin(final String origin, final HttpRequest request) {
        final HttpHost page = parse(origin);
        if (page == null) {
            return false;
        }
        URIAuthority authority = request.getAuthority();
        if (authority == null) {
            final Header host = request.getFirstHeader(HttpHeaders.HOST);
            authority = host != null ? parseAuthority(host.getValue()) : null;
        }
        if (authority == null) {
            return false;
        }
        if (!URIScheme.HTTPS.same(page.getSchemeName())
                && (!URIScheme.HTTP.same(page.getSchemeName()) || URIScheme.HTTPS.same(request.getScheme()))) {
            return false;
        }
        // Behind a proxy the scheme of the request can be http for a page with https, so the port of the
        // request is compared with the default port of the origin
        final String target = format(page.getSchemeName(), authority);
        return target != null && target.equals(format(page.getSchemeName(), page));
    }

    /**
     * Brings an origin to a form that can be compared: the scheme and the ASCII form of the host in lower
     * case, and the port.
     *
     * @return {@code null} if the text is not an origin with a host. This includes {@code null} (as text),
     *         which browsers send for an opaque origin.
     */
    static String normalize(final String origin) {
        final HttpHost host = parse(origin);
        return host != null ? format(host.getSchemeName(), host) : null;
    }

    private static HttpHost parse(final String origin) {
        final int schemeEnd = origin != null ? origin.indexOf(SCHEME_DELIMITER) : -1;
        if (schemeEnd < 1) {
            return null;
        }
        final URIAuthority authority = parseAuthority(origin.substring(schemeEnd + SCHEME_DELIMITER.length()));
        if (authority == null || authority.getUserInfo() != null || authority.getHostName().isEmpty()
                || TextUtils.containsBlanks(authority.getHostName())) {
            return null;
        }
        return new HttpHost(origin.substring(0, schemeEnd), authority);
    }

    private static URIAuthority parseAuthority(final String text) {
        try {
            return URIAuthority.create(text);
        } catch (final URISyntaxException | IllegalArgumentException ex) {
            return null;
        }
    }

    private static String format(final String scheme, final NamedEndpoint endpoint) {
        int port = endpoint.getPort();
        if (port <= 0) {
            port = URIScheme.HTTPS.same(scheme) ? 443 : URIScheme.HTTP.same(scheme) ? 80 : -1;
        }
        try {
            return TextUtils.toLowerCase(new HttpHost(scheme, endpoint.getHostName(), port).toURI());
        } catch (final IllegalArgumentException ex) {
            // The host name has no ASCII form
            return null;
        }
    }

}
