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
package org.apache.hc.client5.http.impl.nio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.SSLHandshakeException;

import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.nio.ManagedAsyncClientConnection;
import org.apache.hc.core5.concurrent.FutureCallback;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.config.RegistryBuilder;
import org.apache.hc.core5.http.nio.ssl.TlsStrategy;
import org.apache.hc.core5.http.protocol.HttpContext;
import org.apache.hc.core5.io.CloseMode;
import org.apache.hc.core5.reactor.ConnectionInitiator;
import org.apache.hc.core5.reactor.IOSession;
import org.apache.hc.core5.reactor.ssl.TransportSecurityLayer;
import org.apache.hc.core5.util.TimeValue;
import org.apache.hc.core5.util.Timeout;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

class DefaultAsyncClientConnectionOperatorTest {

    @Test
    void testCancelDuringTlsHandshakeClosesSession() throws Exception {
        final TlsStrategy tlsStrategy = Mockito.mock(TlsStrategy.class);
        final DefaultAsyncClientConnectionOperator operator = new DefaultAsyncClientConnectionOperator(
                RegistryBuilder.<TlsStrategy>create().register("https", tlsStrategy).build(), null, null);

        final IOSession ioSession = Mockito.mock(IOSession.class);
        final ConnectionInitiator connectionInitiator = Mockito.mock(ConnectionInitiator.class);
        Mockito.when(connectionInitiator.connect(any(), any(), any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    final FutureCallback<IOSession> callback = invocation.getArgument(5);
                    callback.completed(ioSession);
                    return CompletableFuture.completedFuture(ioSession);
                });

        // The handshake never completes: the mocked strategy does not call back.
        final HttpHost target = new HttpHost("https", InetAddress.getLoopbackAddress(), "somehost", 443);
        final Future<ManagedAsyncClientConnection> future = operator.connect(
                connectionInitiator, target, null, null, Timeout.ofSeconds(30), null, null, null);
        Mockito.verify(tlsStrategy).upgrade(any(), any(), any(), any(), any());

        future.cancel(true);
        Mockito.verify(ioSession).close(CloseMode.IMMEDIATE);
    }

    @Test
    void testHookThrowingAfterSuccessDoesNotHangFuture() throws Exception {
        final TlsStrategy tlsStrategy = Mockito.mock(TlsStrategy.class);
        Mockito.doAnswer(invocation -> {
            final FutureCallback<TransportSecurityLayer> callback = invocation.getArgument(4);
            callback.completed(Mockito.mock(TransportSecurityLayer.class));
            return null;
        }).when(tlsStrategy).upgrade(any(), any(), any(), any(), any());

        final DefaultAsyncClientConnectionOperator operator = new DefaultAsyncClientConnectionOperator(
                RegistryBuilder.<TlsStrategy>create().register("https", tlsStrategy).build(), null, null) {
            @Override
            protected void onAfterTlsHandshake(final HttpContext context, final HttpHost endpointHost) {
                throw new IllegalStateException("broken onAfterTlsHandshake hook");
            }
        };

        final IOSession ioSession = Mockito.mock(IOSession.class);
        final ConnectionInitiator connectionInitiator = Mockito.mock(ConnectionInitiator.class);
        Mockito.when(connectionInitiator.connect(any(), any(), any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    final FutureCallback<IOSession> callback = invocation.getArgument(5);
                    callback.completed(ioSession);
                    return CompletableFuture.completedFuture(ioSession);
                });

        final HttpHost target = new HttpHost("https", InetAddress.getLoopbackAddress(), "somehost", 443);
        final Future<ManagedAsyncClientConnection> future = operator.connect(
                connectionInitiator, target, null, null, Timeout.ofSeconds(30), null, null, null);

        // Bounded wait: a regression here would hang instead of failing fast.
        final ManagedAsyncClientConnection connection = future.get(5, TimeUnit.SECONDS);
        assertNotNull(connection);
        Mockito.verify(ioSession, Mockito.never()).close(any(CloseMode.class));
    }

