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
package org.apache.hc.client5.http.impl.cache;

import java.io.IOException;
import java.time.Instant;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.atomic.AtomicInteger;

import org.apache.hc.client5.http.HttpRoute;
import org.apache.hc.client5.http.async.AsyncExecCallback;
import org.apache.hc.client5.http.async.AsyncExecChain;
import org.apache.hc.client5.http.async.AsyncExecRuntime;
import org.apache.hc.client5.http.cache.CacheResponseStatus;
import org.apache.hc.client5.http.cache.HttpCacheContext;
import org.apache.hc.client5.http.impl.schedule.ImmediateSchedulingStrategy;
import org.apache.hc.client5.http.utils.DateUtils;
import org.apache.hc.core5.concurrent.CancellableDependency;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.HttpHeaders;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.HttpRequest;
import org.apache.hc.core5.http.HttpResponse;
import org.apache.hc.core5.http.HttpStatus;
import org.apache.hc.core5.http.Method;
import org.apache.hc.core5.http.impl.BasicEntityDetails;
import org.apache.hc.core5.http.message.BasicHeader;
import org.apache.hc.core5.http.message.BasicHttpRequest;
import org.apache.hc.core5.http.message.BasicHttpResponse;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TestAsyncCachingExecChain {

    @Mock
    private AsyncExecChain chain;
    @Mock
    private AsyncExecCallback callback;
    @Mock
    private AsyncExecRuntime execRuntime;
    @Mock
    private CancellableDependency dependency;

    private HttpCacheContext context;
    private AsyncCachingExec impl;

    @BeforeEach
    void setUp() {
        final HttpAsyncCache cache = new BasicHttpAsyncCache(
                HeapResourceFactory.INSTANCE, new SimpleHttpAsyncCacheStorage());
        impl = new AsyncCachingExec(cache, null, CacheConfig.DEFAULT);
        context = HttpCacheContext.create();
    }

    @Test
    void testOnlyIfCachedAndNoCacheEntryBackendNotCalled() throws Exception {
        final HttpHost target = new HttpHost("foo.example.com", 80);
        final HttpRequest request = new BasicHttpRequest(Method.GET, target, "/");
        request.addHeader(HttpHeaders.CACHE_CONTROL, "only-if-cached");
        final AsyncExecChain.Scope scope = new AsyncExecChain.Scope(
                "test",
                new HttpRoute(target),
                request,
                dependency,
                context,
                execRuntime,
                null,
                new AtomicInteger());

        impl.execute(request, null, scope, chain, callback);

        Mockito.verify(chain, Mockito.never()).proceed(
                Mockito.any(), Mockito.any(), Mockito.any(), Mockito.any());
        final ArgumentCaptor<HttpResponse> responseCaptor = ArgumentCaptor.forClass(HttpResponse.class);
        Mockito.verify(callback).handleResponse(responseCaptor.capture(), Mockito.any());
        Assertions.assertEquals(HttpStatus.SC_GATEWAY_TIMEOUT, responseCaptor.getValue().getCode());
        Mockito.verify(callback).completed();
        Assertions.assertEquals(CacheResponseStatus.CACHE_MODULE_RESPONSE, context.getCacheResponseStatus());
    }

    private AsyncExecCallback startBackgroundRevalidation(final AsyncExecRuntime forkedRuntime) throws Exception {
        final HttpHost target = new HttpHost("foo.example.com", 80);
        final HttpRequest request = new BasicHttpRequest(Method.GET, target, "/");
        final SimpleHttpAsyncCacheStorage storage = new SimpleHttpAsyncCacheStorage();
        final Instant tenSecondsAgo = Instant.now().minusSeconds(10);
        storage.map.put(CacheKeyGenerator.INSTANCE.generateKey(target, request, r -> null), HttpTestUtils.makeCacheEntry(
                tenSecondsAgo, tenSecondsAgo, Method.GET, "http://foo.example.com:80/", null, 200, new Header[]{
                        new BasicHeader(HttpHeaders.DATE, DateUtils.formatStandardDate(tenSecondsAgo)),
                        new BasicHeader(HttpHeaders.CACHE_CONTROL, "max-age=5, stale-while-revalidate=60")
                }, HttpTestUtils.makeNullResource()));
        impl = new AsyncCachingExec(
                new BasicHttpAsyncCache(HeapResourceFactory.INSTANCE, storage),
                new DefaultAsyncCacheRevalidator(Mockito.mock(ScheduledExecutorService.class), ImmediateSchedulingStrategy.INSTANCE),
                CacheConfig.DEFAULT);
        Mockito.when(execRuntime.fork()).thenReturn(forkedRuntime);
        impl.execute(request, null, new AsyncExecChain.Scope(
                "test", new HttpRoute(target), request, dependency, context, execRuntime, null, new AtomicInteger()), chain, callback);
        Mockito.verify(callback).completed();
        final ArgumentCaptor<AsyncExecCallback> captor = ArgumentCaptor.forClass(AsyncExecCallback.class);
        Mockito.verify(chain).proceed(Mockito.any(), Mockito.any(), Mockito.any(), captor.capture());
        return captor.getValue();
    }

    @Test
    void testBackgroundRevalidationResponseNotPassedToCaller() throws Exception {
        final AsyncExecRuntime forkedRuntime = Mockito.mock(AsyncExecRuntime.class);
        final AsyncExecCallback background = startBackgroundRevalidation(forkedRuntime);

        Assertions.assertNotNull(background.handleResponse(
                new BasicHttpResponse(HttpStatus.SC_SERVICE_UNAVAILABLE), new BasicEntityDetails(10, ContentType.TEXT_PLAIN)));
        background.completed();

        Mockito.verify(forkedRuntime).releaseEndpoint();
        Mockito.verify(callback, Mockito.times(1)).handleResponse(Mockito.any(), Mockito.any());
        Mockito.verify(callback, Mockito.times(1)).completed();
    }

    @Test
    void testBackgroundRevalidationFailureNotPassedToCaller() throws Exception {
        final AsyncExecRuntime forkedRuntime = Mockito.mock(AsyncExecRuntime.class);
        final AsyncExecCallback background = startBackgroundRevalidation(forkedRuntime);

        background.failed(new IOException("Connection reset"));

        Mockito.verify(forkedRuntime).discardEndpoint();
        Mockito.verify(callback, Mockito.never()).failed(Mockito.any());
    }

}
