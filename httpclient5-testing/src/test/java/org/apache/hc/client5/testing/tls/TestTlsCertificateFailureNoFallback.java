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
package org.apache.hc.client5.testing.tls;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicInteger;

import org.apache.hc.client5.http.ConnectExceptionSupport;
import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.async.methods.SimpleHttpRequest;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.impl.async.CloseableHttpAsyncClient;
import org.apache.hc.client5.http.impl.async.HttpAsyncClientBuilder;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.client5.http.impl.nio.PoolingAsyncClientConnectionManagerBuilder;
import org.apache.hc.client5.http.ssl.DefaultClientTlsStrategy;
import org.apache.hc.client5.http.ssl.DefaultHostnameVerifier;
import org.apache.hc.client5.http.ssl.HostnameVerificationPolicy;
import org.apache.hc.client5.testing.SSLTestContexts;
import org.apache.hc.core5.http.HttpStatus;
import org.apache.hc.core5.http.impl.bootstrap.HttpServer;
import org.apache.hc.core5.http.impl.bootstrap.ServerBootstrap;
import org.apache.hc.core5.io.CloseMode;
import org.apache.hc.core5.ssl.SSLContexts;
import org.apache.hc.core5.util.TimeValue;
import org.apache.hc.core5.util.Timeout;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mockito;

/**
 * A TLS failure caused by the peer's certificate fails the same way on every resolved address,
 * so both the classic and the async client must report it at once, against a real TLS server,
 * instead of connecting to the remaining addresses. Covers an untrusted certificate, and a
 * certificate that does not match the host name, checked either by JSSE during the handshake
 * ({@link HostnameVerificationPolicy#BUILTIN}) or by the client afterwards
 * ({@link HostnameVerificationPolicy#CLIENT}).
 */
class TestTlsCertificateFailureNoFallback {

    private HttpServer tlsServer;
    private ServerSocket secondAddress;
    private final AtomicInteger secondAddressConnections = new AtomicInteger();

    @BeforeEach
    void setUp() throws Exception {
        // The server certificate is issued to "localhost"; the requests below ask for "somehost".
        tlsServer = ServerBootstrap.bootstrap()
                .setLocalAddress(InetAddress.getLoopbackAddress())
                .setSslContext(SSLTestContexts.createServerSSLContext())
                .register("*", (request, response, context) -> response.setCode(HttpStatus.SC_OK))
                .create();
        tlsServer.start();

        secondAddress = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
        final Thread acceptor = new Thread(() -> {
            while (!secondAddress.isClosed()) {
                try (Socket ignored = secondAddress.accept()) {
                    secondAddressConnections.incrementAndGet();
                } catch (final IOException ignore) {
                    // The listener was closed by the test.
                }
            }
        }, "second-address");
        acceptor.setDaemon(true);
        acceptor.start();
    }

    @AfterEach
    void tearDown() throws IOException {
        if (tlsServer != null) {
            tlsServer.close(CloseMode.IMMEDIATE);
        }
        if (secondAddress != null) {
            secondAddress.close();
        }
    }

    private DnsResolver dnsResolver() throws Exception {
        final List<InetSocketAddress> remoteAddresses = Arrays.asList(
                new InetSocketAddress(InetAddress.getLoopbackAddress(), tlsServer.getLocalPort()),
                new InetSocketAddress(InetAddress.getLoopbackAddress(), secondAddress.getLocalPort()));
        final DnsResolver dnsResolver = Mockito.mock(DnsResolver.class);
        Mockito.when(dnsResolver.resolve(Mockito.anyString(), Mockito.anyInt())).thenReturn(remoteAddresses);
        return dnsResolver;
    }

    private static DefaultClientTlsStrategy tlsStrategy(final String failure) throws Exception {
        if ("UNTRUSTED".equals(failure)) {
            // The default trust store does not contain the test CA.
            return new DefaultClientTlsStrategy(SSLContexts.createDefault(), HostnameVerificationPolicy.BUILTIN, null);
        }
        final HostnameVerificationPolicy policy = HostnameVerificationPolicy.valueOf(failure);
        return new DefaultClientTlsStrategy(SSLTestContexts.createClientSSLContext(), policy,
                policy == HostnameVerificationPolicy.CLIENT ? new DefaultHostnameVerifier() : null);
    }

    private static ConnectionConfig connectionConfig() {
        return ConnectionConfig.custom()
                .setConnectTimeout(Timeout.ofSeconds(5))
                .setSocketTimeout(Timeout.ofSeconds(5))
                .build();
    }

    private void assertNoFallback(final Throwable failure) {
        Assertions.assertTrue(ConnectExceptionSupport.isPeerCertificateFailure(failure),
                () -> "expected a certificate failure, got " + failure);
        Assertions.assertEquals(0, secondAddressConnections.get(), "the second address must not be tried");
    }

    @ParameterizedTest(name = "{0}, happyEyeballs={1}")
    @CsvSource({"UNTRUSTED,false", "UNTRUSTED,true", "BUILTIN,false", "BUILTIN,true", "CLIENT,false", "CLIENT,true"})
    void classicClientDoesNotTryNextAddress(final String failure, final boolean happyEyeballs) throws Exception {
        try (CloseableHttpClient client = HttpClientBuilder.create()
                .setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create()
                        .setDnsResolver(dnsResolver())
                        .setDefaultConnectionConfig(connectionConfig())
                        .setTlsSocketStrategy(tlsStrategy(failure))
                        .setHappyEyeballsEnabled(happyEyeballs)
                        // Long enough that racing never starts the second address before the
                        // first one has connected.
                        .setConnectionAttemptDelay(TimeValue.ofSeconds(2))
                        .build())
                .disableAutomaticRetries()
                .build()) {
            final IOException ex = Assertions.assertThrows(IOException.class, () ->
                    client.execute(new HttpGet("https://somehost/"), response -> null));
            assertNoFallback(ex);
        }
    }

    @ParameterizedTest(name = "{0}, happyEyeballs={1}")
    @CsvSource({"UNTRUSTED,false", "UNTRUSTED,true", "BUILTIN,false", "BUILTIN,true", "CLIENT,false", "CLIENT,true"})
    void asyncClientDoesNotTryNextAddress(final String failure, final boolean happyEyeballs) throws Exception {
        try (CloseableHttpAsyncClient client = HttpAsyncClientBuilder.create()
                .setConnectionManager(PoolingAsyncClientConnectionManagerBuilder.create()
                        .setDnsResolver(dnsResolver())
                        .setDefaultConnectionConfig(connectionConfig())
                        .setTlsStrategy(tlsStrategy(failure))
                        .setHappyEyeballsEnabled(happyEyeballs)
                        .setConnectionAttemptDelay(TimeValue.ofSeconds(2))
                        .build())
                .disableAutomaticRetries()
                .build()) {
            client.start();
            final ExecutionException ex = Assertions.assertThrows(ExecutionException.class, () ->
                    client.execute(SimpleHttpRequest.create("GET", "https://somehost/"), null).get());
            assertNoFallback(ex.getCause());
        }
    }

}
