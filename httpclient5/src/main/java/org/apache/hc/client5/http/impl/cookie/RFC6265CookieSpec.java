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

package org.apache.hc.client5.http.impl.cookie;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.apache.hc.client5.http.cookie.CommonCookieAttributeHandler;
import org.apache.hc.client5.http.cookie.Cookie;
import org.apache.hc.client5.http.cookie.CookieAttributeHandler;
import org.apache.hc.client5.http.cookie.CookieOrigin;
import org.apache.hc.client5.http.cookie.CookiePriorityComparator;
import org.apache.hc.client5.http.cookie.CookieSpec;
import org.apache.hc.client5.http.cookie.MalformedCookieException;
import org.apache.hc.core5.annotation.Contract;
import org.apache.hc.core5.annotation.ThreadingBehavior;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.ParseException;
import org.apache.hc.core5.http.message.BufferedHeader;
import org.apache.hc.core5.http.message.MessageSupport;
import org.apache.hc.core5.util.Args;
import org.apache.hc.core5.util.CharArrayBuffer;
import org.apache.hc.core5.util.TextUtils;
import org.apache.hc.core5.util.Tokenizer;

/**
 * Cookie management functions shared by RFC 6265 compliant specification.
 *
 * @since 4.5
 */
@Contract(threading = ThreadingBehavior.SAFE)
public class RFC6265CookieSpec implements CookieSpec {

    private final static char PARAM_DELIMITER = ';';
    private final static char COMMA_CHAR = ',';
    private final static char EQUAL_CHAR = '=';
    private final static char DQUOTE_CHAR = '"';
    private final static char ESCAPE_CHAR = '\\';

    private final static String SECURE_PREFIX = "__Secure-";
    private final static String HOST_PREFIX = "__Host-";

    private final static int MAX_NAME_VALUE_LENGTH = 4096;
    private final static int MAX_ATTRIBUTE_VALUE_LENGTH = 1024;

    // IMPORTANT!
    // These private static variables must be treated as immutable and never exposed outside this class
    private static final Tokenizer.Delimiter TOKEN_DELIMS = Tokenizer.delimiters(EQUAL_CHAR, PARAM_DELIMITER);
    private static final Tokenizer.Delimiter VALUE_DELIMS = Tokenizer.delimiters(PARAM_DELIMITER);
    private static final Tokenizer.Delimiter SPECIAL_CHARS = Tokenizer.delimiters(' ',
            DQUOTE_CHAR, COMMA_CHAR, PARAM_DELIMITER, ESCAPE_CHAR);

    private final CookieAttributeHandler[] attribHandlers;
    private final Map<String, CookieAttributeHandler> attribHandlerMap;
    private final Tokenizer tokenParser;

    protected RFC6265CookieSpec(final CommonCookieAttributeHandler... handlers) {
        super();
        this.attribHandlers = handlers.clone();
        this.attribHandlerMap = new ConcurrentHashMap<>(handlers.length);
        for (final CommonCookieAttributeHandler handler: handlers) {
            this.attribHandlerMap.put(handler.getAttributeName().toLowerCase(Locale.ROOT), handler);
        }
        this.tokenParser = Tokenizer.INSTANCE;
    }

    static String getDefaultPath(final CookieOrigin origin) {
        String defaultPath = origin.getPath();
        int lastSlashIndex = defaultPath.lastIndexOf('/');
        if (lastSlashIndex >= 0) {
            if (lastSlashIndex == 0) {
                //Do not remove the very first slash
                lastSlashIndex = 1;
            }
            defaultPath = defaultPath.substring(0, lastSlashIndex);
        }
        return defaultPath;
    }

    static String getDefaultDomain(final CookieOrigin origin) {
        return origin.getHost();
    }

    @Override
    public final List<Cookie> parse(final Header header, final CookieOrigin origin) throws MalformedCookieException {
        Args.notNull(header, "Header");
        Args.notNull(origin, "Cookie origin");
        final RawCookie rawCookie = MessageSupport.parseHeaderValue(header, this::parseCookie);
        if (rawCookie == null) {
            return Collections.emptyList();
        }

        final BasicClientCookie cookie = new BasicClientCookie(rawCookie.name, rawCookie.value);
        cookie.setPath(getDefaultPath(origin));
        cookie.setDomain(getDefaultDomain(origin));
        cookie.setCreationDate(Instant.now());

        for (final Map.Entry<String, String> entry: rawCookie.attribMap.entrySet()) {
            final String paramName = entry.getKey();
            final String paramValue = entry.getValue();
            cookie.setAttribute(paramName, paramValue);
            final CookieAttributeHandler handler = this.attribHandlerMap.get(paramName);
            if (handler != null) {
                handler.parse(cookie, paramValue);
            }
        }
        return Collections.singletonList(cookie);
    }

