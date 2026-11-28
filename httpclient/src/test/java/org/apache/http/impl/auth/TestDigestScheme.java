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
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;

import org.apache.http.Header;
import org.apache.http.HeaderElement;
import org.apache.http.HttpEntityEnclosingRequest;
import org.apache.http.HttpRequest;
import org.apache.http.auth.AUTH;
import org.apache.http.auth.AuthScheme;
import org.apache.http.auth.AuthenticationException;
import org.apache.http.auth.Credentials;
import org.apache.http.auth.MalformedChallengeException;
import org.apache.http.auth.UsernamePasswordCredentials;
import org.apache.http.entity.InputStreamEntity;
import org.apache.http.entity.StringEntity;
import org.apache.http.message.BasicHeader;
import org.apache.http.message.BasicHeaderValueParser;
import org.apache.http.message.BasicHttpEntityEnclosingRequest;
import org.apache.http.message.BasicHttpRequest;
import org.apache.http.protocol.BasicHttpContext;
import org.apache.http.protocol.HTTP;
import org.apache.http.protocol.HttpContext;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * Test Methods for DigestScheme Authentication.
 */
class TestDigestScheme {

    @Test
    void testDigestAuthenticationEmptyChallenge1() throws Exception {
        Assertions.assertThrows(MalformedChallengeException.class, () -> {
            final Header authChallenge = new BasicHeader(AUTH.WWW_AUTH, "Digest");
            final AuthScheme authscheme = new DigestScheme();
            authscheme.processChallenge(authChallenge);
        });
    }

    @Test
    void testDigestAuthenticationEmptyChallenge2() throws Exception {
        Assertions.assertThrows(MalformedChallengeException.class, () -> {
            final Header authChallenge = new BasicHeader(AUTH.WWW_AUTH, "Digest ");
            final AuthScheme authscheme = new DigestScheme();
            authscheme.processChallenge(authChallenge);
        });
    }

    @Test
    void testDigestAuthenticationWithDefaultCreds() throws Exception {
        final String challenge = "Digest realm=\"realm1\", nonce=\"f2a3f18799759d4f1a1c068b92b573cb\"";
        final Header authChallenge = new BasicHeader(AUTH.WWW_AUTH, challenge);
        final HttpRequest request = new BasicHttpRequest("Simple", "/");
        final Credentials cred = new UsernamePasswordCredentials("username","password");
        final DigestScheme authscheme = new DigestScheme();
        final HttpContext context = new BasicHttpContext();
        authscheme.processChallenge(authChallenge);
        final Header authResponse = authscheme.authenticate(cred, request, context);
        Assertions.assertTrue(authscheme.isComplete());
        Assertions.assertFalse(authscheme.isConnectionBased());

        final Map<String, String> table = parseAuthResponse(authResponse);
        Assertions.assertEquals("username", table.get("username"));
        Assertions.assertEquals("realm1", table.get("realm"));
        Assertions.assertEquals("/", table.get("uri"));
        Assertions.assertEquals("f2a3f18799759d4f1a1c068b92b573cb", table.get("nonce"));
        Assertions.assertEquals("e95a7ddf37c2eab009568b1ed134f89a", table.get("response"));
    }

    @Test
    void testDigestAuthentication() throws Exception {
        final String challenge = "Digest realm=\"realm1\", nonce=\"f2a3f18799759d4f1a1c068b92b573cb\"";
        final Header authChallenge = new BasicHeader(AUTH.WWW_AUTH, challenge);
        final HttpRequest request = new BasicHttpRequest("Simple", "/");
        final Credentials cred = new UsernamePasswordCredentials("username","password");
        final DigestScheme authscheme = new DigestScheme();
        final HttpContext context = new BasicHttpContext();
        authscheme.processChallenge(authChallenge);
        final Header authResponse = authscheme.authenticate(cred, request, context);

        final Map<String, String> table = parseAuthResponse(authResponse);
        Assertions.assertEquals("username", table.get("username"));
        Assertions.assertEquals("realm1", table.get("realm"));
        Assertions.assertEquals("/", table.get("uri"));
        Assertions.assertEquals("f2a3f18799759d4f1a1c068b92b573cb", table.get("nonce"));
        Assertions.assertEquals("e95a7ddf37c2eab009568b1ed134f89a", table.get("response"));
    }

