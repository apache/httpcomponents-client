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

package org.apache.http.conn.util;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.List;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TestPublicSuffixMatcher {

    private static final String SOURCE_FILE = "suffixlistmatcher.txt";

    private PublicSuffixMatcher matcher;

    private static final Charset UTF_8 = Charset.forName("UTF-8");

    @BeforeEach
    void setUp() throws Exception {
        final ClassLoader classLoader = getClass().getClassLoader();
        final InputStream in = classLoader.getResourceAsStream(SOURCE_FILE);
        Assertions.assertNotNull(in);
        final List<PublicSuffixList> lists = new PublicSuffixListParser().parseByType(
                new InputStreamReader(in, UTF_8));
        matcher = new PublicSuffixMatcher(lists);
    }

    @Test
    void testGetDomainRootAnyType() {
        // Private
        Assertions.assertEquals("xx", matcher.getDomainRoot("example.XX"));
        Assertions.assertEquals("xx", matcher.getDomainRoot("www.example.XX"));
        Assertions.assertEquals("xx", matcher.getDomainRoot("www.blah.blah.example.XX"));
        Assertions.assertEquals("appspot.com", matcher.getDomainRoot("example.appspot.com"));
        // Too short
        Assertions.assertEquals(null, matcher.getDomainRoot("jp"));
        Assertions.assertEquals(null, matcher.getDomainRoot("ac.jp"));
        Assertions.assertEquals(null, matcher.getDomainRoot("any.tokyo.jp"));
        // ICANN
        Assertions.assertEquals("metro.tokyo.jp", matcher.getDomainRoot("metro.tokyo.jp"));
        Assertions.assertEquals("blah.blah.tokyo.jp", matcher.getDomainRoot("blah.blah.tokyo.jp"));
        Assertions.assertEquals("blah.ac.jp", matcher.getDomainRoot("blah.blah.ac.jp"));
        // Unknown
        Assertions.assertEquals("garbage", matcher.getDomainRoot("garbage"));
        Assertions.assertEquals("garbage", matcher.getDomainRoot("garbage.garbage"));
        Assertions.assertEquals("garbage", matcher.getDomainRoot("*.garbage.garbage"));
        Assertions.assertEquals("garbage", matcher.getDomainRoot("*.garbage.garbage.garbage"));
    }

    @Test
    void testGetDomainRootOnlyPRIVATE() {
        // Private
        Assertions.assertEquals("xx", matcher.getDomainRoot("example.XX", DomainType.PRIVATE));
        Assertions.assertEquals("xx", matcher.getDomainRoot("www.example.XX", DomainType.PRIVATE));
        Assertions.assertEquals("xx", matcher.getDomainRoot("www.blah.blah.example.XX", DomainType.PRIVATE));
        Assertions.assertEquals("appspot.com", matcher.getDomainRoot("example.appspot.com"));
        // Too short
        Assertions.assertEquals(null, matcher.getDomainRoot("jp", DomainType.PRIVATE));
        Assertions.assertEquals(null, matcher.getDomainRoot("ac.jp", DomainType.PRIVATE));
        Assertions.assertEquals(null, matcher.getDomainRoot("any.tokyo.jp", DomainType.PRIVATE));
        // ICANN
        Assertions.assertEquals(null, matcher.getDomainRoot("metro.tokyo.jp", DomainType.PRIVATE));
        Assertions.assertEquals(null, matcher.getDomainRoot("blah.blah.tokyo.jp", DomainType.PRIVATE));
        Assertions.assertEquals(null, matcher.getDomainRoot("blah.blah.ac.jp", DomainType.PRIVATE));
        // Unknown
        Assertions.assertEquals(null, matcher.getDomainRoot("garbage", DomainType.PRIVATE));
        Assertions.assertEquals(null, matcher.getDomainRoot("garbage.garbage", DomainType.PRIVATE));
        Assertions.assertEquals(null, matcher.getDomainRoot("*.garbage.garbage", DomainType.PRIVATE));
        Assertions.assertEquals(null, matcher.getDomainRoot("*.garbage.garbage.garbage", DomainType.PRIVATE));
    }

    @Test
    void testGetDomainRootOnlyICANN() {
        // Private
        Assertions.assertEquals(null, matcher.getDomainRoot("example.XX", DomainType.ICANN));
        Assertions.assertEquals(null, matcher.getDomainRoot("www.example.XX", DomainType.ICANN));
        Assertions.assertEquals(null, matcher.getDomainRoot("www.blah.blah.example.XX", DomainType.ICANN));
        // Too short
        Assertions.assertEquals(null, matcher.getDomainRoot("xx", DomainType.ICANN));
        Assertions.assertEquals(null, matcher.getDomainRoot("jp", DomainType.ICANN));
        Assertions.assertEquals(null, matcher.getDomainRoot("ac.jp", DomainType.ICANN));
        Assertions.assertEquals(null, matcher.getDomainRoot("any.tokyo.jp", DomainType.ICANN));
        // ICANN
        Assertions.assertEquals("metro.tokyo.jp", matcher.getDomainRoot("metro.tokyo.jp", DomainType.ICANN));
        Assertions.assertEquals("blah.blah.tokyo.jp", matcher.getDomainRoot("blah.blah.tokyo.jp", DomainType.ICANN));
        Assertions.assertEquals("blah.ac.jp", matcher.getDomainRoot("blah.blah.ac.jp", DomainType.ICANN));
        // Unknown
        Assertions.assertEquals(null, matcher.getDomainRoot("garbage", DomainType.ICANN));
        Assertions.assertEquals(null, matcher.getDomainRoot("garbage.garbage", DomainType.ICANN));
        Assertions.assertEquals(null, matcher.getDomainRoot("*.garbage.garbage", DomainType.ICANN));
        Assertions.assertEquals(null, matcher.getDomainRoot("*.garbage.garbage.garbage", DomainType.ICANN));
    }


    @Test
    void testMatch() {
        Assertions.assertTrue(matcher.matches(".jp"));
        Assertions.assertTrue(matcher.matches(".ac.jp"));
        Assertions.assertTrue(matcher.matches(".any.tokyo.jp"));
        // exception
        Assertions.assertFalse(matcher.matches(".metro.tokyo.jp"));
        Assertions.assertFalse(matcher.matches(".xx"));
        Assertions.assertFalse(matcher.matches(".appspot.com"));
    }

    @Test
    void testMatchUnicode() {
        Assertions.assertTrue(matcher.matches(".h\u00E5.no")); // \u00E5 is <aring>
        Assertions.assertTrue(matcher.matches(".xn--h-2fa.no"));
        Assertions.assertTrue(matcher.matches(".h\u00E5.no"));
        Assertions.assertTrue(matcher.matches(".xn--h-2fa.no"));
    }

}
