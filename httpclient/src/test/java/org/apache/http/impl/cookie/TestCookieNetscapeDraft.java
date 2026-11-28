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
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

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
 * Test cases for Netscape cookie draft
 */
class TestCookieNetscapeDraft {

    @Test
    void testParseAbsPath() throws Exception {
        final Header header = new BasicHeader("Set-Cookie", "name1=value1;Path=/path/");

        final CookieSpec cookiespec = new NetscapeDraftSpec();
        final CookieOrigin origin = new CookieOrigin("host", 80, "/path/", true);
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        for (int i = 0; i < cookies.size(); i++) {
            cookiespec.validate(cookies.get(i), origin);
        }
        Assertions.assertEquals(1,cookies.size(),"Found 1 cookies.");
        Assertions.assertEquals("name1",cookies.get(0).getName(),"Name");
        Assertions.assertEquals("value1",cookies.get(0).getValue(),"Value");
        Assertions.assertEquals("host",cookies.get(0).getDomain(),"Domain");
        Assertions.assertEquals("/path/",cookies.get(0).getPath(),"Path");
    }

    @Test
    void testParseAbsPath2() throws Exception {
        final Header header = new BasicHeader("Set-Cookie", "name1=value1;Path=/");

        final CookieSpec cookiespec = new NetscapeDraftSpec();
        final CookieOrigin origin = new CookieOrigin("host", 80, "/", true);
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        for (int i = 0; i < cookies.size(); i++) {
            cookiespec.validate(cookies.get(i), origin);
        }
        Assertions.assertEquals(1,cookies.size(),"Found 1 cookies.");
        Assertions.assertEquals("name1",cookies.get(0).getName(),"Name");
        Assertions.assertEquals("value1",cookies.get(0).getValue(),"Value");
        Assertions.assertEquals("host",cookies.get(0).getDomain(),"Domain");
        Assertions.assertEquals("/",cookies.get(0).getPath(),"Path");
    }

    @Test
    void testParseRelativePath() throws Exception {
        final Header header = new BasicHeader("Set-Cookie", "name1=value1;Path=whatever");

        final CookieSpec cookiespec = new NetscapeDraftSpec();
        final CookieOrigin origin = new CookieOrigin("host", 80, "whatever", true);
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        for (int i = 0; i < cookies.size(); i++) {
            cookiespec.validate(cookies.get(i), origin);
        }
        Assertions.assertEquals(1,cookies.size(),"Found 1 cookies.");
        Assertions.assertEquals("name1",cookies.get(0).getName(),"Name");
        Assertions.assertEquals("value1",cookies.get(0).getValue(),"Value");
        Assertions.assertEquals("host",cookies.get(0).getDomain(),"Domain");
        Assertions.assertEquals("whatever",cookies.get(0).getPath(),"Path");
    }

    @Test
    void testParseWithIllegalNetscapeDomain1() throws Exception {
        final Header header = new BasicHeader("Set-Cookie","cookie-name=cookie-value; domain=.com");

        final CookieSpec cookiespec = new NetscapeDraftSpec();
        try {
            final CookieOrigin origin = new CookieOrigin("a.com", 80, "/", false);
            final List<Cookie> cookies = cookiespec.parse(header, origin);
            for (int i = 0; i < cookies.size(); i++) {
                cookiespec.validate(cookies.get(i), origin);
            }
            Assertions.fail("MalformedCookieException exception should have been thrown");
        } catch (final MalformedCookieException e) {
            // expected
        }
    }

    @Test
    void testParseWithWrongNetscapeDomain2() throws Exception {
        final Header header = new BasicHeader("Set-Cookie","cookie-name=cookie-value; domain=.y.z");

        final CookieSpec cookiespec = new NetscapeDraftSpec();
        try {
            final CookieOrigin origin = new CookieOrigin("x.y.z", 80, "/", false);
            final List<Cookie> cookies = cookiespec.parse(header, origin);
            for (int i = 0; i < cookies.size(); i++) {
                cookiespec.validate(cookies.get(i), origin);
            }
            Assertions.fail("MalformedCookieException exception should have been thrown");
        } catch (final MalformedCookieException e) {
            // expected
        }
    }