    @Test
    void testDigestAuthenticationInvalidInput() throws Exception {
        final String challenge = "Digest realm=\"realm1\", nonce=\"f2a3f18799759d4f1a1c068b92b573cb\"";
        final Header authChallenge = new BasicHeader(AUTH.WWW_AUTH, challenge);
        final HttpRequest request = new BasicHttpRequest("Simple", "/");
        final Credentials cred = new UsernamePasswordCredentials("username","password");
        final DigestScheme authscheme = new DigestScheme();
        final HttpContext context = new BasicHttpContext();
        authscheme.processChallenge(authChallenge);
        try {
            authscheme.authenticate(null, request, context);
            Assertions.fail("IllegalArgumentException should have been thrown");
        } catch (final IllegalArgumentException expected) {
        }
        try {
            authscheme.authenticate(cred, null, context);
            Assertions.fail("IllegalArgumentException should have been thrown");
        } catch (final IllegalArgumentException expected) {
        }
    }

    @Test
    void testDigestAuthenticationOverrideParameter() throws Exception {
        final String challenge = "Digest realm=\"realm1\", nonce=\"f2a3f18799759d4f1a1c068b92b573cb\"";
        final Header authChallenge = new BasicHeader(AUTH.WWW_AUTH, challenge);
        final HttpRequest request = new BasicHttpRequest("Simple", "/");
        final Credentials cred = new UsernamePasswordCredentials("username","password");
        final DigestScheme authscheme = new DigestScheme();
        final HttpContext context = new BasicHttpContext();
        authscheme.processChallenge(authChallenge);
        authscheme.overrideParamter("realm", "other realm");
        final Header authResponse = authscheme.authenticate(cred, request, context);

        final Map<String, String> table = parseAuthResponse(authResponse);
        Assertions.assertEquals("username", table.get("username"));
        Assertions.assertEquals("other realm", table.get("realm"));
        Assertions.assertEquals("/", table.get("uri"));
        Assertions.assertEquals("f2a3f18799759d4f1a1c068b92b573cb", table.get("nonce"));
        Assertions.assertEquals("3f211de10463cbd055ab4cd9c5158eac", table.get("response"));
    }

    @Test
    void testDigestAuthenticationWithSHA() throws Exception {
        final String challenge = "Digest realm=\"realm1\", " +
                "nonce=\"f2a3f18799759d4f1a1c068b92b573cb\", " +
                "algorithm=SHA";
        final Header authChallenge = new BasicHeader(AUTH.WWW_AUTH, challenge);
        final HttpRequest request = new BasicHttpRequest("Simple", "/");
        final Credentials cred = new UsernamePasswordCredentials("username","password");
        final HttpContext context = new BasicHttpContext();
        final DigestScheme authscheme = new DigestScheme();
        authscheme.processChallenge(authChallenge);
        final Header authResponse = authscheme.authenticate(cred, request, context);

        final Map<String, String> table = parseAuthResponse(authResponse);
        Assertions.assertEquals("username", table.get("username"));
        Assertions.assertEquals("realm1", table.get("realm"));
        Assertions.assertEquals("/", table.get("uri"));
        Assertions.assertEquals("f2a3f18799759d4f1a1c068b92b573cb", table.get("nonce"));
        Assertions.assertEquals("8769e82e4e28ecc040b969562b9050580c6d186d", table.get("response"));
    }