    @Test
    void testCancelDuringFallbackAfterTlsRejectionCancelsNextAttempt() throws Exception {
        final DnsResolver dnsResolver = Mockito.mock(DnsResolver.class);
        final InetSocketAddress address1 = new InetSocketAddress(InetAddress.getByAddress(new byte[]{10, 0, 0, 1}), 443);
        final InetSocketAddress address2 = new InetSocketAddress(InetAddress.getByAddress(new byte[]{10, 0, 0, 2}), 443);
        Mockito.when(dnsResolver.resolve("somehost", 443)).thenReturn(Arrays.asList(address1, address2));

        final TlsStrategy tlsStrategy = Mockito.mock(TlsStrategy.class);
        final DefaultAsyncClientConnectionOperator operator = new DefaultAsyncClientConnectionOperator(
                RegistryBuilder.<TlsStrategy>create().register("https", tlsStrategy).build(), null, dnsResolver);

        final IOSession firstSession = Mockito.mock(IOSession.class);
        @SuppressWarnings("unchecked")
        final Future<IOSession> secondAttempt = Mockito.mock(Future.class);
        final ConnectionInitiator connectionInitiator = Mockito.mock(ConnectionInitiator.class);
        Mockito.when(connectionInitiator.connect(any(), any(), any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    // Address #1 connects at the TCP level immediately.
                    final FutureCallback<IOSession> callback = invocation.getArgument(5);
                    callback.completed(firstSession);
                    return CompletableFuture.completedFuture(firstSession);
                })
                .thenAnswer(invocation -> secondAttempt); // Address #2's TCP connect never resolves in this test.

        final HttpHost target = new HttpHost("https", null, "somehost", 443);
        final Future<ManagedAsyncClientConnection> future = operator.connect(
                connectionInitiator, target, null, null, Timeout.ofSeconds(30), null, null, null);

        // Reject address #1's TLS handshake, triggering fallback to address #2.
        @SuppressWarnings("unchecked")
        final ArgumentCaptor<FutureCallback<TransportSecurityLayer>> tlsCallbackCaptor = ArgumentCaptor.forClass(FutureCallback.class);
        Mockito.verify(tlsStrategy, Mockito.times(1)).upgrade(any(), any(), any(), any(), tlsCallbackCaptor.capture());
        tlsCallbackCaptor.getValue().failed(new SSLHandshakeException("untrusted certificate"));
        Mockito.verify(connectionInitiator, Mockito.times(2)).connect(any(), any(), any(), any(), any(), any());

        // Address #2 is now the in-flight fallback attempt; cancelling here must reach it.
        future.cancel(true);
        Mockito.verify(secondAttempt).cancel(true);
    }

    @Test
    void testTlsHandshakeCancellationDoesNotFallBackToNextAddress() throws Exception {
        final DnsResolver dnsResolver = Mockito.mock(DnsResolver.class);
        final InetSocketAddress address1 = new InetSocketAddress(InetAddress.getByAddress(new byte[]{10, 0, 0, 1}), 443);
        final InetSocketAddress address2 = new InetSocketAddress(InetAddress.getByAddress(new byte[]{10, 0, 0, 2}), 443);
        Mockito.when(dnsResolver.resolve("somehost", 443)).thenReturn(Arrays.asList(address1, address2));

        final TlsStrategy tlsStrategy = Mockito.mock(TlsStrategy.class);
        final DefaultAsyncClientConnectionOperator operator = new DefaultAsyncClientConnectionOperator(
                RegistryBuilder.<TlsStrategy>create().register("https", tlsStrategy).build(), null, dnsResolver);

        final IOSession firstSession = Mockito.mock(IOSession.class);
        final ConnectionInitiator connectionInitiator = Mockito.mock(ConnectionInitiator.class);
        Mockito.when(connectionInitiator.connect(any(), any(), any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    final FutureCallback<IOSession> callback = invocation.getArgument(5);
                    callback.completed(firstSession);
                    return CompletableFuture.completedFuture(firstSession);
                });

        final HttpHost target = new HttpHost("https", null, "somehost", 443);
        final Future<ManagedAsyncClientConnection> future = operator.connect(
                connectionInitiator, target, null, null, Timeout.ofSeconds(30), null, null, null);

        @SuppressWarnings("unchecked")
        final ArgumentCaptor<FutureCallback<TransportSecurityLayer>> tlsCallbackCaptor = ArgumentCaptor.forClass(FutureCallback.class);
        Mockito.verify(tlsStrategy, Mockito.times(1)).upgrade(any(), any(), any(), any(), tlsCallbackCaptor.capture());
        tlsCallbackCaptor.getValue().cancelled();

        Mockito.verify(connectionInitiator, Mockito.times(1)).connect(any(), any(), any(), any(), any(), any());
        assertTrue(future.isCancelled());
    }