    static class RawCookie {

        final String name;
        final String value;
        final Map<String, String> attribMap;

        RawCookie(final String name, final String value, final Map<String, String> attribMap) {
            this.name = name;
            this.value = value;
            this.attribMap = attribMap;
        }

        @Override
        public String toString() {
            return name + " = " + value + " " + attribMap;
        }

    }

    private RawCookie parseCookie(final CharSequence buffer,
                                  final Tokenizer.Cursor cursor) {
        final String token = tokenParser.parseToken(buffer, cursor, TOKEN_DELIMS);
        final String name;
        final String value;
        if (!cursor.atEnd() && buffer.charAt(cursor.getPos()) == '=') {
            cursor.updatePos(cursor.getPos() + 1);
            name = token;
            value = tokenParser.parseValue(buffer, cursor, VALUE_DELIMS);
            if (!cursor.atEnd()) {
                cursor.updatePos(cursor.getPos() + 1);
            }
        } else {
            name = "";
            value = token;
            if (!cursor.atEnd()) {
                cursor.updatePos(cursor.getPos() + 1);
            }
        }
        if (name.isEmpty() && value.isEmpty()) {
            return null;
        }
        if (byteLength(name) + byteLength(value) > MAX_NAME_VALUE_LENGTH) {
            return null;
        }

        final Map<String, String> attribMap = new LinkedHashMap<>();
        while (!cursor.atEnd()) {
            final String paramName = tokenParser.parseToken(buffer, cursor, TOKEN_DELIMS)
                    .toLowerCase(Locale.ROOT);
            String paramValue = null;
            if (!cursor.atEnd()) {
                final int paramDelim = buffer.charAt(cursor.getPos());
                cursor.updatePos(cursor.getPos() + 1);
                if (paramDelim == EQUAL_CHAR) {
                    paramValue = tokenParser.parseToken(buffer, cursor, VALUE_DELIMS);
                    if (!cursor.atEnd()) {
                        cursor.updatePos(cursor.getPos() + 1);
                    }
                }
            }
            if (paramValue != null && byteLength(paramValue) > MAX_ATTRIBUTE_VALUE_LENGTH) {
                continue;
            }
            if (!Cookie.DOMAIN_ATTR.equals(paramName) || !TextUtils.isBlank(paramValue)) {
                attribMap.put(paramName, paramValue);
            }
        }
        // Ignore 'Expires' if 'Max-Age' is present
        if (attribMap.containsKey(Cookie.MAX_AGE_ATTR)) {
            attribMap.remove(Cookie.EXPIRES_ATTR);
        }

        return new RawCookie(name, value, attribMap);
    }

    @Override
    public final void validate(final Cookie cookie, final CookieOrigin origin)
            throws MalformedCookieException {
        Args.notNull(cookie, "Cookie");
        Args.notNull(origin, "Cookie origin");
        if (containsControlChar(cookie.getName())) {
            throw new MalformedCookieException("Cookie name contains control characters");
        }
        if (containsControlChar(cookie.getValue())) {
            throw new MalformedCookieException("Cookie value contains control characters");
        }
        for (final CookieAttributeHandler handler: this.attribHandlers) {
            handler.validate(cookie, origin);
        }
        validateNamePrefix(cookie);
    }