    @Test
    void testDigestAuthenticationWithQueryStringInDigestURI() throws Exception {
        final String challenge = "Digest realm=\"realm1\", nonce=\"f2a3f18799759d4f1a1c068b92b573cb\"";
        final Header authChallenge = new BasicHeader(AUTH.WWW_AUTH, challenge);
        final HttpRequest request = new BasicHttpRequest("Simple", "/?param=value");
        final Credentials cred = new UsernamePasswordCredentials("username","password");
        final HttpContext context = new BasicHttpContext();
        final DigestScheme authscheme = new DigestScheme();
        authscheme.processChallenge(authChallenge);
        final Header authResponse = authscheme.authenticate(cred, request, context);

        final Map<String, String> table = parseAuthResponse(authResponse);
        Assertions.assertEquals("username", table.get("username"));
        Assertions.assertEquals("realm1", table.get("realm"));
        Assertions.assertEquals("/?param=value", table.get("uri"));
        Assertions.assertEquals("f2a3f18799759d4f1a1c068b92b573cb", table.get("nonce"));
        Assertions.assertEquals("a847f58f5fef0bc087bcb9c3eb30e042", table.get("response"));
    }

    @Test
    void testDigestAuthenticationWithMultipleRealms() throws Exception {
        final String challenge1 = "Digest realm=\"realm1\", nonce=\"abcde\"";
        final String challenge2 = "Digest realm=\"realm2\", nonce=\"123546\"";
        final Credentials cred = new UsernamePasswordCredentials("username","password");
        final Credentials cred2 = new UsernamePasswordCredentials("uname2","password2");

        Header authChallenge = new BasicHeader(AUTH.WWW_AUTH, challenge1);
        final HttpRequest request = new BasicHttpRequest("Simple", "/");
        final HttpContext context = new BasicHttpContext();
        final DigestScheme authscheme = new DigestScheme();
        authscheme.processChallenge(authChallenge);
        Header authResponse = authscheme.authenticate(cred, request, context);

        Map<String, String> table = parseAuthResponse(authResponse);
        Assertions.assertEquals("username", table.get("username"));
        Assertions.assertEquals("realm1", table.get("realm"));
        Assertions.assertEquals("/", table.get("uri"));
        Assertions.assertEquals("abcde", table.get("nonce"));
        Assertions.assertEquals("786f500303eac1478f3c2865e676ed68", table.get("response"));

        authChallenge = new BasicHeader(AUTH.WWW_AUTH, challenge2);
        final DigestScheme authscheme2 = new DigestScheme();
        authscheme2.processChallenge(authChallenge);
        authResponse = authscheme2.authenticate(cred2, request, context);

        table = parseAuthResponse(authResponse);
        Assertions.assertEquals("uname2", table.get("username"));
        Assertions.assertEquals("realm2", table.get("realm"));
        Assertions.assertEquals("/", table.get("uri"));
        Assertions.assertEquals("123546", table.get("nonce"));
        Assertions.assertEquals("0283edd9ef06a38b378b3b74661391e9", table.get("response"));
    }

    @Test
    void testDigestAuthenticationNoRealm() throws Exception {
        Assertions.assertThrows(AuthenticationException.class, () -> {
            final String challenge = "Digest no-realm=\"realm1\", nonce=\"f2a3f18799759d4f1a1c068b92b573cb\"";
            final Header authChallenge = new BasicHeader(AUTH.WWW_AUTH, challenge);
            final HttpContext context = new BasicHttpContext();
            final DigestScheme authscheme = new DigestScheme();
            authscheme.processChallenge(authChallenge);

            final Credentials cred = new UsernamePasswordCredentials("username","password");
            final HttpRequest request = new BasicHttpRequest("Simple", "/");
            authscheme.authenticate(cred, request, context);
        });
    }

    @Test
    void testDigestAuthenticationNoNonce() throws Exception {
        Assertions.assertThrows(AuthenticationException.class, () -> {
            final String challenge = "Digest realm=\"realm1\", no-nonce=\"f2a3f18799759d4f1a1c068b92b573cb\"";
            final Header authChallenge = new BasicHeader(AUTH.WWW_AUTH, challenge);
            final HttpContext context = new BasicHttpContext();
            final DigestScheme authscheme = new DigestScheme();
            authscheme.processChallenge(authChallenge);

            final Credentials cred = new UsernamePasswordCredentials("username","password");
            final HttpRequest request = new BasicHttpRequest("Simple", "/");
            authscheme.authenticate(cred, request, context);
        });
    }

