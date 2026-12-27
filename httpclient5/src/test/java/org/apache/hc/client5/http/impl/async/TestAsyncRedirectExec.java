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

import org.apache.hc.client5.http.HttpRoute;
import org.apache.hc.client5.http.RedirectException;
import org.apache.hc.client5.http.async.AsyncExecCallback;
import org.apache.hc.client5.http.async.AsyncExecChain;
import org.apache.hc.client5.http.async.AsyncExecRuntime;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.DefaultRedirectStrategy;
import org.apache.hc.client5.http.protocol.HttpClientContext;
import org.apache.hc.client5.http.routing.HttpRoutePlanner;
import org.apache.hc.core5.concurrent.CancellableDependency;
import org.apache.hc.core5.http.EntityDetails;
import org.apache.hc.core5.http.HttpHeaders;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.HttpRequest;
import org.apache.hc.core5.http.HttpResponse;
import org.apache.hc.core5.http.HttpStatus;
import org.apache.hc.core5.http.message.BasicHttpResponse;
import org.apache.hc.core5.http.nio.AsyncEntityProducer;
import org.apache.hc.core5.http.support.BasicRequestBuilder;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TestAsyncRedirectExec {

    @Mock
    private HttpRoutePlanner httpRoutePlanner;
    @Mock
    private AsyncExecChain chain;
    @Mock
    private AsyncExecRuntime execRuntime;

    private AsyncRedirectExec redirectExec;
    private HttpHost target;

    @BeforeEach
    void setup() {
        redirectExec = new AsyncRedirectExec(httpRoutePlanner, new DefaultRedirectStrategy());
        target = new HttpHost("http", "localhost", 80);
    }

    @Test
    void testMaxRedirectZero() throws Exception {
        final HttpRoute route = new HttpRoute(target);
        final HttpRequest request = BasicRequestBuilder.get("http://localhost:80/test").build();
        final HttpClientContext context = HttpClientContext.create();
        context.setRequestConfig(RequestConfig.custom()
                .setRedirectsEnabled(true)
                .setMaxRedirects(0)
                .build());

        final AtomicInteger proceedCount = new AtomicInteger(0);
        Mockito.doAnswer(invocation -> {
            proceedCount.incrementAndGet();
            final AsyncExecCallback cb = invocation.getArgument(3, AsyncExecCallback.class);
            final HttpResponse response = new BasicHttpResponse(HttpStatus.SC_MOVED_TEMPORARILY);
            response.setHeader(HttpHeaders.LOCATION, "http://localhost:80/redirect");
            cb.handleResponse(response, (EntityDetails) null);
            cb.completed();
            return null;
        }).when(chain).proceed(Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any());

        final AsyncExecChain.Scope scope = new AsyncExecChain.Scope("test", route, request,
                Mockito.mock(CancellableDependency.class), context, execRuntime, null, new AtomicInteger(1));

        final RedirectException exception = Assertions.assertThrows(RedirectException.class, () ->
                redirectExec.execute(request, (AsyncEntityProducer) null, scope, chain,
                        Mockito.mock(AsyncExecCallback.class)));
        Assertions.assertEquals("Maximum redirects (0) exceeded", exception.getMessage());
        Assertions.assertEquals(1, proceedCount.get());
    }

}