    private static void validateNamePrefix(final Cookie cookie) throws MalformedCookieException {
        final String name = cookie.getName();
        if (name == null || name.isEmpty()) {
            final String value = cookie.getValue();
            if (value != null
                    && (value.regionMatches(true, 0, HOST_PREFIX, 0, HOST_PREFIX.length())
                        || value.regionMatches(true, 0, SECURE_PREFIX, 0, SECURE_PREFIX.length()))) {
                throw new MalformedCookieException(
                        "Nameless cookie value '" + value + "' uses a reserved name prefix");
            }
            return;
        }
        if (name.regionMatches(true, 0, HOST_PREFIX, 0, HOST_PREFIX.length())) {
            if (!cookie.isSecure()) {
                throw new MalformedCookieException("Cookie '" + name
                        + "' uses the \"__Host-\" name prefix but is not secure");
            }
            if (cookie.containsAttribute(Cookie.DOMAIN_ATTR)) {
                throw new MalformedCookieException("Cookie '" + name
                        + "' uses the \"__Host-\" name prefix but carries a domain attribute");
            }
            if (!cookie.containsAttribute(Cookie.PATH_ATTR) || !"/".equals(cookie.getPath())) {
                throw new MalformedCookieException("Cookie '" + name
                        + "' uses the \"__Host-\" name prefix but does not specify an explicit path of \"/\"");
            }
        } else if (name.regionMatches(true, 0, SECURE_PREFIX, 0, SECURE_PREFIX.length())) {
            if (!cookie.isSecure()) {
                throw new MalformedCookieException("Cookie '" + name
                        + "' uses the \"__Secure-\" name prefix but is not secure");
            }
        }
    }

    @Override
    public final boolean match(final Cookie cookie, final CookieOrigin origin) {
        Args.notNull(cookie, "Cookie");
        Args.notNull(origin, "Cookie origin");
        for (final CookieAttributeHandler handler: this.attribHandlers) {
            if (!handler.match(cookie, origin)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public List<Header> formatCookies(final List<Cookie> cookies) {
        Args.notEmpty(cookies, "List of cookies");
        final List<? extends Cookie> sortedCookies;
        if (cookies.size() > 1) {
            // Create a mutable copy and sort the copy.
            sortedCookies = new ArrayList<>(cookies);
            sortedCookies.sort(CookiePriorityComparator.INSTANCE);
        } else {
            sortedCookies = cookies;
        }
        final CharArrayBuffer buffer = new CharArrayBuffer(20 * sortedCookies.size());
        buffer.append("Cookie");
        buffer.append(": ");
        for (int n = 0; n < sortedCookies.size(); n++) {
            final Cookie cookie = sortedCookies.get(n);
            if (n > 0) {
                buffer.append(PARAM_DELIMITER);
                buffer.append(' ');
            }
            final String cookieName = cookie.getName();
            final boolean named = cookieName != null && !cookieName.isEmpty();
            if (named) {
                for (int i = 0; i < cookieName.length(); i++) {
                    final char ch = cookieName.charAt(i);
                    buffer.append(isControlChar(ch) ? '?' : ch);
                }
            }
            final String value = cookie.getValue();
            if (value != null) {
                if (named) {
                    buffer.append(EQUAL_CHAR);
                }
                if (containsSpecialChar(value)) {
                    buffer.append(DQUOTE_CHAR);
                    for (int i = 0; i < value.length(); i++) {
                        final char ch = value.charAt(i);
                        if (ch == DQUOTE_CHAR || ch == ESCAPE_CHAR) {
                            buffer.append(ESCAPE_CHAR);
                        }
                        buffer.append(isControlChar(ch) ? '?' : ch);
                    }
                    buffer.append(DQUOTE_CHAR);
                } else {
                    for (int i = 0; i < value.length(); i++) {
                        final char ch = value.charAt(i);
                        buffer.append(isControlChar(ch) ? '?' : ch);
                    }
                }
            }
        }
        final List<Header> headers = new ArrayList<>(1);
        try {
            headers.add(new BufferedHeader(buffer));
        } catch (final ParseException ignore) {
            // should never happen
        }
        return headers;
    }

    boolean containsSpecialChar(final CharSequence s) {
        return containsChars(s, SPECIAL_CHARS);
    }

    boolean containsChars(final CharSequence s, final Tokenizer.Delimiter chars) {
        for (int i = 0; i < s.length(); i++) {
            final char ch = s.charAt(i);
            if (chars.test(ch)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Tests whether the given cookie name or value contains a control character
     * ({@code %x00-1F} or {@code %x7F}). RFC 6265 permits neither in a cookie-name (a token)
     * nor in a cookie-value (cookie-octet), and such characters must never be copied into
     * a {@code Cookie} request header.
     */
    static boolean containsControlChar(final CharSequence s) {
        if (s == null) {
            return false;
        }
        for (int i = 0; i < s.length(); i++) {
            if (isControlChar(s.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isControlChar(final char ch) {
        return ch < 0x20 || ch == 0x7f;
    }

    private static int byteLength(final String s) {
        return s != null ? s.getBytes(StandardCharsets.UTF_8).length : 0;
    }

}
