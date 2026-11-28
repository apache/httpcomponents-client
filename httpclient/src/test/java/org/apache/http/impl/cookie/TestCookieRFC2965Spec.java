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
package org.apache.http.impl.cookie;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import org.apache.http.Header;
import org.apache.http.cookie.ClientCookie;
import org.apache.http.cookie.Cookie;
import org.apache.http.cookie.CookieOrigin;
import org.apache.http.cookie.CookieSpec;
import org.apache.http.cookie.MalformedCookieException;
import org.apache.http.message.BasicHeader;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * Test cases for RFC2965 cookie spec
 */
class TestCookieRFC2965Spec {

    /**
     * Test parsing cookie {@code "Path"} attribute.
     */
    @Test
    void testParsePath() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        final Header header = new BasicHeader("Set-Cookie2", "name=value;Path=/;Version=1;Path=");
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        Assertions .assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        // only the first occurrence of path attribute is considered, others ignored
        final ClientCookie cookie = (ClientCookie) cookies.get(0);
        Assertions.assertEquals("/", cookie.getPath());
        Assertions.assertTrue(cookie.containsAttribute(ClientCookie.PATH_ATTR));
    }

    @Test
    void testParsePathDefault() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/path/", false);
        // Path is OPTIONAL, defaults to the request path
        final Header header = new BasicHeader("Set-Cookie2", "name=value;Version=1");
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        final ClientCookie cookie = (ClientCookie) cookies.get(0);
        Assertions.assertEquals("/path", cookie.getPath());
        Assertions.assertFalse(cookie.containsAttribute(ClientCookie.PATH_ATTR));
    }

    @Test
    void testParseNullPath() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        final Header header = new BasicHeader("Set-Cookie2", "name=value;Path=;Version=1");
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        final ClientCookie cookie = (ClientCookie) cookies.get(0);
        Assertions.assertEquals("/", cookie.getPath());
        Assertions.assertTrue(cookie.containsAttribute(ClientCookie.PATH_ATTR));
    }

    @Test
    void testParseBlankPath() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        final Header header = new BasicHeader("Set-Cookie2", "name=value;Path=\"   \";Version=1");
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        final ClientCookie cookie = (ClientCookie) cookies.get(0);
        Assertions.assertEquals("/", cookie.getPath());
        Assertions.assertTrue(cookie.containsAttribute(ClientCookie.PATH_ATTR));
    }

    /**
     * Test parsing cookie {@code "Domain"} attribute.
     */
    @Test
    void testParseDomain() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        Header header = new BasicHeader("Set-Cookie2", "name=value;Domain=.domain.com;Version=1;Domain=");
        List<Cookie> cookies = cookiespec.parse(header, origin);
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        // only the first occurrence of domain attribute is considered, others ignored
        ClientCookie cookie = (ClientCookie) cookies.get(0);
        Assertions.assertEquals(".domain.com", cookie.getDomain());
        Assertions.assertTrue(cookie.containsAttribute(ClientCookie.DOMAIN_ATTR));

        // should put a leading dot if there is no dot in front of domain
        header = new BasicHeader("Set-Cookie2", "name=value;Domain=domain.com;Version=1");
        cookies = cookiespec.parse(header, origin);
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        cookie = (ClientCookie) cookies.get(0);
        Assertions.assertEquals(".domain.com", cookie.getDomain());
    }

    @Test
    void testParseDomainDefaultValue() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        // Domain is OPTIONAL, defaults to the request host
        final Header header = new BasicHeader("Set-Cookie2", "name=value;Version=1");
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        final ClientCookie cookie = (ClientCookie) cookies.get(0);
        Assertions.assertEquals("www.domain.com", cookie.getDomain());
        Assertions.assertFalse(cookie.containsAttribute(ClientCookie.DOMAIN_ATTR));
    }

    @Test
    void testParseNullDomain() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        // domain cannot be null
        final Header header = new BasicHeader("Set-Cookie2", "name=value;Domain=;Version=1");
        try {
            cookiespec.parse(header, origin);
            Assertions.fail("MalformedCookieException should have been thrown");
        } catch (final MalformedCookieException ex) {
            // expected
        }
    }

    @Test
    void testParseBlankDomain() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        final Header header = new BasicHeader("Set-Cookie2", "name=value;Domain=\"   \";Version=1");
        try {
            cookiespec.parse(header, origin);
            Assertions.fail("MalformedCookieException should have been thrown");
        } catch (final MalformedCookieException ex) {
            // expected
        }
    }

    /**
     * Test parsing cookie {@code "Port"} attribute.
     */
    @Test
    void testParsePort() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        final Header header = new BasicHeader("Set-Cookie2", "name=value;Port=\"80,800,8000\";Version=1;Port=nonsense");
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        // only the first occurrence of port attribute is considered, others ignored
        final ClientCookie cookie = (ClientCookie) cookies.get(0);
        final int[] ports = cookie.getPorts();
        Assertions.assertNotNull(ports);
        Assertions.assertEquals(3, ports.length);
        Assertions.assertEquals(80, ports[0]);
        Assertions.assertEquals(800, ports[1]);
        Assertions.assertEquals(8000, ports[2]);
        Assertions.assertTrue(cookie.containsAttribute(ClientCookie.PORT_ATTR));
    }

    @Test
    void testParsePortDefault() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        // Port is OPTIONAL, cookie can be accepted from any port
        final Header header = new BasicHeader("Set-Cookie2", "name=value;Version=1");
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        final ClientCookie cookie = (ClientCookie) cookies.get(0);
        Assertions.assertFalse(cookie.containsAttribute(ClientCookie.PORT_ATTR));
    }

    @Test
    void testParseNullPort() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        // null port defaults to request port
        final Header header = new BasicHeader("Set-Cookie2", "name=value;Port=;Version=1");
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        final ClientCookie cookie = (ClientCookie) cookies.get(0);
        final int[] ports = cookie.getPorts();
        Assertions.assertNotNull(ports);
        Assertions.assertEquals(1, ports.length);
        Assertions.assertEquals(80, ports[0]);
        Assertions.assertEquals("", cookie.getAttribute(ClientCookie.PORT_ATTR));
    }

    @Test
    void testParseBlankPort() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        // blank port defaults to request port
        final Header header = new BasicHeader("Set-Cookie2", "name=value;Port=\"  \";Version=1");
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        final ClientCookie cookie = (ClientCookie) cookies.get(0);
        final int[] ports = cookie.getPorts();
        Assertions.assertNotNull(ports);
        Assertions.assertEquals(1, ports.length);
        Assertions.assertEquals(80, ports[0]);
        Assertions.assertEquals("  ", cookie.getAttribute(ClientCookie.PORT_ATTR));
    }

    @Test
    void testParseInvalidPort() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        final Header header = new BasicHeader("Set-Cookie2", "name=value;Port=nonsense;Version=1");
        try {
            cookiespec.parse(header, origin);
            Assertions.fail("MalformedCookieException should have been thrown");
        } catch (final MalformedCookieException ex) {
            // expected
        }
    }

    @Test
    void testParseNegativePort() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        final Header header = new BasicHeader("Set-Cookie2", "name=value;Port=\"80,-800,8000\";Version=1");
        try {
            cookiespec.parse(header, origin);
            Assertions.fail("MalformedCookieException should have been thrown");
        } catch (final MalformedCookieException ex) {
            // expected
        }
    }

    /**
     * test parsing cookie name/value.
     */
    @Test
    void testParseNameValue() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        final Header header = new BasicHeader("Set-Cookie2", "name=value;Version=1;");
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        final ClientCookie cookie = (ClientCookie) cookies.get(0);
        Assertions.assertEquals("name", cookie.getName());
        Assertions.assertEquals("value", cookie.getValue());
    }

    /**
     * test parsing cookie {@code "Version"} attribute.
     */
    @Test
    void testParseVersion() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        final Header header = new BasicHeader("Set-Cookie2", "name=value;Version=1;");
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        final ClientCookie cookie = (ClientCookie) cookies.get(0);
        Assertions.assertEquals(1, cookie.getVersion());
        Assertions.assertTrue(cookie.containsAttribute(ClientCookie.VERSION_ATTR));
    }

    @Test
    void testParseNullVersion() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        // version cannot be null
        final Header header = new BasicHeader("Set-Cookie2", "name=value;Version=;");
        try {
            cookiespec.parse(header, origin);
            Assertions.fail("MalformedCookieException should have been thrown");
        } catch (final MalformedCookieException ex) {
            // expected
        }
    }

    @Test
    void testParseNegativeVersion() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        final Header header = new BasicHeader("Set-Cookie2", "name=value;Version=-1;");
        try {
            cookiespec.parse(header, origin);
            Assertions.fail("MalformedCookieException should have been thrown");
        } catch (final MalformedCookieException ex) {
            // expected
        }
    }
    /**
     * test parsing cookie {@code "Max-age"} attribute.
     */
    @Test
    void testParseMaxage() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        final Header header = new BasicHeader("Set-Cookie2", "name=value;Max-age=3600;Version=1;Max-age=nonsense");
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        // only the first occurence of max-age attribute is considered, others ignored
        final ClientCookie cookie = (ClientCookie) cookies.get(0);
        Assertions.assertFalse(cookie.isExpired(new Date()));
    }

    @Test
    void testParseMaxageDefault() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        // Max-age is OPTIONAL, defaults to session cookie
        final Header header = new BasicHeader("Set-Cookie2", "name=value;Version=1");
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        final ClientCookie cookie = (ClientCookie) cookies.get(0);
        Assertions.assertFalse(cookie.isPersistent());
    }

    @Test
    void testParseNullMaxage() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        final Header header = new BasicHeader("Set-Cookie2", "name=value;Max-age=;Version=1");
        try {
            cookiespec.parse(header, origin);
            Assertions.fail("MalformedCookieException should have been thrown");
        } catch (final MalformedCookieException ex) {
            // expected
        }
    }

    @Test
    void testParseNegativeMaxage() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        final Header header = new BasicHeader("Set-Cookie2", "name=value;Max-age=-3600;Version=1;");
        try {
            cookiespec.parse(header, origin);
            Assertions.fail("MalformedCookieException should have been thrown");
        } catch (final MalformedCookieException ex) {
            // expected
        }
    }

    /**
     * test parsing {@code "Secure"} attribute.
     */
    @Test
    void testParseSecure() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        final Header header = new BasicHeader("Set-Cookie2", "name=value;Secure;Version=1");
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        final ClientCookie cookie = (ClientCookie) cookies.get(0);
        Assertions.assertTrue(cookie.isSecure());
    }

    /**
     * test parsing {@code "Discard"} attribute.
     */
    @Test
    void testParseDiscard() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        Header header = new BasicHeader("Set-Cookie2", "name=value;Discard;Max-age=36000;Version=1");
        List<Cookie> cookies = cookiespec.parse(header, origin);
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        ClientCookie cookie = (ClientCookie) cookies.get(0);
        // discard overrides max-age
        Assertions.assertFalse(cookie.isPersistent());

        // Discard is OPTIONAL, default behavior is dictated by max-age
        header = new BasicHeader("Set-Cookie2", "name=value;Max-age=36000;Version=1");
        cookies = cookiespec.parse(header, origin);
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        cookie = (ClientCookie) cookies.get(0);
        Assertions.assertTrue(cookie.isPersistent());
    }

    /**
     * test parsing {@code "Comment"}, {@code "CommentURL"} and
     * {@code "Secure"} attributes.
     */
    @Test
    void testParseOtherAttributes() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        Header header = new BasicHeader("Set-Cookie2", "name=value;Comment=\"good cookie\";" +
                "CommentURL=\"www.domain.com/goodcookie/\";Secure;Version=1");
        List<Cookie> cookies = cookiespec.parse(header, origin);
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        ClientCookie cookie = (ClientCookie) cookies.get(0);
        Assertions.assertEquals("good cookie", cookie.getComment());
        Assertions.assertEquals("www.domain.com/goodcookie/", cookie.getCommentURL());
        Assertions.assertTrue(cookie.isSecure());

        // Comment, CommentURL, Secure are OPTIONAL
        header = new BasicHeader("Set-Cookie2", "name=value;Version=1");
        cookies = cookiespec.parse(header, origin);
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        cookie = (ClientCookie) cookies.get(0);
        Assertions.assertFalse(cookie.isSecure());
    }

    /**
     * Test parsing header with 2 cookies (separated by comma)
     */
    @Test
    void testCookiesWithComma() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        final Header header = new BasicHeader("Set-Cookie2", "a=b,c");
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(2, cookies.size());
        Assertions.assertEquals("a", cookies.get(0).getName());
        Assertions.assertEquals("b", cookies.get(0).getValue());
        Assertions.assertEquals("c", cookies.get(1).getName());
        Assertions.assertEquals(null, cookies.get(1).getValue());
    }

    // ------------------------------------------------------- Test Cookie Validation

    /**
     * Test {@code Domain} validation when domain is not specified
     * in {@code Set-Cookie2} header.
     */
    @Test
    void testValidateNoDomain() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        final Header header = new BasicHeader("Set-Cookie2", "name=value;Version=1");
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        for (int i = 0; i < cookies.size(); i++) {
            cookiespec.validate(cookies.get(i), origin);
        }
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        final ClientCookie cookie = (ClientCookie) cookies.get(0);
        // cookie domain must string match request host
        Assertions.assertEquals("www.domain.com", cookie.getDomain());
    }

    /**
     * Test {@code Domain} validation. Cookie domain attribute must have a
     * leading dot.
     */
    @Test
    void testValidateDomainLeadingDot() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        final Header header = new BasicHeader("Set-Cookie2", "name=value;Domain=domain.com;Version=1");
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        for (int i = 0; i < cookies.size(); i++) {
            cookiespec.validate(cookies.get(i), origin);
        }
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        final ClientCookie cookie = (ClientCookie) cookies.get(0);
        Assertions.assertEquals(".domain.com", cookie.getDomain());
    }

    /**
     * Test {@code Domain} validation. Domain must have at least one embedded dot.
     */
    @Test
    void testValidateDomainEmbeddedDot() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        CookieOrigin origin = new CookieOrigin("b.com", 80, "/", false);
        Header header = new BasicHeader("Set-Cookie2", "name=value; domain=.com; version=1");
        try {
            final List<Cookie> cookies = cookiespec.parse(header, origin);
            for (int i = 0; i < cookies.size(); i++) {
                cookiespec.validate(cookies.get(i), origin);
            }
            Assertions.fail("MalformedCookieException should have been thrown");
        } catch (final MalformedCookieException expected) { }

        origin = new CookieOrigin("www.domain.com", 80, "/", false);
        header = new BasicHeader("Set-Cookie2", "name=value;Domain=domain.com;Version=1");
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        for (int i = 0; i < cookies.size(); i++) {
            cookiespec.validate(cookies.get(i), origin);
        }
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
    }

    /**
     * Test local {@code Domain} validation. Simple host names
     * (without any dots) are valid only when cookie domain is specified
     * as ".local".
     */
    @Test
    void testValidateDomainLocal() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("simplehost", 80, "/", false);
        // when domain is specified as .local, simple host names are valid
        Header header = new BasicHeader("Set-Cookie2", "name=value; domain=.local; version=1");
        List<Cookie> cookies = cookiespec.parse(header, origin);
        for (int i = 0; i < cookies.size(); i++) {
            cookiespec.validate(cookies.get(i), origin);
        }
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        final ClientCookie cookie = (ClientCookie) cookies.get(0);
        Assertions.assertEquals(".local", cookie.getDomain());

        // when domain is NOT specified as .local, simple host names are invalid
        header = new BasicHeader("Set-Cookie2", "name=value; domain=domain.com; version=1");
        try {
            // since domain is not .local, this must Assert.fail
            cookies = cookiespec.parse(header, origin);
            for (int i = 0; i < cookies.size(); i++) {
                cookiespec.validate(cookies.get(i), origin);
            }
            Assertions.fail("MalformedCookieException should have been thrown");
        } catch (final MalformedCookieException expected) { }
    }

    @Test
    void testValidateDomainLocalhost() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("localhost", 80, "/", false);
        final Header header = new BasicHeader("Set-Cookie2", "name=value; version=1");
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        for (int i = 0; i < cookies.size(); i++) {
            cookiespec.validate(cookies.get(i), origin);
        }
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        final ClientCookie cookie = (ClientCookie) cookies.get(0);
        Assertions.assertEquals("localhost.local", cookie.getDomain());
    }

    /**
     * Test {@code Domain} validation. Effective host name
     * must domain-match domain attribute.
     */
    @Test
    void testValidateDomainEffectiveHost() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();

        // cookie domain does not domain-match request host
        Header header = new BasicHeader("Set-Cookie2", "name=value; domain=.domain.com; version=1");
        try {
            final CookieOrigin origin = new CookieOrigin("www.domain.org", 80, "/", false);
            final List<Cookie> cookies = cookiespec.parse(header, origin);
            for (int i = 0; i < cookies.size(); i++) {
                cookiespec.validate(cookies.get(i), origin);
            }
            Assertions.fail("MalformedCookieException should have been thrown");
        } catch (final MalformedCookieException expected) { }

        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        // cookie domain domain-matches request host
        header = new BasicHeader("Set-Cookie2", "name=value; domain=.domain.com; version=1");
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        for (int i = 0; i < cookies.size(); i++) {
            cookiespec.validate(cookies.get(i), origin);
        }
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
    }

    /**
     * Test local {@code Domain} validation.
     * Effective host name minus domain must not contain any dots.
     */
    @Test
    void testValidateDomainIllegal() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("a.b.domain.com", 80, "/", false);
        final Header header = new BasicHeader("Set-Cookie2", "name=value; domain=.domain.com; version=1");
        try {
            final List<Cookie> cookies = cookiespec.parse(header, origin);
            for (int i = 0; i < cookies.size(); i++) {
                cookiespec.validate(cookies.get(i), origin);
            }
            Assertions.fail("MalformedCookieException should have been thrown");
        } catch (final MalformedCookieException expected) { }
    }

    /**
     * Test cookie {@code Path} validation. Cookie path attribute must path-match
     * request path.
     */
    @Test
    void testValidatePath() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        Header header = new BasicHeader("Set-Cookie2", "name=value;path=/path;version=1");
        try {
            final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
            final List<Cookie> cookies = cookiespec.parse(header, origin);
            for (int i = 0; i < cookies.size(); i++) {
                cookiespec.validate(cookies.get(i), origin);
            }
            Assertions.fail("MalformedCookieException exception should have been thrown");
        } catch (final MalformedCookieException expected) { }

        // path-matching is case-sensitive
        header = new BasicHeader("Set-Cookie2", "name=value;path=/Path;version=1");
        try {
            final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/path", false);
            final List<Cookie> cookies = cookiespec.parse(header, origin);
            for (int i = 0; i < cookies.size(); i++) {
                cookiespec.validate(cookies.get(i), origin);
            }
            Assertions.fail("MalformedCookieException exception should have been thrown");
        } catch (final MalformedCookieException expected) { }

        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/path/path1", false);
        header = new BasicHeader("Set-Cookie2", "name=value;path=/path;version=1");
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        for (int i = 0; i < cookies.size(); i++) {
            cookiespec.validate(cookies.get(i), origin);
        }
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        Assertions.assertEquals("/path", cookies.get(0).getPath());
    }

    /**
     * Test cookie name validation.
     */
    @Test
    void testValidateCookieName() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("127.0.0.1", 80, "/", false);
        // cookie name must not contain blanks
        Header header = new BasicHeader("Set-Cookie2", "invalid name=value; version=1");
        try {
            final List<Cookie> cookies = cookiespec.parse(header, origin);
            for (int i = 0; i < cookies.size(); i++) {
                cookiespec.validate(cookies.get(i), origin);
            }
            Assertions.fail("MalformedCookieException exception should have been thrown");
        } catch (final MalformedCookieException expected) { }

        // cookie name must not start with '$'.
        header = new BasicHeader("Set-Cookie2", "$invalid_name=value; version=1");
        try {
            final List<Cookie> cookies = cookiespec.parse(header, origin);
            for (int i = 0; i < cookies.size(); i++) {
                cookiespec.validate(cookies.get(i), origin);
            }
            Assertions.fail("MalformedCookieException exception should have been thrown");
        } catch (final MalformedCookieException expected) { }

        // valid name
        header = new BasicHeader("Set-Cookie2", "name=value; version=1");
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        final ClientCookie cookie = (ClientCookie) cookies.get(0);
        Assertions.assertEquals("name", cookie.getName());
        Assertions.assertEquals("value", cookie.getValue());
    }

    /**
     * Test cookie {@code Port} validation. Request port must be in the
     * port attribute list.
     */
    @Test
    void testValidatePort() throws Exception {
        final Header header = new BasicHeader("Set-Cookie2", "name=value; Port=\"80,800\"; version=1");
        final CookieSpec cookiespec = new RFC2965Spec();
        try {
            final CookieOrigin origin = new CookieOrigin("www.domain.com", 8000, "/", false);
            final List<Cookie> cookies = cookiespec.parse(header, origin);
            for (int i = 0; i < cookies.size(); i++) {
                cookiespec.validate(cookies.get(i), origin);
            }
            Assertions.fail("MalformedCookieException should have been thrown");
        } catch (final MalformedCookieException expected) { }

        // valid port list
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        for (int i = 0; i < cookies.size(); i++) {
            cookiespec.validate(cookies.get(i), origin);
        }
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        final ClientCookie cookie = (ClientCookie) cookies.get(0);
        final int[] ports = cookie.getPorts();
        Assertions.assertNotNull(ports);
        Assertions.assertEquals(2, ports.length);
        Assertions.assertEquals(80, ports[0]);
        Assertions.assertEquals(800, ports[1]);
    }

    /**
     * Test cookie {@code Version} validation.
     */
    @Test
    void testValidateVersion() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        // version attribute is REQUIRED
        final Header header = new BasicHeader("Set-Cookie2", "name=value");
        try {
            final CookieOrigin origin = new CookieOrigin("www.domain.com", 8000, "/", false);
            final List<Cookie> cookies = cookiespec.parse(header, origin);
            for (int i = 0; i < cookies.size(); i++) {
                cookiespec.validate(cookies.get(i), origin);
            }
            Assertions.fail("MalformedCookieException should have been thrown");
        } catch (final MalformedCookieException expected) { }
    }

    // ------------------------------------------------------- Test Cookie Matching

    /**
     * test cookie {@code Path} matching. Cookie path attribute must path-match
     * path of the request URI.
     */
    @Test
    void testMatchPath() throws Exception {
        final BasicClientCookie2 cookie = new BasicClientCookie2("name", "value");
        cookie.setDomain(".domain.com");
        cookie.setPath("/path");
        cookie.setPorts(new int[] {80});
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin1 = new CookieOrigin("www.domain.com", 80, "/", false);
        Assertions.assertFalse(cookiespec.match(cookie, origin1));
        final CookieOrigin origin2 = new CookieOrigin("www.domain.com", 80, "/path/path1", false);
        Assertions.assertTrue(cookiespec.match(cookie, origin2));
    }

    /**
     * test cookie {@code Domain} matching.
     */
    @Test
    void testMatchDomain() throws Exception {
        final BasicClientCookie2 cookie = new BasicClientCookie2("name", "value");
        cookie.setDomain(".domain.com");
        cookie.setPath("/");
        cookie.setPorts(new int[] {80});
        final CookieSpec cookiespec = new RFC2965Spec();
        // effective host name minus domain must not contain any dots
        final CookieOrigin origin1 = new CookieOrigin("a.b.domain.com" /* request host */, 80, "/", false);
        Assertions.assertFalse(cookiespec.match(cookie, origin1));
        // The effective host name MUST domain-match the Domain
        // attribute of the cookie.
        final CookieOrigin origin2 = new CookieOrigin("www.domain.org" /* request host */, 80, "/", false);
        Assertions.assertFalse(cookiespec.match(cookie, origin2));
        final CookieOrigin origin3 = new CookieOrigin("www.domain.com" /* request host */, 80, "/", false);
        Assertions.assertTrue(cookiespec.match(cookie, origin3));
    }

    /**
     * test cookie local {@code Domain} matching.
     */
    @Test
    void testMatchDomainLocal() throws Exception {
        final BasicClientCookie2 cookie = new BasicClientCookie2("name", "value");
        cookie.setDomain(".local");
        cookie.setPath("/");
        cookie.setPorts(new int[] {80});
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin1 = new CookieOrigin("host" /* request host */, 80, "/", false);
        Assertions.assertTrue(cookiespec.match(cookie, origin1));
        final CookieOrigin origin2 = new CookieOrigin("host.com" /* request host */, 80, "/", false);
        Assertions.assertFalse(cookiespec.match(cookie, origin2));
    }

    /**
     * test cookie {@code Port} matching.
     */
    @Test
    void testMatchPort() throws Exception {
        // cookie can be sent to any port if port attribute not specified
        BasicClientCookie2 cookie = new BasicClientCookie2("name", "value");
        cookie.setDomain(".domain.com");
        cookie.setPath("/");
        cookie.setPorts(null);

        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin1 = new CookieOrigin("www.domain.com", 8080 /* request port */, "/", false);
        Assertions.assertTrue(cookiespec.match(cookie, origin1));
        final CookieOrigin origin2 = new CookieOrigin("www.domain.com", 323 /* request port */, "/", false);
        Assertions.assertTrue(cookiespec.match(cookie, origin2));

        // otherwise, request port must be in cookie's port list
        cookie = new BasicClientCookie2("name", "value");
        cookie.setDomain(".domain.com");
        cookie.setPath("/");
        cookie.setPorts(new int[] {80, 8080});
        cookie.setAttribute(ClientCookie.PORT_ATTR, "80, 8080");
        final CookieOrigin origin3 = new CookieOrigin("www.domain.com", 434 /* request port */, "/", false);
        Assertions.assertFalse(cookiespec.match(cookie, origin3));
        final CookieOrigin origin4 = new CookieOrigin("www.domain.com", 8080 /* request port */, "/", false);
        Assertions.assertTrue(cookiespec.match(cookie, origin4));
    }

    /**
     * test cookie expiration.
     */
    @Test
    void testCookieExpiration() throws Exception {
        final Date now = new Date();

        final Date beforeOneHour = new Date(now.getTime() - 3600 * 1000L);
        BasicClientCookie2 cookie = new BasicClientCookie2("name", "value");
        cookie.setDomain(".domain.com");
        cookie.setPath("/");
        cookie.setPorts(null);
        cookie.setExpiryDate(beforeOneHour);

        Assertions.assertTrue(cookie.isExpired(now));

        final Date afterOneHour = new Date(now.getTime() + 3600 * 1000L);
        cookie = new BasicClientCookie2("name", "value");
        cookie.setDomain(".domain.com");
        cookie.setPath("/");
        cookie.setPorts(null);
        cookie.setExpiryDate(afterOneHour);

        Assertions.assertFalse(cookie.isExpired(now));

        // discard attributes overrides cookie age, makes it a session cookie.
        cookie.setDiscard(true);
        Assertions.assertFalse(cookie.isPersistent());
        Assertions.assertTrue(cookie.isExpired(now));
    }

    /**
     * test cookie {@code Secure} attribute.
     */
    @Test
    void testCookieSecure() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        // secure cookie can only be sent over a secure connection
        final BasicClientCookie2 cookie = new BasicClientCookie2("name", "value");
        cookie.setDomain(".domain.com");
        cookie.setPath("/");
        cookie.setSecure(true);
        final CookieOrigin origin1 = new CookieOrigin("www.domain.com", 80, "/", false);
        Assertions.assertFalse(cookiespec.match(cookie, origin1));
        final CookieOrigin origin2 = new CookieOrigin("www.domain.com", 80, "/", true);
        Assertions.assertTrue(cookiespec.match(cookie, origin2));
    }

    // ------------------------------------------------------- Test Cookie Formatting

    /**
     * Tests RFC 2965 compliant cookie formatting.
     */
    @Test
    void testRFC2965CookieFormatting() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec(null, true);
        final BasicClientCookie2 cookie1 = new BasicClientCookie2("name1", "value");
        cookie1.setDomain(".domain.com");
        cookie1.setPath("/");
        cookie1.setPorts(new int[] {80,8080});
        cookie1.setVersion(1);
        // domain, path, port specified
        cookie1.setAttribute(ClientCookie.DOMAIN_ATTR, ".domain.com");
        cookie1.setAttribute(ClientCookie.PATH_ATTR, "/");
        cookie1.setAttribute(ClientCookie.PORT_ATTR, "80,8080");

        List<Cookie> cookies = new ArrayList<Cookie>();
        cookies.add(cookie1);
        List<Header> headers = cookiespec.formatCookies(cookies);
        Assertions.assertNotNull(headers);
        Assertions.assertEquals(1, headers.size());
        Assertions.assertEquals("$Version=1; name1=\"value\"; $Path=\"/\"; $Domain=\".domain.com\"; $Port=\"80,8080\"",
                headers.get(0).getValue());


        final BasicClientCookie2 cookie2 = new BasicClientCookie2("name2", "value");
        cookie2.setDomain(".domain.com");
        cookie2.setPath("/a/");
        cookie2.setPorts(new int[] {80,8080});
        cookie2.setVersion(2);
        // domain, path specified  but port unspecified
        cookie2.setAttribute(ClientCookie.DOMAIN_ATTR, ".domain.com");
        cookie2.setAttribute(ClientCookie.PATH_ATTR, "/a/");

        cookies = new ArrayList<Cookie>();
        cookies.add(cookie2);
        headers = cookiespec.formatCookies(cookies);
        Assertions.assertNotNull(headers);
        Assertions.assertEquals(1, headers.size());
        Assertions.assertEquals("$Version=2; name2=\"value\"; $Path=\"/a/\"; $Domain=\".domain.com\"",
                headers.get(0).getValue());

        final BasicClientCookie2 cookie3 = new BasicClientCookie2("name3", "value");
        cookie3.setDomain(".domain.com");
        cookie3.setPath("/a/b/");
        cookie3.setPorts(new int[] {80,8080});
        cookie3.setVersion(1);
        // path specified, port specified but blank, domain unspecified
        cookie3.setAttribute(ClientCookie.PATH_ATTR, "/a/b/");
        cookie3.setAttribute(ClientCookie.PORT_ATTR, "  ");

        cookies = new ArrayList<Cookie>();
        cookies.add(cookie3);
        headers = cookiespec.formatCookies(cookies);
        Assertions.assertNotNull(headers);
        Assertions.assertEquals(1, headers.size());
        Assertions.assertEquals("$Version=1; name3=\"value\"; $Path=\"/a/b/\"; $Port=\"\"",
                headers.get(0).getValue());

        cookies = new ArrayList<Cookie>();
        cookies.add(cookie3);
        cookies.add(cookie2);
        cookies.add(cookie1);
        headers = cookiespec.formatCookies(cookies);
        Assertions.assertNotNull(headers);
        Assertions.assertEquals(1, headers.size());
        Assertions.assertEquals("$Version=1; " +
                "name3=\"value\"; $Path=\"/a/b/\"; $Port=\"\"; " +
                "name2=\"value\"; $Path=\"/a/\"; $Domain=\".domain.com\"; " +
                "name1=\"value\"; $Path=\"/\"; $Domain=\".domain.com\"; $Port=\"80,8080\"",
                headers.get(0).getValue());
    }

    /**
     * Tests RFC 2965 compliant cookies formatting.
     */
    @Test
    void testRFC2965CookiesFormatting() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec(null, true);
        final BasicClientCookie2 cookie1 = new BasicClientCookie2("name1", "value1");
        cookie1.setDomain(".domain.com");
        cookie1.setPath("/");
        cookie1.setPorts(new int[] {80,8080});
        cookie1.setVersion(1);
        // domain, path, port specified
        cookie1.setAttribute(ClientCookie.DOMAIN_ATTR, ".domain.com");
        cookie1.setAttribute(ClientCookie.PATH_ATTR, "/");
        cookie1.setAttribute(ClientCookie.PORT_ATTR, "80,8080");

        final BasicClientCookie2 cookie2 = new BasicClientCookie2("name2", "");
        cookie2.setDomain(".domain.com");
        cookie2.setPath("/");
        cookie2.setPorts(new int[] {80,8080});
        cookie2.setVersion(1);
        // value null, domain, path specified
        cookie2.setAttribute(ClientCookie.DOMAIN_ATTR, ".domain.com");
        cookie2.setAttribute(ClientCookie.PATH_ATTR, "/");

        final List<Cookie> cookies = new ArrayList<Cookie>();
        cookies.add(cookie1);
        cookies.add(cookie2);
        final List<Header> headers = cookiespec.formatCookies(cookies);
        Assertions.assertNotNull(headers);
        Assertions.assertEquals(1, headers.size());

        Assertions.assertEquals("$Version=1; name1=\"value1\"; $Path=\"/\"; $Domain=\".domain.com\"; $Port=\"80,8080\"; " +
            "name2=\"\"; $Path=\"/\"; $Domain=\".domain.com\"",
            headers.get(0).getValue());
    }

    // ------------------------------------------------------- Backward compatibility tests

    /**
     * Test rejection of {@code Set-Cookie} header.
     */
    @Test
    void testRejectSetCookie() throws Exception {
        final CookieSpec cookiespec = new RFC2965Spec();
        final CookieOrigin origin = new CookieOrigin("www.domain.com", 80, "/", false);
        final Header header = new BasicHeader("Set-Cookie", "name=value; domain=.domain.com; version=1");
        try {
            cookiespec.parse(header, origin);
        } catch (final MalformedCookieException ex) {
            // expected
        }
    }

}