    /**
     * Test digest authentication using the MD5-sess algorithm.
     */
    @Test
    void testDigestAuthenticationMD5Sess() throws Exception {
        // Example using Digest auth with MD5-sess

        final String realm = "realm";
        final String username = "username";
        final String password = "password";
        final String nonce = "e273f1776275974f1a120d8b92c5b3cb";

        final String challenge = "Digest realm=\"" + realm + "\", "
            + "nonce=\"" + nonce + "\", "
            + "opaque=\"SomeString\", "
            + "stale=false, "
            + "algorithm=MD5-sess, "
            + "qop=\"auth,auth-int\""; // we pass both but expect auth to be used

        final Header authChallenge = new BasicHeader(AUTH.WWW_AUTH, challenge);

        final Credentials cred = new UsernamePasswordCredentials(username, password);
        final HttpRequest request = new BasicHttpRequest("Simple", "/");
        final HttpContext context = new BasicHttpContext();

        final DigestScheme authscheme = new DigestScheme();
        authscheme.processChallenge(authChallenge);
        final Header authResponse = authscheme.authenticate(cred, request, context);
        final String response = authResponse.getValue();

        Assertions.assertTrue(response.indexOf("nc=00000001") > 0); // test for quotes
        Assertions.assertTrue(response.indexOf("qop=auth") > 0); // test for quotes

        final Map<String, String> table = parseAuthResponse(authResponse);
        Assertions.assertEquals(username, table.get("username"));
        Assertions.assertEquals(realm, table.get("realm"));
        Assertions.assertEquals("MD5-sess", table.get("algorithm"));
        Assertions.assertEquals("/", table.get("uri"));
        Assertions.assertEquals(nonce, table.get("nonce"));
        Assertions.assertEquals(1, Integer.parseInt(table.get("nc"),16));
        Assertions.assertTrue(null != table.get("cnonce"));
        Assertions.assertEquals("SomeString", table.get("opaque"));
        Assertions.assertEquals("auth", table.get("qop"));
        //@TODO: add better check
        Assertions.assertTrue(null != table.get("response"));
    }

    /**
     * Test digest authentication using the MD5-sess algorithm.
     */
    @Test
    void testDigestAuthenticationMD5SessNoQop() throws Exception {
        // Example using Digest auth with MD5-sess

        final String realm = "realm";
        final String username = "username";
        final String password = "password";
        final String nonce = "e273f1776275974f1a120d8b92c5b3cb";

        final String challenge = "Digest realm=\"" + realm + "\", "
            + "nonce=\"" + nonce + "\", "
            + "opaque=\"SomeString\", "
            + "stale=false, "
            + "algorithm=MD5-sess";

        final Header authChallenge = new BasicHeader(AUTH.WWW_AUTH, challenge);

        final Credentials cred = new UsernamePasswordCredentials(username, password);

        final HttpRequest request = new BasicHttpRequest("Simple", "/");
        final HttpContext context = new BasicHttpContext();

        final DigestScheme authscheme = new DigestScheme();
        authscheme.processChallenge(authChallenge);
        final Header authResponse = authscheme.authenticate(cred, request, context);

        final Map<String, String> table = parseAuthResponse(authResponse);
        Assertions.assertEquals(username, table.get("username"));
        Assertions.assertEquals(realm, table.get("realm"));
        Assertions.assertEquals("MD5-sess", table.get("algorithm"));
        Assertions.assertEquals("/", table.get("uri"));
        Assertions.assertEquals(nonce, table.get("nonce"));
        Assertions.assertTrue(null == table.get("nc"));
        Assertions.assertEquals("SomeString", table.get("opaque"));
        Assertions.assertTrue(null == table.get("qop"));
        //@TODO: add better check
        Assertions.assertTrue(null != table.get("response"));
    }

