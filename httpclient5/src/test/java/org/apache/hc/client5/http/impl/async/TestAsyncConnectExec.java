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
package org.apache.hc.client5.http.impl.async;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.hc.client5.http.AuthenticationStrategy;
import org.apache.hc.client5.http.HttpRoute;
import org.apache.hc.client5.http.async.AsyncExecCallback;
import org.apache.hc.client5.http.async.AsyncExecChain;
import org.apache.hc.client5.http.async.AsyncExecRuntime;
import org.apache.hc.client5.http.protocol.HttpClientContext;
import org.apache.hc.core5.concurrent.Cancellable;
import org.apache.hc.core5.concurrent.CancellableDependency;
import org.apache.hc.core5.concurrent.ComplexFuture;
import org.apache.hc.core5.concurrent.FutureCallback;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.HttpException;
import org.apache.hc.core5.http.HttpHeaders;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.HttpRequest;
import org.apache.hc.core5.http.HttpResponse;
import org.apache.hc.core5.http.message.BasicHttpResponse;
import org.apache.hc.core5.http.nio.AsyncClientExchangeHandler;
import org.apache.hc.core5.http.nio.RequestChannel;
import org.apache.hc.core5.http.protocol.HttpProcessor;
import org.apache.hc.core5.http.support.BasicRequestBuilder;
import org.apache.hc.core5.http2.HttpVersionPolicy;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TestAsyncConnectExec {

    @Mock
    private HttpProcessor proxyHttpProcessor;
    @Mock
    private AuthenticationStrategy proxyAuthStrategy;
    @Mock
    private AsyncExecChain chain;
    @Mock
    private AsyncExecRuntime execRuntime;

    private HttpHost target;
    private HttpHost proxy;

    @BeforeEach
    void setup() {
        target = new HttpHost("https", "foo", 443);
        proxy = new HttpHost("bar", 8888);
    }

    /**
     * Drives the connect exec through a secure proxy tunnel and returns the tunnelling exchange
     * handler submitted for the {@code CONNECT} request.
     */
    private AsyncClientExchangeHandler tunnelExchangeHandler(final AsyncConnectExec exec, final HttpRoute route,
            final HttpClientContext context, final AsyncExecCallback callback) throws Exception {
        final HttpRequest request = BasicRequestBuilder.get("https://foo/test").build();
        final CancellableDependency dependency = Mockito.mock(CancellableDependency.class);
        final AsyncExecChain.Scope scope = new AsyncExecChain.Scope(
                "test", route, request, dependency, context, execRuntime, null, new AtomicInteger(1));

        Mockito.when(execRuntime.isEndpointAcquired()).thenReturn(false);
        Mockito.when(execRuntime.isEndpointConnected()).thenReturn(false);
        Mockito.doAnswer(invocation -> {
            invocation.getArgument(4, FutureCallback.class).completed(execRuntime);
            return Mockito.mock(Cancellable.class);
        }).when(execRuntime).acquireEndpoint(
                Mockito.anyString(), Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any());
        Mockito.doAnswer(invocation -> {
            invocation.getArgument(1, FutureCallback.class).completed(execRuntime);
            return Mockito.mock(Cancellable.class);
        }).when(execRuntime).connectEndpoint(Mockito.any(), Mockito.any());

        final AtomicReference<AsyncClientExchangeHandler> handlerRef = new AtomicReference<>();
        Mockito.doAnswer(invocation -> {
            handlerRef.set(invocation.getArgument(1, AsyncClientExchangeHandler.class));
            return Mockito.mock(Cancellable.class);
        }).when(execRuntime).execute(Mockito.anyString(), Mockito.any(), Mockito.any());

        exec.execute(request, null, scope, chain, callback);

        final AsyncClientExchangeHandler handler = handlerRef.get();
        Assertions.assertNotNull(handler, "CONNECT exchange handler must have been submitted for execution");
        return handler;
    }

    /**
     * Drives the connect exec through a secure proxy tunnel and returns the {@code CONNECT} request
     * that the tunnelling exchange handler produces.
     */
    private HttpRequest tunnelConnectRequest(final AsyncConnectExec exec, final HttpRoute route,
            final HttpVersionPolicy versionPolicy) throws Exception {
        final HttpClientContext context = HttpClientContext.create();
        if (versionPolicy != null) {
            context.setHttpVersionPolicy(versionPolicy);
        }
        final AsyncClientExchangeHandler handler = tunnelExchangeHandler(exec, route, context,
                Mockito.mock(AsyncExecCallback.class));

        final AtomicReference<HttpRequest> connectRef = new AtomicReference<>();
        final RequestChannel requestChannel = Mockito.mock(RequestChannel.class);
        Mockito.doAnswer(invocation -> {
            connectRef.set(invocation.getArgument(0, HttpRequest.class));
            return null;
        }).when(requestChannel).sendRequest(Mockito.any(), Mockito.any(), Mockito.any());
        handler.produceRequest(requestChannel, context);
        return connectRef.get();
    }

    @Test
    void testEstablishRouteViaProxyTunnelAddsAlpnHeader() throws Exception {
        // No HttpVersionPolicy on the context: the interceptor falls back to NEGOTIATE, so the
        // tunnel's TLS layer offers both protocols and the ALPN header advertises the same set.
        final AsyncConnectExec exec = new AsyncConnectExec(proxyHttpProcessor, proxyAuthStrategy, null, true);
        final HttpRoute route = new HttpRoute(target, null, proxy, true);

        final HttpRequest connect = tunnelConnectRequest(exec, route, null);

        Assertions.assertEquals("CONNECT", connect.getMethod());
        final Header h = connect.getFirstHeader(HttpHeaders.ALPN);
        Assertions.assertNotNull(h, "ALPN header must be present");
        Assertions.assertEquals("h2, http%2F1.1", h.getValue());
    }

    @Test
    void testEstablishRouteViaProxyTunnelAlpnHeaderReflectsVersionPolicy() throws Exception {
        // A FORCE_HTTP_1 policy published on the context must be reflected verbatim: only http/1.1
        // is advertised, so the header can never contradict the protocol negotiated inside the tunnel.
        final AsyncConnectExec exec = new AsyncConnectExec(proxyHttpProcessor, proxyAuthStrategy, null, true);
        final HttpRoute route = new HttpRoute(target, null, proxy, true);

        final HttpRequest connect = tunnelConnectRequest(exec, route, HttpVersionPolicy.FORCE_HTTP_1);

        final Header h = connect.getFirstHeader(HttpHeaders.ALPN);
        Assertions.assertNotNull(h, "ALPN header must be present");
        Assertions.assertEquals("http%2F1.1", h.getValue());
    }

    @Test
    void testEstablishRouteViaProxyTunnelRedirectResponse() throws Exception {
        // A redirect from the proxy must fail the exchange instead of being passed up the chain
        // as the target's response, where the redirect exec would follow it.
        final AsyncConnectExec exec = new AsyncConnectExec(proxyHttpProcessor, proxyAuthStrategy, null, true);
        final HttpRoute route = new HttpRoute(target, null, proxy, true);
        final HttpClientContext context = HttpClientContext.create();
        final AsyncExecCallback callback = Mockito.mock(AsyncExecCallback.class);

        final AsyncClientExchangeHandler handler = tunnelExchangeHandler(exec, route, context, callback);

        final HttpResponse response = new BasicHttpResponse(307, "Temporary Redirect");
        response.setHeader(HttpHeaders.LOCATION, "http://foo/test");
        Assertions.assertThrows(HttpException.class, () ->
                handler.consumeResponse(response, null, context));
        Mockito.verify(callback, Mockito.never()).handleResponse(Mockito.any(), Mockito.any());
    }

    @Test
    void testCancellationReachesConnectAfterSynchronousLease() throws Exception {
        // The pool hands out the endpoint synchronously, so the lease callback starts the connect
        // before acquireEndpoint returns. Cancelling the request must still cancel that connect.
        final AsyncConnectExec exec = new AsyncConnectExec(proxyHttpProcessor, proxyAuthStrategy, null, true);
        final HttpRoute route = new HttpRoute(target);
        final HttpRequest request = BasicRequestBuilder.get("https://foo/test").build();
        final ComplexFuture<Object> requestFuture = new ComplexFuture<>(null);
        final AsyncExecChain.Scope scope = new AsyncExecChain.Scope(
                "test", route, request, requestFuture, HttpClientContext.create(), execRuntime, null, new AtomicInteger(1));

        final Cancellable leaseCancellable = Mockito.mock(Cancellable.class);
        final Cancellable connectCancellable = Mockito.mock(Cancellable.class);
        Mockito.when(execRuntime.isEndpointAcquired()).thenReturn(false);
        Mockito.when(execRuntime.isEndpointConnected()).thenReturn(false);
        Mockito.doAnswer(invocation -> {
            invocation.getArgument(4, FutureCallback.class).completed(execRuntime);
            return leaseCancellable;
        }).when(execRuntime).acquireEndpoint(
                Mockito.anyString(), Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any());
        Mockito.when(execRuntime.connectEndpoint(Mockito.any(), Mockito.any())).thenReturn(connectCancellable);

        exec.execute(request, null, scope, chain, Mockito.mock(AsyncExecCallback.class));
        Mockito.verify(execRuntime).connectEndpoint(Mockito.any(), Mockito.any());

        requestFuture.cancel(true);
        Mockito.verify(connectCancellable).cancel();
    }

    @ParameterizedTest(name = "via proxy: {0}")
    @ValueSource(booleans = {false, true})
    void testCancellationReachesExchangeAfterSynchronousConnect(final boolean viaProxy) throws Exception {
        final AsyncConnectExec exec = new AsyncConnectExec(proxyHttpProcessor, proxyAuthStrategy, null, true);
        final HttpHost host = new HttpHost("http", "foo", 80);
        final HttpRoute route = viaProxy ? new HttpRoute(host, proxy) : new HttpRoute(host);
        final HttpRequest request = BasicRequestBuilder.get("http://foo/test").build();
        final ComplexFuture<Object> requestFuture = new ComplexFuture<>(null);
        final HttpClientContext context = HttpClientContext.create();
        final AsyncExecChain.Scope scope = new AsyncExecChain.Scope(
                "test", route, request, requestFuture, context, execRuntime, null, new AtomicInteger(1));
        final AsyncExecCallback callback = Mockito.mock(AsyncExecCallback.class);
        final Cancellable connectCancellable = Mockito.mock(Cancellable.class);
        final Cancellable exchangeCancellable = Mockito.mock(Cancellable.class);

        Mockito.when(execRuntime.isEndpointAcquired()).thenReturn(true);
        Mockito.when(execRuntime.isEndpointConnected()).thenReturn(false);
        Mockito.doAnswer(invocation -> {
            // Complete inline so the exchange starts before connectEndpoint returns its handle.
            final FutureCallback<AsyncExecRuntime> connectCallback = invocation.getArgument(1);
            connectCallback.completed(execRuntime);
            return connectCancellable;
        }).when(execRuntime).connectEndpoint(Mockito.same(context), Mockito.any());
        Mockito.doAnswer(invocation -> {
            scope.cancellableDependency.setDependency(exchangeCancellable);
            return null;
        }).when(chain).proceed(request, null, scope, callback);

        exec.execute(request, null, scope, chain, callback);
        Mockito.verify(chain).proceed(request, null, scope, callback);

        Assertions.assertTrue(requestFuture.cancel(true));
        Mockito.verify(exchangeCancellable).cancel();
        Mockito.verify(connectCancellable, Mockito.never()).cancel();
    }

    @Test
    void testEstablishRouteViaProxyTunnelRefusedConnectionNotReusable() throws Exception {
        // A refused tunnel leaves a plain connection to the proxy. It must not be released to the
        // pool under the tunnelled route with reuse state left over from an earlier exchange.
        final AsyncConnectExec exec = new AsyncConnectExec(proxyHttpProcessor, proxyAuthStrategy, null, true);
        final HttpRoute route = new HttpRoute(target, null, proxy, true);
        final HttpClientContext context = HttpClientContext.create();
        final AsyncExecCallback callback = Mockito.mock(AsyncExecCallback.class);

        final AsyncClientExchangeHandler handler = tunnelExchangeHandler(exec, route, context, callback);

        final HttpResponse response = new BasicHttpResponse(403, "Forbidden");
        handler.consumeResponse(response, null, context);
        handler.streamEnd(null);

        final InOrder inOrder = Mockito.inOrder(execRuntime, callback);
        inOrder.verify(callback).handleResponse(response, null);
        inOrder.verify(execRuntime).markConnectionNonReusable();
        inOrder.verify(callback).completed();
    }

}
