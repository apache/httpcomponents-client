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

package org.apache.hc.client5.http.impl;

import java.io.IOException;
import java.util.Optional;

import org.apache.hc.client5.http.RequestRetryStrategy;
import org.apache.hc.core5.annotation.Contract;
import org.apache.hc.core5.annotation.Internal;
import org.apache.hc.core5.annotation.ThreadingBehavior;
import org.apache.hc.core5.http.HttpRequest;
import org.apache.hc.core5.http.HttpResponse;
import org.apache.hc.core5.http.protocol.HttpContext;
import org.apache.hc.core5.util.TimeValue;

@Internal
@Contract(threading = ThreadingBehavior.STATELESS)
@SuppressWarnings("deprecation")
public class HttpRequestRetryStrategyAdaptor implements RequestRetryStrategy {

    private final org.apache.hc.client5.http.HttpRequestRetryStrategy strategy;

    public HttpRequestRetryStrategyAdaptor(final org.apache.hc.client5.http.HttpRequestRetryStrategy strategy) {
        this.strategy = strategy;
    }

    @Override
    public Optional<TimeValue> retryRequest(final HttpRequest request, final IOException exception, final int execCount, final HttpContext context) {
        if (strategy.retryRequest(request, exception, execCount, context)) {
            final TimeValue retryInterval = strategy.getRetryInterval(request, exception, execCount, context);
            return Optional.of(retryInterval != null ? retryInterval : TimeValue.ZERO_MILLISECONDS);
        }
        return Optional.empty();
    }

    @Override
    public Optional<TimeValue> retryRequest(final HttpRequest request, final HttpResponse response, final int execCount, final HttpContext context) {
        if (strategy.retryRequest(response, execCount, context)) {
            final TimeValue retryInterval = strategy.getRetryInterval(response, execCount, context);
            return Optional.of(retryInterval != null ? retryInterval : TimeValue.ZERO_MILLISECONDS);
        }
        return Optional.empty();
    }

}
