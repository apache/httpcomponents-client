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

import java.io.IOException;

import org.apache.hc.client5.http.HttpRoute;
import org.apache.hc.client5.http.async.AsyncExecCallback;
import org.apache.hc.client5.http.async.AsyncExecChain;
import org.apache.hc.client5.http.async.AsyncExecRuntime;
import org.apache.hc.client5.http.impl.DefaultRequestRetryStrategy;
import org.apache.hc.client5.http.protocol.HttpClientContext;
import org.apache.hc.core5.concurrent.CancellableDependency;
import org.apache.hc.core5.http.EntityDetails;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.HttpRequest;
import org.apache.hc.core5.http.HttpResponse;
import org.apache.hc.core5.http.HttpStatus;
import org.apache.hc.core5.http.message.BasicHttpResponse;
import org.apache.hc.core5.http.support.BasicRequestBuilder;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class TestAsyncHttpRequestRetryExec {

    @Test
    void testNoRetryAfterResponseForwarded() throws Exception {
        final HttpRequest request = BasicRequestBuilder.get("http://localhost/").build();
        final AsyncExecChain.Scheduler scheduler = Mockito.mock(AsyncExecChain.Scheduler.class);
        final AsyncExecChain.Scope scope = new AsyncExecChain.Scope(
                "test", new HttpRoute(new HttpHost("localhost", 80)), request, Mockito.mock(CancellableDependency.class),
                HttpClientContext.create(), Mockito.mock(AsyncExecRuntime.class), scheduler, null);
        final AsyncExecCallback callback = Mockito.mock(AsyncExecCallback.class);
        final HttpResponse response = new BasicHttpResponse(HttpStatus.SC_OK);
        final EntityDetails entityDetails = Mockito.mock(EntityDetails.class);
        final IOException failure = new IOException("Connection reset");
        final AsyncHttpRequestRetryExec exec = new AsyncHttpRequestRetryExec(DefaultRequestRetryStrategy.INSTANCE);
        exec.execute(request, null, scope, (r, e, s, c) -> {
            c.handleResponse(response, entityDetails);
            c.failed(failure);
        }, callback);

        Mockito.verify(callback).handleResponse(response, entityDetails);
        Mockito.verify(callback).failed(failure);
        Mockito.verifyNoInteractions(scheduler);
    }

}