    @Test
    void testCancelDuringFirstConnectAttemptReachesIt() throws Exception {
        final TlsStrategy tlsStrategy = Mockito.mock(TlsStrategy.class);
        final DefaultAsyncClientConnectionOperator operator = new DefaultAsyncClientConnectionOperator(
                RegistryBuilder.<TlsStrategy>create().register("https", tlsStrategy).build(), null, null);

        @SuppressWarnings("unchecked")
        final Future<IOSession> firstAttempt = Mockito.mock(Future.class);
        final ConnectionInitiator connectionInitiator = Mockito.mock(ConnectionInitiator.class);
        Mockito.when(connectionInitiator.connect(any(), any(), any(), any(), any(), any()))
                .thenAnswer(invocation -> firstAttempt); // Never calls back: the connect itself is still pending.

        final HttpHost target = new HttpHost("https", InetAddress.getLoopbackAddress(), "somehost", 443);
        final Future<ManagedAsyncClientConnection> future = operator.connect(
                connectionInitiator, target, null, null, Timeout.ofSeconds(30), null, null, null);

        future.cancel(true);
        Mockito.verify(firstAttempt).cancel(true);
        Mockito.verify(tlsStrategy, Mockito.never()).upgrade(any(), any(), any(), any(), any());
    }

    @Test
    void testTlsStrategyFailingThenThrowingAdvancesFallbackOnlyOnce() throws Exception {
        final DnsResolver dnsResolver = Mockito.mock(DnsResolver.class);
        final InetSocketAddress address1 = new InetSocketAddress(InetAddress.getByAddress(new byte[]{10, 0, 0, 1}), 443);
        final InetSocketAddress address2 = new InetSocketAddress(InetAddress.getByAddress(new byte[]{10, 0, 0, 2}), 443);
        final InetSocketAddress address3 = new InetSocketAddress(InetAddress.getByAddress(new byte[]{10, 0, 0, 3}), 443);
        Mockito.when(dnsResolver.resolve("somehost", 443)).thenReturn(Arrays.asList(address1, address2, address3));

        final TlsStrategy tlsStrategy = Mockito.mock(TlsStrategy.class);
        Mockito.doAnswer(invocation -> {
            final FutureCallback<TransportSecurityLayer> callback = invocation.getArgument(4);
            callback.failed(new SSLHandshakeException("untrusted certificate"));
            throw new IllegalStateException("broken TlsStrategy: throws after reporting failure");
        }).when(tlsStrategy).upgrade(any(), any(), any(), any(), any());
        final DefaultAsyncClientConnectionOperator operator = new DefaultAsyncClientConnectionOperator(
                RegistryBuilder.<TlsStrategy>create().register("https", tlsStrategy).build(), null, dnsResolver);

        @SuppressWarnings("unchecked")
        final Future<IOSession> secondAttempt = Mockito.mock(Future.class);
        @SuppressWarnings("unchecked")
        final Future<IOSession> thirdAttempt = Mockito.mock(Future.class);
        final IOSession firstSession = Mockito.mock(IOSession.class);
        final ConnectionInitiator connectionInitiator = Mockito.mock(ConnectionInitiator.class);
        Mockito.when(connectionInitiator.connect(any(), any(), any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    // Address #1: connects, then rejected twice by the broken strategy above.
                    final FutureCallback<IOSession> callback = invocation.getArgument(5);
                    callback.completed(firstSession);
                    return CompletableFuture.completedFuture(firstSession);
                })
                .thenAnswer(invocation -> secondAttempt) // Address #2: the correct, single fallback target.
                // Address #3: must never be reached. With only two addresses, a double-advance
                // would land past the list and be absorbed as ordinary exhaustion, masking the bug.
                .thenAnswer(invocation -> thirdAttempt);

        final HttpHost target = new HttpHost("https", null, "somehost", 443);
        final Future<ManagedAsyncClientConnection> future = operator.connect(
                connectionInitiator, target, null, null, Timeout.ofSeconds(30), null, null, null);

        // One address rejected (reported twice by the broken strategy) still falls back to
        // exactly the next address, not two addresses further.
        Mockito.verify(connectionInitiator, Mockito.times(2)).connect(any(), any(), any(), any(), any(), any());
        assertFalse(future.isDone());
    }

