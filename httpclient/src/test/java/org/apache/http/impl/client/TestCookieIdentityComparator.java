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
package org.apache.http.impl.client;

import org.apache.http.cookie.CookieIdentityComparator;
import org.apache.http.impl.cookie.BasicClientCookie;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * Simple tests for {@link CookieIdentityComparator}.
 */
class TestCookieIdentityComparator {

    @Test
    void testCookieIdentityComparasionByName() {
        final CookieIdentityComparator comparator = new CookieIdentityComparator();
        final BasicClientCookie c1 = new BasicClientCookie("name", "value1");
        final BasicClientCookie c2 = new BasicClientCookie("name", "value2");
        Assertions.assertTrue(comparator.compare(c1, c2) == 0);

        final BasicClientCookie c3 = new BasicClientCookie("name1", "value");
        final BasicClientCookie c4 = new BasicClientCookie("name2", "value");
        Assertions.assertFalse(comparator.compare(c3, c4) == 0);
    }

    @Test
    void testCookieIdentityComparasionByNameAndDomain() {
        final CookieIdentityComparator comparator = new CookieIdentityComparator();
        final BasicClientCookie c1 = new BasicClientCookie("name", "value1");
        c1.setDomain("www.domain.com");
        final BasicClientCookie c2 = new BasicClientCookie("name", "value2");
        c2.setDomain("www.domain.com");
        Assertions.assertTrue(comparator.compare(c1, c2) == 0);

        final BasicClientCookie c3 = new BasicClientCookie("name", "value1");
        c3.setDomain("www.domain.com");
        final BasicClientCookie c4 = new BasicClientCookie("name", "value2");
        c4.setDomain("domain.com");
        Assertions.assertFalse(comparator.compare(c3, c4) == 0);
    }

    @Test
    void testCookieIdentityComparasionByNameAndNullDomain() {
        final CookieIdentityComparator comparator = new CookieIdentityComparator();
        final BasicClientCookie c1 = new BasicClientCookie("name", "value1");
        c1.setDomain(null);
        final BasicClientCookie c2 = new BasicClientCookie("name", "value2");
        c2.setDomain(null);
        Assertions.assertTrue(comparator.compare(c1, c2) == 0);

        final BasicClientCookie c3 = new BasicClientCookie("name", "value1");
        c3.setDomain("www.domain.com");
        final BasicClientCookie c4 = new BasicClientCookie("name", "value2");
        c4.setDomain(null);
        Assertions.assertFalse(comparator.compare(c3, c4) == 0);
    }

    @Test
    void testCookieIdentityComparasionByNameAndLocalHost() {
        final CookieIdentityComparator comparator = new CookieIdentityComparator();
        final BasicClientCookie c1 = new BasicClientCookie("name", "value1");
        c1.setDomain("localhost");
        final BasicClientCookie c2 = new BasicClientCookie("name", "value2");
        c2.setDomain("localhost");
        Assertions.assertTrue(comparator.compare(c1, c2) == 0);

        final BasicClientCookie c3 = new BasicClientCookie("name", "value1");
        c3.setDomain("localhost.local");
        final BasicClientCookie c4 = new BasicClientCookie("name", "value2");
        c4.setDomain("localhost");
        Assertions.assertTrue(comparator.compare(c3, c4) == 0);
    }

    @Test
    void testCookieIdentityComparasionByNameDomainAndPath() {
        final CookieIdentityComparator comparator = new CookieIdentityComparator();
        final BasicClientCookie c1 = new BasicClientCookie("name", "value1");
        c1.setDomain("www.domain.com");
        c1.setPath("/whatever");
        final BasicClientCookie c2 = new BasicClientCookie("name", "value2");
        c2.setDomain("www.domain.com");
        c2.setPath("/whatever");
        Assertions.assertTrue(comparator.compare(c1, c2) == 0);

        final BasicClientCookie c3 = new BasicClientCookie("name", "value1");
        c3.setDomain("www.domain.com");
        c3.setPath("/whatever");
        final BasicClientCookie c4 = new BasicClientCookie("name", "value2");
        c4.setDomain("domain.com");
        c4.setPath("/whatever-not");
        Assertions.assertFalse(comparator.compare(c3, c4) == 0);
    }

    @Test
    void testCookieIdentityComparasionByNameDomainAndNullPath() {
        final CookieIdentityComparator comparator = new CookieIdentityComparator();
        final BasicClientCookie c1 = new BasicClientCookie("name", "value1");
        c1.setDomain("www.domain.com");
        c1.setPath("/");
        final BasicClientCookie c2 = new BasicClientCookie("name", "value2");
        c2.setDomain("www.domain.com");
        c2.setPath(null);
        Assertions.assertTrue(comparator.compare(c1, c2) == 0);

        final BasicClientCookie c3 = new BasicClientCookie("name", "value1");
        c3.setDomain("www.domain.com");
        c3.setPath("/whatever");
        final BasicClientCookie c4 = new BasicClientCookie("name", "value2");
        c4.setDomain("domain.com");
        c4.setPath(null);
        Assertions.assertFalse(comparator.compare(c3, c4) == 0);
    }

}
