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

import java.util.Objects;

import org.apache.hc.client5.http.impl.RequestSupport;
import org.apache.hc.core5.annotation.Internal;
import org.apache.hc.core5.http.HttpRequest;
import org.apache.hc.core5.util.Args;

/**
 * Normalized forms of a request path, each computed at most once per request
 * and shared between consumers that would otherwise recompute them
 * independently (cookie-origin matching, HTTP authentication path-prefix
 * scoping).
 *
 * @since 5.7.1
 */
@Internal
public final class RequestPath {

    private final String raw;
    private String normalized;
    private String pathPrefix;

    RequestPath(final String raw) {
        this.raw = raw;
    }

    /**
     * Returns the {@link RequestPath} held by the given context if it was
     * built for the same raw request path, or builds and stores a new one.
     */
    public static RequestPath of(final HttpClientContext context, final HttpRequest request) {
        Args.notNull(context, "HTTP context");
        Args.notNull(request, "HTTP request");
        final String path = request.getPath();
        final RequestPath current = context.getRequestPath();
        if (current != null && Objects.equals(current.raw, path)) {
            return current;
        }
        final RequestPath created = new RequestPath(path);
        context.setRequestPath(created);
        return created;
    }

    /**
     * The raw request path with the query and fragment removed and dot
     * segments resolved. Percent-encoding is left untouched, since this is
     * matched against the raw {@code Path} attribute of a stored cookie.
     */
    public String getNormalized() {
        String value = normalized;
        if (value == null) {
            value = RequestAddCookies.normalizeRequestPath(raw);
            normalized = value;
        }
        return value;
    }

    /**
     * The path prefix of the protection space that applies to this request.
     */
    public String getPathPrefix() {
        String value = pathPrefix;
        if (value == null) {
            value = RequestSupport.extractPathPrefix(raw);
            pathPrefix = value;
        }
        return value;
    }

}
