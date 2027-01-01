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
package org.apache.hc.client5.testing.websocket;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.apache.hc.core5.http.EntityDetails;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.HttpResponse;
import org.apache.hc.core5.http.Method;
import org.apache.hc.core5.http.message.BasicHttpRequest;
import org.apache.hc.core5.http.nio.AsyncClientExchangeHandler;
import org.apache.hc.core5.http.nio.CapacityChannel;
import org.apache.hc.core5.http.nio.DataStreamChannel;
import org.apache.hc.core5.http.nio.RequestChannel;
import org.apache.hc.core5.http.protocol.HttpContext;
import org.apache.hc.core5.http.protocol.HttpCoreContext;
import org.apache.hc.core5.http2.impl.nio.bootstrap.H2MultiplexingRequester;
import org.apache.hc.core5.http2.impl.nio.bootstrap.H2MultiplexingRequesterBootstrap;
import org.apache.hc.core5.util.Timeout;
import org.apache.hc.core5.websocket.WebSocketHandler;
import org.apache.hc.core5.websocket.server.WebSocketH2Server;
import org.apache.hc.core5.websocket.server.WebSocketH2ServerBootstrap;
import org.apache.hc.core5.websocket.server.WebSocketOriginPolicy;
import org.apache.hc.core5.websocket.server.WebSocketServer;
import org.apache.hc.core5.websocket.server.WebSocketServerBootstrap;
import org.junit.jupiter.api.Test;

/**
 * Sends handshakes with an {@code Origin} header, as browsers do, to running servers.
 */
class WebSocketOriginTest {

    private static final WebSocketHandler HANDLER = new WebSocketHandler() {
    };

    @Test
    void http1SameOriginByDefault() throws Exception {
        final WebSocketServer server = startHttp1(null);
        try {
            final int port = server.getLocalPort();
            assertEquals(101, http1Status(port, null));
            assertEquals(101, http1Status(port, "http://localhost:" + port));
            assertEquals(403, http1Status(port, "http://localhost"));
            assertEquals(403, http1Status(port, "https://app.example.org"));
        } finally {
            server.stop();
        }
    }

    @Test
    void http1ConfiguredPolicy() throws Exception {
        final WebSocketServer server = startHttp1(WebSocketOriginPolicy.sameOriginOr("https://app.example.org"));
        try {
            final int port = server.getLocalPort();
            assertEquals(101, http1Status(port, "http://localhost:" + port));
            assertEquals(101, http1Status(port, "https://app.example.org"));
            assertEquals(403, http1Status(port, "https://evil.example.org"));
        } finally {
            server.stop();
        }
    }

    @Test
    void http2SameOriginByDefault() throws Exception {
        final WebSocketH2Server server = startHttp2(null);
        try (final H2MultiplexingRequester requester = H2MultiplexingRequesterBootstrap.bootstrap().create()) {
            requester.start();
            final int port = server.getLocalPort();
            assertEquals(200, http2Status(requester, port, null));
            assertEquals(200, http2Status(requester, port, "http://localhost:" + port));
            assertEquals(403, http2Status(requester, port, "http://localhost"));
            assertEquals(403, http2Status(requester, port, "https://app.example.org"));
        } finally {
            server.stop();
        }
    }

    @Test
    void http2ConfiguredPolicy() throws Exception {
        final WebSocketH2Server server = startHttp2(WebSocketOriginPolicy.sameOriginOr("https://app.example.org"));
        try (final H2MultiplexingRequester requester = H2MultiplexingRequesterBootstrap.bootstrap().create()) {
            requester.start();
            final int port = server.getLocalPort();
            assertEquals(200, http2Status(requester, port, "http://localhost:" + port));
            assertEquals(200, http2Status(requester, port, "https://app.example.org"));
            assertEquals(403, http2Status(requester, port, "https://evil.example.org"));
        } finally {
            server.stop();
        }
    }

    private static WebSocketServer startHttp1(final WebSocketOriginPolicy policy) throws Exception {
        final WebSocketServer server = WebSocketServerBootstrap.bootstrap()
                .setListenerPort(0)
                .setCanonicalHostName("localhost")
                .setOriginPolicy(policy)
                .register("/ws", () -> HANDLER)
                .create();
        server.start();
        return server;
    }

    private static WebSocketH2Server startHttp2(final WebSocketOriginPolicy policy) throws Exception {
        final WebSocketH2Server server = WebSocketH2ServerBootstrap.bootstrap()
                .setListenerPort(0)
                .setCanonicalHostName("localhost")
                .setOriginPolicy(policy)
                .register("/ws", () -> HANDLER)
                .create();
        server.start();
        return server;
    }

    private static int http1Status(final int port, final String origin) throws Exception {
        try (final Socket socket = new Socket("localhost", port)) {
            socket.setSoTimeout(10000);
            final String handshake = "GET /ws HTTP/1.1\r\n"
                    + "Host: localhost:" + port + "\r\n"
                    + "Connection: Upgrade\r\n"
                    + "Upgrade: websocket\r\n"
                    + "Sec-WebSocket-Version: 13\r\n"
                    + "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\r\n"
                    + (origin != null ? "Origin: " + origin + "\r\n" : "")
                    + "\r\n";
            socket.getOutputStream().write(handshake.getBytes(StandardCharsets.US_ASCII));
            final BufferedReader reader = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
            return Integer.parseInt(reader.readLine().split(" ")[1]);
        }
    }

    private static int http2Status(
            final H2MultiplexingRequester requester, final int port, final String origin) throws Exception {
        final HttpHost target = new HttpHost("http", "localhost", port);
        final BasicHttpRequest request = new BasicHttpRequest(Method.CONNECT.name(), target, "/ws");
        request.addHeader(":protocol", "websocket");
        request.addHeader("sec-websocket-version", "13");
        if (origin != null) {
            request.addHeader("origin", origin);
        }
        final StatusHandler handler = new StatusHandler(request);
        final Timeout timeout = Timeout.ofSeconds(10);
        try {
            requester.execute(target, handler, null, timeout, HttpCoreContext.create());
            return handler.status.get(10, TimeUnit.SECONDS);
        } finally {
            requester.closeIdle(Timeout.ZERO_MILLISECONDS);
        }
    }

    private static final class StatusHandler implements AsyncClientExchangeHandler {

        private final BasicHttpRequest request;
        private final CompletableFuture<Integer> status = new CompletableFuture<>();

        StatusHandler(final BasicHttpRequest request) {
            this.request = request;
        }

        @Override
        public void produceRequest(final RequestChannel channel, final HttpContext context) {
            try {
                channel.sendRequest(request, null, context);
            } catch (final Exception ex) {
                failed(ex);
            }
        }

        @Override
        public void consumeInformation(final HttpResponse response, final HttpContext context) {
        }

        @Override
        public void consumeResponse(
                final HttpResponse response, final EntityDetails entityDetails, final HttpContext context) {
            status.complete(response.getCode());
        }

        @Override
        public int available() {
            return 0;
        }

        @Override
        public void produce(final DataStreamChannel channel) {
        }

        @Override
        public void updateCapacity(final CapacityChannel capacityChannel) {
        }

        @Override
        public void consume(final ByteBuffer src) {
        }

        @Override
        public void streamEnd(final List<? extends Header> trailers) {
        }

        @Override
        public void failed(final Exception cause) {
            status.completeExceptionally(cause);
        }

        @Override
        public void cancel() {
            status.cancel(false);
        }

        @Override
        public void releaseResources() {
        }

    }

}