    /**
     * Test digest authentication with unknown qop value
     */
    @Test
    void testDigestAuthenticationMD5SessUnknownQop() throws Exception {
        Assertions.assertThrows(AuthenticationException.class, () -> {
            // Example using Digest auth with MD5-sess

            final String realm = "realm";
            final String username = "username";
            final String password = "password";
            final String nonce = "e273f1776275974f1a120d8b92c5b3cb";

            final String challenge = "Digest realm=\"" + realm + "\", "
                + "nonce=\"" + nonce + "\", "
                + "opaque=\"SomeString\", "
                + "stale=false, "
                + "algorithm=MD5-sess, "
                + "qop=\"stuff\"";

            final Header authChallenge = new BasicHeader(AUTH.WWW_AUTH, challenge);

            final DigestScheme authscheme = new DigestScheme();
            authscheme.processChallenge(authChallenge);

            final Credentials cred = new UsernamePasswordCredentials(username, password);
            final HttpRequest request = new BasicHttpRequest("Simple", "/");
            final HttpContext context = new BasicHttpContext();
            authscheme.authenticate(cred, request, context);
        });
    }

    /**
     * Test digest authentication with unknown qop value
     */
    @Test
    void testDigestAuthenticationUnknownAlgo() throws Exception {
        Assertions.assertThrows(AuthenticationException.class, () -> {
            // Example using Digest auth with MD5-sess

            final String realm = "realm";
            final String username = "username";
            final String password = "password";
            final String nonce = "e273f1776275974f1a120d8b92c5b3cb";

            final String challenge = "Digest realm=\"" + realm + "\", "
                + "nonce=\"" + nonce + "\", "
                + "opaque=\"SomeString\", "
                + "stale=false, "
                + "algorithm=stuff, "
                + "qop=\"auth\"";

            final Header authChallenge = new BasicHeader(AUTH.WWW_AUTH, challenge);

            final DigestScheme authscheme = new DigestScheme();
            authscheme.processChallenge(authChallenge);

            final Credentials cred = new UsernamePasswordCredentials(username, password);
            final HttpRequest request = new BasicHttpRequest("Simple", "/");
            final HttpContext context = new BasicHttpContext();
            authscheme.authenticate(cred, request, context);
        });
    }

    @Test
    void testDigestAuthenticationWithStaleNonce() throws Exception {
        final String challenge = "Digest realm=\"realm1\", " +
                "nonce=\"f2a3f18799759d4f1a1c068b92b573cb\", stale=\"true\"";
        final Header authChallenge = new BasicHeader(AUTH.WWW_AUTH, challenge);
        final AuthScheme authscheme = new DigestScheme();
        authscheme.processChallenge(authChallenge);

        Assertions.assertFalse(authscheme.isComplete());
    }

    private static Map<String, String> parseAuthResponse(final Header authResponse) {
        final String s = authResponse.getValue();
        if (!s.startsWith("Digest ")) {
            return null;
        }
        final HeaderElement[] elements = BasicHeaderValueParser.parseElements(s.substring(7), null);
        final Map<String, String> map = new HashMap<String, String>(elements.length);
        for (final HeaderElement element : elements) {
            map.put(element.getName(), element.getValue());
        }
        return map;
    }

    @Test
    void testDigestNouceCount() throws Exception {
        final String challenge1 = "Digest realm=\"realm1\", nonce=\"f2a3f18799759d4f1a1c068b92b573cb\", qop=auth";
        final Header authChallenge1 = new BasicHeader(AUTH.WWW_AUTH, challenge1);
        final HttpRequest request = new BasicHttpRequest("GET", "/");
        final Credentials cred = new UsernamePasswordCredentials("username","password");
        final HttpContext context = new BasicHttpContext();
        final DigestScheme authscheme = new DigestScheme();
        authscheme.processChallenge(authChallenge1);
        final Header authResponse1 = authscheme.authenticate(cred, request, context);
        final Map<String, String> table1 = parseAuthResponse(authResponse1);
        Assertions.assertEquals("00000001", table1.get("nc"));
        final Header authResponse2 = authscheme.authenticate(cred, request, context);
        final Map<String, String> table2 = parseAuthResponse(authResponse2);
        Assertions.assertEquals("00000002", table2.get("nc"));
        final String challenge2 = "Digest realm=\"realm1\", nonce=\"f2a3f18799759d4f1a1c068b92b573cb\", qop=auth";
        final Header authChallenge2 = new BasicHeader(AUTH.WWW_AUTH, challenge2);
        authscheme.processChallenge(authChallenge2);
        final Header authResponse3 = authscheme.authenticate(cred, request, context);
        final Map<String, String> table3 = parseAuthResponse(authResponse3);
        Assertions.assertEquals("00000003", table3.get("nc"));
        final String challenge3 = "Digest realm=\"realm1\", nonce=\"e273f1776275974f1a120d8b92c5b3cb\", qop=auth";
        final Header authChallenge3 = new BasicHeader(AUTH.WWW_AUTH, challenge3);
        authscheme.processChallenge(authChallenge3);
        final Header authResponse4 = authscheme.authenticate(cred, request, context);
        final Map<String, String> table4 = parseAuthResponse(authResponse4);
        Assertions.assertEquals("00000001", table4.get("nc"));
    }

