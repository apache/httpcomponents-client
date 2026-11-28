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

package org.apache.http.impl.auth;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.nio.charset.Charset;

import org.apache.http.Consts;
import org.apache.http.Header;
import org.apache.http.HttpRequest;
import org.apache.http.auth.AUTH;
import org.apache.http.auth.AuthenticationException;
import org.apache.http.auth.Credentials;
import org.apache.http.auth.MalformedChallengeException;
import org.apache.http.message.BasicHeader;
import org.apache.http.message.BufferedHeader;
import org.apache.http.util.CharArrayBuffer;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class TestRFC2617Scheme {

    static class TestAuthScheme extends RFC2617Scheme {

        private static final long serialVersionUID = 1L;

        public TestAuthScheme() {
            super();
        }

        public TestAuthScheme(final Charset charset) {
            super(charset);
        }

        @Override
        public Header authenticate(
                final Credentials credentials,
                final HttpRequest request) throws AuthenticationException {
            return null;
        }

        @Override
        public String getSchemeName() {
            return "test";
        }

        @Override
        public boolean isComplete() {
            return false;
        }

        @Override
        public boolean isConnectionBased() {
            return false;
        }

    }

    @Test
    void testProcessChallenge() throws Exception {
        final TestAuthScheme authscheme = new TestAuthScheme();
        final Header header = new BasicHeader(
                AUTH.WWW_AUTH,
                "Test realm=\"realm1\", test, test1 =  stuff, test2 =  \"stuff, stuff\", test3=\"crap");

        authscheme.processChallenge(header);

        Assertions.assertEquals("test", authscheme.getSchemeName());
        Assertions.assertEquals("TEST", authscheme.toString());
        Assertions.assertEquals("realm1", authscheme.getParameter("realm"));
        Assertions.assertEquals(null, authscheme.getParameter("test"));
        Assertions.assertEquals("stuff", authscheme.getParameter("test1"));
        Assertions.assertEquals("stuff, stuff", authscheme.getParameter("test2"));
        Assertions.assertEquals("crap", authscheme.getParameter("test3"));
        Assertions.assertEquals(null, authscheme.getParameter(null));
    }

    @Test
    void testProcessChallengeWithLotsOfBlanks() throws Exception {
        final TestAuthScheme authscheme = new TestAuthScheme();
        final CharArrayBuffer buffer = new CharArrayBuffer(32);
        buffer.append(" WWW-Authenticate:    Test       realm=\"realm1\"");
        final Header header = new BufferedHeader(buffer);


        authscheme.processChallenge(header);

        Assertions.assertEquals("test", authscheme.getSchemeName());
        Assertions.assertEquals("realm1", authscheme.getParameter("realm"));
    }

    @Test
    void testNullHeader() throws Exception {
        final TestAuthScheme authscheme = new TestAuthScheme();
        try {
            authscheme.processChallenge(null);
            Assertions.fail("IllegalArgumentException should have been thrown");
        } catch (final IllegalArgumentException expected) {
        }
    }

    @Test
    void testInvalidHeader() throws Exception {
        Assertions.assertThrows(MalformedChallengeException.class, () -> {
            final TestAuthScheme authscheme = new TestAuthScheme();
            final Header header = new BasicHeader("whatever", "Test realm=\"realm1\"");
            authscheme.processChallenge(header);
        });
    }

    @Test
    void testInvalidSchemeName() throws Exception {
        Assertions.assertThrows(MalformedChallengeException.class, () -> {
            final TestAuthScheme authscheme = new TestAuthScheme();
            final Header header = new BasicHeader(AUTH.WWW_AUTH, "Not-a-Test realm=\"realm1\"");
            authscheme.processChallenge(header);
        });
    }

    @Test
    void testInvalidHeaderValue() throws Exception {
        Assertions.assertThrows(MalformedChallengeException.class, () -> {
            final TestAuthScheme authscheme = new TestAuthScheme();
            final Header header = new BasicHeader("whatever", "whatever");
            authscheme.processChallenge(header);
        });
    }

    @Test
    void testSerialization() throws Exception {
        final Header challenge = new BasicHeader(AUTH.WWW_AUTH, "test realm=\"test\", blah=blah, yada=\"yada yada\"");

        final TestAuthScheme testScheme = new TestAuthScheme(Consts.ISO_8859_1);
        testScheme.processChallenge(challenge);

        final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        final ObjectOutputStream out = new ObjectOutputStream(buffer);
        out.writeObject(testScheme);
        out.flush();
        final byte[] raw = buffer.toByteArray();
        final ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(raw));
        final TestAuthScheme authScheme = (TestAuthScheme) in.readObject();

        Assertions.assertEquals(Consts.ISO_8859_1, authScheme.getCredentialsCharset());
        Assertions.assertEquals("test", authScheme.getParameter("realm"));
        Assertions.assertEquals("blah", authScheme.getParameter("blah"));
        Assertions.assertEquals("yada yada", authScheme.getParameter("yada"));
    }

}

