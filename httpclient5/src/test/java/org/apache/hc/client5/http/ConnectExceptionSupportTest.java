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

package org.apache.hc.client5.http;

import java.io.IOException;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.security.cert.CertificateException;

import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLPeerUnverifiedException;

import org.apache.hc.core5.http.HttpHost;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for exceptions.
 * Trivial, but it looks better in the Clover reports.
 */
class ConnectExceptionSupportTest {

    @Test
    void testConnectTimeoutExceptionFromNullMessageAndHost() {
        final ConnectTimeoutException ctx = ConnectExceptionSupport.createConnectTimeoutException(null, null);
        Assertions.assertEquals("Connect to remote endpoint timed out", ctx.getMessage());
    }

    @Test
    void testConnectTimeoutExceptionFromCause() {
        final IOException cause = new IOException("something awful");
        final ConnectTimeoutException ctx = ConnectExceptionSupport.createConnectTimeoutException(cause, null);
        Assertions.assertEquals("Connect to remote endpoint failed: something awful", ctx.getMessage());
    }

    @Test
    void testConnectTimeoutExceptionFromCauseAndHost() {
        final HttpHost target = new HttpHost("localhost");
        final IOException cause = new IOException();
        final ConnectTimeoutException ctx = ConnectExceptionSupport.createConnectTimeoutException(cause, target);
        Assertions.assertEquals("Connect to http://localhost timed out", ctx.getMessage());
    }

    @Test
    void testConnectTimeoutExceptionFromCauseHostAndRemoteAddress() throws Exception {
        final HttpHost target = new HttpHost("localhost");
        final InetAddress remoteAddress = InetAddress.getByAddress(new byte[] {1,2,3,4});
        final IOException cause = new IOException();
        final ConnectTimeoutException ctx = ConnectExceptionSupport.createConnectTimeoutException(cause, target, remoteAddress);
        Assertions.assertEquals("Connect to http://localhost [/1.2.3.4] timed out", ctx.getMessage());
    }

    @Test
    void testHttpHostConnectExceptionFromNullCause() {
        final HttpHostConnectException ctx = ConnectExceptionSupport.createHttpHostConnectException(null, null,
                (InetAddress [])null);
        Assertions.assertEquals("Connect to remote endpoint refused", ctx.getMessage());
    }

    @Test
    void testHttpHostConnectExceptionFromCause() {
        final IOException cause = new IOException("something awful");
        final HttpHostConnectException ctx = ConnectExceptionSupport.createHttpHostConnectException(cause, null);
        Assertions.assertEquals("Connect to remote endpoint failed: something awful", ctx.getMessage());
    }

    @Test
    void testHttpHostConnectExceptionFromCauseAndHost() {
        final HttpHost target = new HttpHost("localhost");
        final IOException cause = new IOException();
        final HttpHostConnectException ctx = ConnectExceptionSupport.createHttpHostConnectException(cause, target);
        Assertions.assertEquals("Connect to http://localhost refused", ctx.getMessage());
    }

    @Test
    void testHttpHostConnectExceptionFromCauseHostAndRemoteAddress() throws Exception {
        final HttpHost target = new HttpHost("localhost");
        final InetAddress remoteAddress1 = InetAddress.getByAddress(new byte[] {1,2,3,4});
        final InetAddress remoteAddress2 = InetAddress.getByAddress(new byte[] {5,6,7,8});
        final IOException cause = new IOException();
        final HttpHostConnectException ctx = ConnectExceptionSupport.createHttpHostConnectException(cause, target,
                remoteAddress1, remoteAddress2);
        Assertions.assertEquals("Connect to http://localhost [/1.2.3.4, /5.6.7.8] refused", ctx.getMessage());
    }

    @Test
    void testIsPeerCertificateFailure() {
        final SSLHandshakeException untrusted = new SSLHandshakeException("PKIX path building failed");
        untrusted.initCause(new CertificateException("unable to find valid certification path"));
        Assertions.assertTrue(ConnectExceptionSupport.isPeerCertificateFailure(untrusted));
        Assertions.assertTrue(ConnectExceptionSupport.isPeerCertificateFailure(
                new IOException(new IOException(new SSLPeerUnverifiedException("Certificate doesn't match")))));
        Assertions.assertTrue(ConnectExceptionSupport.isPeerCertificateFailure(
                new SSLPeerUnverifiedException("Certificate doesn't match")));
    }

    @Test
    void testIsNotPeerCertificateFailure() {
        Assertions.assertFalse(ConnectExceptionSupport.isPeerCertificateFailure(null));
        Assertions.assertFalse(ConnectExceptionSupport.isPeerCertificateFailure(
                new SSLHandshakeException("Remote host terminated the handshake")));
        Assertions.assertFalse(ConnectExceptionSupport.isPeerCertificateFailure(
                new SocketTimeoutException("Read timed out")));
        // A cyclic cause chain must not loop forever.
        final IOException first = new IOException("first");
        final IOException second = new IOException("second", first);
        first.initCause(second);
        Assertions.assertFalse(ConnectExceptionSupport.isPeerCertificateFailure(first));
    }

}