    @Test
    void testDigestMD5SessA1AndCnonceConsistency() throws Exception {
        final String challenge1 = "Digest qop=\"auth\", algorithm=MD5-sess, nonce=\"1234567890abcdef\", " +
                "charset=utf-8, realm=\"subnet.domain.com\"";
        final Header authChallenge1 = new BasicHeader(AUTH.WWW_AUTH, challenge1);
        final HttpRequest request = new BasicHttpRequest("GET", "/");
        final Credentials cred = new UsernamePasswordCredentials("username","password");
        final HttpContext context = new BasicHttpContext();
        final DigestScheme authscheme = new DigestScheme();
        authscheme.processChallenge(authChallenge1);
        final Header authResponse1 = authscheme.authenticate(cred, request, context);
        final Map<String, String> table1 = parseAuthResponse(authResponse1);
        Assertions.assertEquals("00000001", table1.get("nc"));
        final String cnonce1 = authscheme.getCnonce();
        final String sessionKey1 = authscheme.getA1();

        final Header authResponse2 = authscheme.authenticate(cred, request, context);
        final Map<String, String> table2 = parseAuthResponse(authResponse2);
        Assertions.assertEquals("00000002", table2.get("nc"));
        final String cnonce2 = authscheme.getCnonce();
        final String sessionKey2 = authscheme.getA1();

        Assertions.assertEquals(cnonce1, cnonce2);
        Assertions.assertEquals(sessionKey1, sessionKey2);

        final String challenge2 = "Digest qop=\"auth\", algorithm=MD5-sess, nonce=\"1234567890abcdef\", " +
            "charset=utf-8, realm=\"subnet.domain.com\"";
        final Header authChallenge2 = new BasicHeader(AUTH.WWW_AUTH, challenge2);
        authscheme.processChallenge(authChallenge2);
        final Header authResponse3 = authscheme.authenticate(cred, request, context);
        final Map<String, String> table3 = parseAuthResponse(authResponse3);
        Assertions.assertEquals("00000003", table3.get("nc"));

        final String cnonce3 = authscheme.getCnonce();
        final String sessionKey3 = authscheme.getA1();

        Assertions.assertEquals(cnonce1, cnonce3);
        Assertions.assertEquals(sessionKey1, sessionKey3);

        final String challenge3 = "Digest qop=\"auth\", algorithm=MD5-sess, nonce=\"fedcba0987654321\", " +
            "charset=utf-8, realm=\"subnet.domain.com\"";
        final Header authChallenge3 = new BasicHeader(AUTH.WWW_AUTH, challenge3);
        authscheme.processChallenge(authChallenge3);
        final Header authResponse4 = authscheme.authenticate(cred, request, context);
        final Map<String, String> table4 = parseAuthResponse(authResponse4);
        Assertions.assertEquals("00000001", table4.get("nc"));

        final String cnonce4 = authscheme.getCnonce();
        final String sessionKey4 = authscheme.getA1();

        Assertions.assertFalse(cnonce1.equals(cnonce4));
        Assertions.assertFalse(sessionKey1.equals(sessionKey4));
    }

