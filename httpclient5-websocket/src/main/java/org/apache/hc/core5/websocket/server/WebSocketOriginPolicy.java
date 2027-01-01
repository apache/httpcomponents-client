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

import java.util.HashSet;
import java.util.Set;

import org.apache.hc.core5.http.HttpRequest;
import org.apache.hc.core5.util.Args;

/**
 * Decides whether a web page of the given origin can open a WebSocket connection.
 * <p>
 * Browsers let a page of any site open a WebSocket connection to any server, and they can send the
 * cookies of the server with the handshake. The server has to check the {@code Origin} header if it
 * is not meant for all sites.
 * <p>
 * The policy is not asked if a handshake has no {@code Origin} header. Clients other than browsers
 * usually do not send it. A handshake with several {@code Origin} headers is always refused, even
 * with {@link #ANY}.
 *
 * @since 5.7.1
 */
@FunctionalInterface
public interface WebSocketOriginPolicy {

    /**
     * Allows pages from the host and port the request was sent to.
     */
    WebSocketOriginPolicy SAME_ORIGIN = WebSocketOriginSupport::isSameOrigin;

    /**
     * Allows pages of all sites.
     */
    WebSocketOriginPolicy ANY = (origin, request) -> true;

    /**
     * Allows pages from the host and port the request was sent to, and from the given origins.
     *
     * @param origins the origins as sent by browsers, such as {@code https://www.example.com}. They
     *                consist of a scheme, a host and an optional port, without a path or wildcards.
     * @return the policy
     * @throws IllegalArgumentException if one of the origins is not valid
     */
    static WebSocketOriginPolicy sameOriginOr(final String... origins) {
        Args.notNull(origins, "Origins");
        final Set<String> allowed = new HashSet<>();
        for (final String origin : origins) {
            final String normalized = WebSocketOriginSupport.normalize(origin);
            Args.check(normalized != null, "Invalid origin: %s", origin);
            allowed.add(normalized);
        }
        return (origin, request) ->
                allowed.contains(WebSocketOriginSupport.normalize(origin)) || SAME_ORIGIN.isAllowed(origin, request);
    }

    /**
     * Tests whether a page of the origin can open a connection.
     *
     * @param origin the value of the {@code Origin} header, {@code null} (as text) for an opaque origin
     * @param request the handshake request
     * @return {@code true} if the page can open a connection, {@code false} to refuse the handshake
     */
    boolean isAllowed(String origin, HttpRequest request);

}
