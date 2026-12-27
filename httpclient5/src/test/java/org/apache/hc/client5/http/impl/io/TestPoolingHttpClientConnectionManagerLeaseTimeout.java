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
package org.apache.hc.client5.http.impl.io;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.apache.hc.client5.http.HttpRoute;
import org.apache.hc.client5.http.io.ConnectionEndpoint;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.URIScheme;
import org.apache.hc.core5.io.CloseMode;
import org.apache.hc.core5.util.TimeValue;
import org.apache.hc.core5.util.Timeout;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * A non-positive connectionRequestTimeout must block until a connection is available, not fail immediately.
 */
class TestPoolingHttpClientConnectionManagerLeaseTimeout {

    private static ConnectionEndpoint lease(final PoolingHttpClientConnectionManager mgr,
                                             final String id, final HttpRoute route,
                                             final Timeout timeout) throws Exception {
        return mgr.lease(id, route, timeout, null).get(timeout);
    }

    @Test
    void leaseWithDisabledTimeoutWaitsForReleaseInsteadOfFailingFast() throws Exception {
        final PoolingHttpClientConnectionManager mgr = PoolingHttpClientConnectionManagerBuilder.create().build();
        final HttpRoute route = new HttpRoute(new HttpHost(URIScheme.HTTP.id, "disabled.example", 80));
        mgr.setMaxTotal(1);
        mgr.setMaxPerRoute(route, 1);

        final ConnectionEndpoint held = lease(mgr, "held", route, Timeout.ofSeconds(5));

        final ExecutorService es = Executors.newSingleThreadExecutor();
        try {
            final Future<ConnectionEndpoint> waiter = es.submit(() -> lease(mgr, "waiter", route, Timeout.DISABLED));

            Thread.sleep(150);
            Assertions.assertFalse(waiter.isDone(), "lease with Timeout.DISABLED must block, not fail fast");

            mgr.release(held, null, TimeValue.ofSeconds(30));

            final ConnectionEndpoint endpoint = waiter.get(5, TimeUnit.SECONDS);
            Assertions.assertNotNull(endpoint);
            mgr.release(endpoint, null, TimeValue.ofSeconds(30));
        } finally {
            es.shutdownNow();
            mgr.close(CloseMode.IMMEDIATE);
        }
    }

    @Test
    void leaseWithPositiveTimeoutStillTimesOutWhenPoolExhausted() throws Exception {
        final PoolingHttpClientConnectionManager mgr = PoolingHttpClientConnectionManagerBuilder.create().build();
        final HttpRoute route = new HttpRoute(new HttpHost(URIScheme.HTTP.id, "positive.example", 80));
        mgr.setMaxTotal(1);
        mgr.setMaxPerRoute(route, 1);

        final ConnectionEndpoint held = lease(mgr, "held", route, Timeout.ofSeconds(5));
        try {
            Assertions.assertThrows(TimeoutException.class, () -> lease(mgr, "waiter", route, Timeout.ofMilliseconds(50)));
        } finally {
            mgr.release(held, null, TimeValue.ofSeconds(30));
            mgr.close(CloseMode.IMMEDIATE);
        }
    }
}