    @Test
    void testHttpEntityDigest() throws Exception {
        final HttpEntityDigester digester = new HttpEntityDigester(MessageDigest.getInstance("MD5"));
        Assertions.assertNull(digester.getDigest());
        digester.write('a');
        digester.write('b');
        digester.write('c');
        digester.write(0xe4);
        digester.write(0xf6);
        digester.write(0xfc);
        digester.write(new byte[] { 'a', 'b', 'c'});
        Assertions.assertNull(digester.getDigest());
        digester.close();
        Assertions.assertEquals("acd2b59cd01c7737d8069015584c6cac", DigestScheme.encode(digester.getDigest()));
        try {
            digester.write('a');
            Assertions.fail("IOException should have been thrown");
        } catch (final IOException expected) {
        }
        try {
            digester.write(new byte[] { 'a', 'b', 'c'});
            Assertions.fail("IOException should have been thrown");
        } catch (final IOException expected) {
        }
    }

    @Test
    void testDigestAuthenticationQopAuthInt() throws Exception {
        final String challenge = "Digest realm=\"realm1\", nonce=\"f2a3f18799759d4f1a1c068b92b573cb\", " +
                "qop=\"auth,auth-int\"";
        final Header authChallenge = new BasicHeader(AUTH.WWW_AUTH, challenge);
        final HttpEntityEnclosingRequest request = new BasicHttpEntityEnclosingRequest("Post", "/");
        request.setEntity(new StringEntity("abc\u00e4\u00f6\u00fcabc", HTTP.DEF_CONTENT_CHARSET));
        final Credentials cred = new UsernamePasswordCredentials("username","password");
        final DigestScheme authscheme = new DigestScheme();
        final HttpContext context = new BasicHttpContext();
        authscheme.processChallenge(authChallenge);
        final Header authResponse = authscheme.authenticate(cred, request, context);

        Assertions.assertEquals("Post:/:acd2b59cd01c7737d8069015584c6cac", authscheme.getA2());

        final Map<String, String> table = parseAuthResponse(authResponse);
        Assertions.assertEquals("username", table.get("username"));
        Assertions.assertEquals("realm1", table.get("realm"));
        Assertions.assertEquals("/", table.get("uri"));
        Assertions.assertEquals("auth-int", table.get("qop"));
        Assertions.assertEquals("f2a3f18799759d4f1a1c068b92b573cb", table.get("nonce"));
    }

    @Test
    void testDigestAuthenticationQopAuthIntNullEntity() throws Exception {
        final String challenge = "Digest realm=\"realm1\", nonce=\"f2a3f18799759d4f1a1c068b92b573cb\", " +
                "qop=\"auth,auth-int\"";
        final Header authChallenge = new BasicHeader(AUTH.WWW_AUTH, challenge);
        final HttpRequest request = new BasicHttpEntityEnclosingRequest("Post", "/");
        final Credentials cred = new UsernamePasswordCredentials("username","password");
        final DigestScheme authscheme = new DigestScheme();
        final HttpContext context = new BasicHttpContext();
        authscheme.processChallenge(authChallenge);
        final Header authResponse = authscheme.authenticate(cred, request, context);

        Assertions.assertEquals("Post:/:d41d8cd98f00b204e9800998ecf8427e", authscheme.getA2());

        final Map<String, String> table = parseAuthResponse(authResponse);
        Assertions.assertEquals("username", table.get("username"));
        Assertions.assertEquals("realm1", table.get("realm"));
        Assertions.assertEquals("/", table.get("uri"));
        Assertions.assertEquals("auth-int", table.get("qop"));
        Assertions.assertEquals("f2a3f18799759d4f1a1c068b92b573cb", table.get("nonce"));
    }