    @Test
    void testParseVersionIgnored() throws Exception {
        final Header header = new BasicHeader("Set-Cookie", "name1=value1;Path=/path/;Version=1;");

        final CookieSpec cookiespec = new NetscapeDraftSpec();
        final CookieOrigin origin = new CookieOrigin("host", 80, "/path/", true);
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        for (int i = 0; i < cookies.size(); i++) {
            cookiespec.validate(cookies.get(i), origin);
        }
        Assertions.assertEquals(1,cookies.size(),"Found 1 cookies.");
        final Cookie cookie = cookies.get(0);
        Assertions.assertEquals("name1",cookie.getName(), "Name");
        Assertions.assertEquals("value1", cookie.getValue(), "Value");
        Assertions.assertEquals("host", cookie.getDomain(), "Domain");
        Assertions.assertEquals("/path/",cookie.getPath(), "Path");
        Assertions.assertEquals(0, cookie.getVersion());
    }

    /**
     * Tests Netscape specific cookie formatting.
     */
    @Test
    void testNetscapeCookieFormatting() throws Exception {
        final Header header = new BasicHeader(
          "Set-Cookie", "name=value; path=/; domain=.mydomain.com");
        final CookieSpec cookiespec = new NetscapeDraftSpec();
        final CookieOrigin origin = new CookieOrigin("myhost.mydomain.com", 80, "/", false);
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        cookiespec.validate(cookies.get(0), origin);
        final List<Header> headers = cookiespec.formatCookies(cookies);
        Assertions.assertEquals(1, headers.size());
        Assertions.assertEquals("name=value", headers.get(0).getValue());
    }

    /**
     * Tests Netscape specific expire attribute parsing.
     */
    @Test
    void testNetscapeCookieExpireAttribute() throws Exception {
        final CookieSpec cookiespec = new NetscapeDraftSpec();
        final Header header = new BasicHeader("Set-Cookie",
            "name=value; path=/; domain=.mydomain.com; expires=Thu, 01-Jan-2070 00:00:10 GMT; comment=no_comment");
        final CookieOrigin origin = new CookieOrigin("myhost.mydomain.com", 80, "/", false);
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        cookiespec.validate(cookies.get(0), origin);
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        final Cookie cookie = cookies.get(0);
        final Calendar c = Calendar.getInstance();
        c.setTimeZone(TimeZone.getTimeZone("GMT"));
        c.setTime(cookie.getExpiryDate());
        final int year = c.get(Calendar.YEAR);
        Assertions.assertEquals(2070, year);
    }

    /**
     * Expire attribute with two digit year.
     */
    @Test
    void testNetscapeCookieExpireAttributeTwoDigitYear() throws Exception {
        final CookieSpec cookiespec = new NetscapeDraftSpec();
        final Header header = new BasicHeader("Set-Cookie",
            "name=value; path=/; domain=.mydomain.com; expires=Thursday, 01-Jan-70 00:00:10 GMT; comment=no_comment");
        final CookieOrigin origin = new CookieOrigin("myhost.mydomain.com", 80, "/", false);
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        cookiespec.validate(cookies.get(0), origin);
        Assertions.assertNotNull(cookies);
        Assertions.assertEquals(1, cookies.size());
        final Cookie cookie = cookies.get(0);
        final Calendar c = Calendar.getInstance();
        c.setTimeZone(TimeZone.getTimeZone("GMT"));
        c.setTime(cookie.getExpiryDate());
        final int year = c.get(Calendar.YEAR);
        Assertions.assertEquals(2070, year);
    }