    @Test
    void testTlsStrategyThrowingWithoutCallbackFallsBackAndStaysCancellable() throws Exception {
        final DnsResolver dnsResolver = Mockito.mock(DnsResolver.class);
        final InetSocketAddress address1 = new InetSocketAddress(InetAddress.getByAddress(new byte[]{10, 0, 0, 1}), 443);
        final InetSocketAddress address2 = new InetSocketAddress(InetAddress.getByAddress(new byte[]{10, 0, 0, 2}), 443);
        Mockito.when(dnsResolver.resolve("somehost", 443)).thenReturn(Arrays.asList(address1, address2));

        final TlsStrategy tlsStrategy = Mockito.mock(TlsStrategy.class);
        Mockito.doThrow(new IllegalStateException("synchronous upgrade failure"))
                .when(tlsStrategy).upgrade(any(), any(), any(), any(), any());
        final DefaultAsyncClientConnectionOperator operator = new DefaultAsyncClientConnectionOperator(
                RegistryBuilder.<TlsStrategy>create().register("https", tlsStrategy).build(), null, dnsResolver);

        final IOSession firstSession = Mockito.mock(IOSession.class);
        @SuppressWarnings("unchecked")
        final Future<IOSession> secondAttempt = Mockito.mock(Future.class);
        final ConnectionInitiator connectionInitiator = Mockito.mock(ConnectionInitiator.class);
        Mockito.when(connectionInitiator.connect(any(), any(), any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    final FutureCallback<IOSession> callback = invocation.getArgument(5);
                    callback.completed(firstSession);
                    return CompletableFuture.completedFuture(firstSession);
                })
                .thenAnswer(invocation -> secondAttempt); // Address #2's TCP connect never resolves in this test.

        final HttpHost target = new HttpHost("https", null, "somehost", 443);
        final Future<ManagedAsyncClientConnection> future = operator.connect(
                connectionInitiator, target, null, null, Timeout.ofSeconds(30), null, null, null);

        Mockito.verify(connectionInitiator, Mockito.times(2)).connect(any(), any(), any(), any(), any(), any());
        future.cancel(true);
        Mockito.verify(secondAttempt).cancel(true);
    }

    @Test
    void testCancelDuringFallbackAfterRacingWinnerTlsRejectionCancelsNextAttempt() throws Exception {
        final DnsResolver dnsResolver = Mockito.mock(DnsResolver.class);
        final InetSocketAddress address1 = new InetSocketAddress(InetAddress.getByAddress(new byte[]{10, 0, 0, 1}), 443);
        final InetSocketAddress address2 = new InetSocketAddress(InetAddress.getByAddress(new byte[]{10, 0, 0, 2}), 443);
        Mockito.when(dnsResolver.resolve("somehost", 443)).thenReturn(Arrays.asList(address1, address2));

        final TlsStrategy tlsStrategy = Mockito.mock(TlsStrategy.class);
        final DefaultAsyncClientConnectionOperator operator = new DefaultAsyncClientConnectionOperator(
                RegistryBuilder.<TlsStrategy>create().register("https", tlsStrategy).build(), null, dnsResolver,
                true, TimeValue.ofMilliseconds(250));

        final IOSession firstSession = Mockito.mock(IOSession.class);
        @SuppressWarnings("unchecked")
        final Future<IOSession> secondAttempt = Mockito.mock(Future.class);
        final ConnectionInitiator connectionInitiator = Mockito.mock(ConnectionInitiator.class);
        Mockito.when(connectionInitiator.connect(any(), any(), any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    // Address #1 wins immediately, before address #2's stagger delay fires.
                    final FutureCallback<IOSession> callback = invocation.getArgument(5);
                    callback.completed(firstSession);
                    return CompletableFuture.completedFuture(firstSession);
                })
                .thenAnswer(invocation -> secondAttempt); // Address #2's TCP connect never resolves in this test.

        final HttpHost target = new HttpHost("https", null, "somehost", 443);
        final Future<ManagedAsyncClientConnection> future = operator.connect(
                connectionInitiator, target, null, null, Timeout.ofSeconds(30), null, null, null);

        // Reject the racing winner's TLS handshake, triggering fallback to address #2.
        @SuppressWarnings("unchecked")
        final ArgumentCaptor<FutureCallback<TransportSecurityLayer>> tlsCallbackCaptor = ArgumentCaptor.forClass(FutureCallback.class);
        Mockito.verify(tlsStrategy, Mockito.times(1)).upgrade(any(), any(), any(), any(), tlsCallbackCaptor.capture());
        tlsCallbackCaptor.getValue().failed(new SSLHandshakeException("untrusted certificate"));
        Mockito.verify(connectionInitiator, Mockito.times(2)).connect(any(), any(), any(), any(), any(), any());

        // Address #2 is now the in-flight fallback attempt; cancelling here must reach it.
        future.cancel(true);
        Mockito.verify(secondAttempt).cancel(true);
    }