    @Test
    void testDigestAuthenticationQopAuthOrAuthIntNonRepeatableEntity() throws Exception {
        final String challenge = "Digest realm=\"realm1\", nonce=\"f2a3f18799759d4f1a1c068b92b573cb\", " +
                "qop=\"auth,auth-int\"";
        final Header authChallenge = new BasicHeader(AUTH.WWW_AUTH, challenge);
        final HttpEntityEnclosingRequest request = new BasicHttpEntityEnclosingRequest("Post", "/");
        request.setEntity(new InputStreamEntity(new ByteArrayInputStream(new byte[] {'a'}), -1));
        final Credentials cred = new UsernamePasswordCredentials("username","password");
        final DigestScheme authscheme = new DigestScheme();
        final HttpContext context = new BasicHttpContext();
        authscheme.processChallenge(authChallenge);
        final Header authResponse = authscheme.authenticate(cred, request, context);

        Assertions.assertEquals("Post:/", authscheme.getA2());

        final Map<String, String> table = parseAuthResponse(authResponse);
        Assertions.assertEquals("username", table.get("username"));
        Assertions.assertEquals("realm1", table.get("realm"));
        Assertions.assertEquals("/", table.get("uri"));
        Assertions.assertEquals("auth", table.get("qop"));
        Assertions.assertEquals("f2a3f18799759d4f1a1c068b92b573cb", table.get("nonce"));
    }

    @Test
    void testParameterCaseSensitivity() throws Exception {
        final String challenge = "Digest Realm=\"-\", " +
                "nonce=\"YjYuNGYyYmJhMzUuY2I5ZDhlZDE5M2ZlZDM 1Mjk3NGJkNTIyYjgyNTcwMjQ=\", " +
                "opaque=\"98700A3D9CE17065E2246B41035C6609\", qop=\"auth\"";
        final Header authChallenge = new BasicHeader(AUTH.PROXY_AUTH, challenge);
        final HttpRequest request = new BasicHttpRequest("GET", "/");
        final Credentials cred = new UsernamePasswordCredentials("username","password");
        final DigestScheme authscheme = new DigestScheme();
        final HttpContext context = new BasicHttpContext();
        authscheme.processChallenge(authChallenge);
        Assertions.assertEquals("-", authscheme.getRealm());

        authscheme.authenticate(cred, request, context);
    }

    @Test
    void testDigestAuthenticationQopIntOnlyNonRepeatableEntity() throws Exception {
        Assertions.assertThrows(AuthenticationException.class, () -> {
            final String challenge = "Digest realm=\"realm1\", nonce=\"f2a3f18799759d4f1a1c068b92b573cb\", " +
                    "qop=\"auth-int\"";
            final Header authChallenge = new BasicHeader(AUTH.WWW_AUTH, challenge);
            final HttpEntityEnclosingRequest request = new BasicHttpEntityEnclosingRequest("Post", "/");
            request.setEntity(new InputStreamEntity(new ByteArrayInputStream(new byte[] {'a'}), -1));
            final Credentials cred = new UsernamePasswordCredentials("username","password");
            final DigestScheme authscheme = new DigestScheme();
            final HttpContext context = new BasicHttpContext();
            authscheme.processChallenge(authChallenge);
            authscheme.authenticate(cred, request, context);
        });
    }

    @Test
    void testSerialization() throws Exception {
        final String challenge = "Digest realm=\"realm1\", nonce=\"f2a3f18799759d4f1a1c068b92b573cb\", " +
                "qop=\"auth,auth-int\"";
        final Header authChallenge = new BasicHeader(AUTH.WWW_AUTH, challenge);
        final DigestScheme digestScheme = new DigestScheme();
        digestScheme.processChallenge(authChallenge);

        final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        final ObjectOutputStream out = new ObjectOutputStream(buffer);
        out.writeObject(digestScheme);
        out.flush();
        final byte[] raw = buffer.toByteArray();
        final ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(raw));
        final DigestScheme authScheme = (DigestScheme) in.readObject();

        Assertions.assertEquals(digestScheme.getSchemeName(), authScheme.getSchemeName());
        Assertions.assertEquals(digestScheme.getRealm(), authScheme.getRealm());
        Assertions.assertEquals(digestScheme.isComplete(), authScheme.isComplete());
        Assertions.assertEquals(digestScheme.getA1(), authScheme.getA1());
        Assertions.assertEquals(digestScheme.getA2(), authScheme.getA2());
        Assertions.assertEquals(digestScheme.getCnonce(), authScheme.getCnonce());
    }

}