    /**
     * Invalid expire attribute.
     */
    @Test
    void testNetscapeCookieInvalidExpireAttribute() throws Exception {
        final CookieSpec cookiespec = new NetscapeDraftSpec();
        final CookieOrigin origin = new CookieOrigin("myhost.mydomain.com", 80, "/", false);
        final Header header = new BasicHeader("Set-Cookie",
            "name=value; path=/; domain=.mydomain.com; expires=Thu 01-Jan-2070 00:00:10 GMT; comment=no_comment");
        try {
            final List<Cookie> cookies = cookiespec.parse(header, origin);
            cookiespec.validate(cookies.get(0), origin);
            Assertions.fail("MalformedCookieException exception should have been thrown");
        } catch (final MalformedCookieException e) {
            // expected
        }
    }

    /**
     * Tests Netscape specific expire attribute without a time zone.
     */
    @Test
    void testNetscapeCookieExpireAttributeNoTimeZone() throws Exception {
        final CookieSpec cookiespec = new NetscapeDraftSpec();
        final Header header = new BasicHeader("Set-Cookie",
            "name=value; expires=Thu, 01-Jan-2006 00:00:00 ");
        final CookieOrigin origin = new CookieOrigin("myhost.mydomain.com", 80, "/", false);
        try {
            cookiespec.parse(header, origin);
            Assertions.fail("MalformedCookieException should have been thrown");
        } catch (final MalformedCookieException ex) {
            // expected
        }
    }

    /**
     * Tests if cookie values with embedded comma are handled correctly.
     */
    @Test
    void testCookieWithComma() throws Exception {
        final Header header = new BasicHeader("Set-Cookie", "a=b,c");

        final CookieSpec cookiespec = new NetscapeDraftSpec();
        final CookieOrigin origin = new CookieOrigin("localhost", 80, "/", false);
        final List<Cookie> cookies = cookiespec.parse(header, origin);
        Assertions.assertEquals(1, cookies.size(), "number of cookies");
        Assertions.assertEquals("a", cookies.get(0).getName());
        Assertions.assertEquals("b,c", cookies.get(0).getValue());
    }

    @Test
    void testFormatCookies() throws Exception {
        final BasicClientCookie c1 = new BasicClientCookie("name1", "value1");
        c1.setDomain(".whatever.com");
        c1.setAttribute(ClientCookie.DOMAIN_ATTR, c1.getDomain());
        c1.setPath("/");
        c1.setAttribute(ClientCookie.PATH_ATTR, c1.getPath());

        final Cookie c2 = new BasicClientCookie("name2", "value2");
        final Cookie c3 = new BasicClientCookie("name3", null);

        final CookieSpec cookiespec = new NetscapeDraftSpec();
        final List<Cookie> cookies = new ArrayList<Cookie>();
        cookies.add(c1);
        cookies.add(c2);
        cookies.add(c3);
        final List<Header> headers = cookiespec.formatCookies(cookies);
        Assertions.assertNotNull(headers);
        Assertions.assertEquals(1, headers.size());
        Assertions.assertEquals("name1=value1; name2=value2; name3", headers.get(0).getValue());
    }

    @Test
    void testInvalidInput() throws Exception {
        final CookieSpec cookiespec = new NetscapeDraftSpec();
        try {
            cookiespec.parse(null, null);
            Assertions.fail("IllegalArgumentException must have been thrown");
        } catch (final IllegalArgumentException ex) {
            // expected
        }
        try {
            cookiespec.parse(new BasicHeader("Set-Cookie", "name=value"), null);
            Assertions.fail("IllegalArgumentException must have been thrown");
        } catch (final IllegalArgumentException ex) {
            // expected
        }
        try {
            cookiespec.formatCookies(null);
            Assertions.fail("IllegalArgumentException must have been thrown");
        } catch (final IllegalArgumentException ex) {
            // expected
        }
        try {
            final List<Cookie> cookies = new ArrayList<Cookie>();
            cookiespec.formatCookies(cookies);
            Assertions.fail("IllegalArgumentException must have been thrown");
        } catch (final IllegalArgumentException ex) {
            // expected
        }
    }

}