    /**
     * Cancelling mid-handshake, before the strategy reports any outcome, must stop the
     * operation outright: once the strategy later reports failure (the connection it was
     * using got closed), no new attempt must start. Only the racing variant exercises the
     * {@code isDone()} guard at the top of {@code executeNext()}; without racing,
     * {@code onFailure()}'s own guard stops it first.
     */
    private int cancelDuringHandshakeThenReportedFailed(final boolean happyEyeballs) throws Exception {
        final DnsResolver dnsResolver = Mockito.mock(DnsResolver.class);
        final InetSocketAddress address1 = new InetSocketAddress(InetAddress.getByAddress(new byte[]{10, 0, 0, 1}), 443);
        final InetSocketAddress address2 = new InetSocketAddress(InetAddress.getByAddress(new byte[]{10, 0, 0, 2}), 443);
        Mockito.when(dnsResolver.resolve("somehost", 443)).thenReturn(Arrays.asList(address1, address2));

        final TlsStrategy tlsStrategy = Mockito.mock(TlsStrategy.class);
        final DefaultAsyncClientConnectionOperator operator = new DefaultAsyncClientConnectionOperator(
                RegistryBuilder.<TlsStrategy>create().register("https", tlsStrategy).build(), null, dnsResolver,
                happyEyeballs, TimeValue.ofMilliseconds(250));

        final IOSession firstSession = Mockito.mock(IOSession.class);
        final ConnectionInitiator connectionInitiator = Mockito.mock(ConnectionInitiator.class);
        Mockito.when(connectionInitiator.connect(any(), any(), any(), any(), any(), any()))
                .thenAnswer(invocation -> {
                    final FutureCallback<IOSession> callback = invocation.getArgument(5);
                    callback.completed(firstSession);
                    return CompletableFuture.completedFuture(firstSession);
                });

        final HttpHost target = new HttpHost("https", null, "somehost", 443);
        final Future<ManagedAsyncClientConnection> future = operator.connect(
                connectionInitiator, target, null, null, Timeout.ofSeconds(30), null, null, null);

        @SuppressWarnings("unchecked")
        final ArgumentCaptor<FutureCallback<TransportSecurityLayer>> tlsCallbackCaptor = ArgumentCaptor.forClass(FutureCallback.class);
        Mockito.verify(tlsStrategy).upgrade(any(), any(), any(), any(), tlsCallbackCaptor.capture());

        future.cancel(true);
        assertTrue(future.isCancelled());
        // The cancel above closed the connection; the strategy learns the handshake failed only now.
        tlsCallbackCaptor.getValue().failed(new SSLHandshakeException("connection closed"));
        return Mockito.mockingDetails(connectionInitiator).getInvocations().size();
    }

    @Test
    void testCancelDuringHandshakeDoesNotStartNewAttemptSequential() throws Exception {
        assertEquals(1, cancelDuringHandshakeThenReportedFailed(false));
    }

    @Test
    void testCancelDuringHandshakeDoesNotStartNewAttemptRacing() throws Exception {
        assertEquals(1, cancelDuringHandshakeThenReportedFailed(true));
    }

}
