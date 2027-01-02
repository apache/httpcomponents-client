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
import java.io.InputStream;
import java.time.Instant;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.apache.hc.client5.http.HttpRoute;
import org.apache.hc.client5.http.async.methods.SimpleBody;
import org.apache.hc.client5.http.async.methods.SimpleHttpRequest;
import org.apache.hc.client5.http.async.methods.SimpleHttpResponse;
import org.apache.hc.client5.http.async.methods.SimpleRequestBuilder;
import org.apache.hc.client5.http.cache.HttpCacheContext;
import org.apache.hc.client5.http.cache.HttpCacheEntry;
import org.apache.hc.client5.http.cache.HttpCacheStorage;
import org.apache.hc.client5.http.cache.RequestCacheControl;
import org.apache.hc.client5.http.cache.ResourceIOException;
import org.apache.hc.client5.http.cache.ResponseCacheControl;
import org.apache.hc.client5.http.classic.ExecChain;
import org.apache.hc.client5.http.classic.ExecChainHandler;
import org.apache.hc.client5.http.impl.ExecSupport;
import org.apache.hc.client5.http.protocol.HttpClientContext;
import org.apache.hc.client5.http.validator.ETag;
import org.apache.hc.core5.http.ClassicHttpRequest;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.HttpException;
import org.apache.hc.core5.http.HttpHeaders;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.HttpRequest;
import org.apache.hc.core5.http.HttpStatus;
import org.apache.hc.core5.http.HttpVersion;
import org.apache.hc.core5.http.Method;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.http.io.support.ClassicRequestBuilder;
import org.apache.hc.core5.http.message.BasicClassicHttpResponse;
import org.apache.hc.core5.net.URIAuthority;
import org.apache.hc.core5.util.Args;
import org.apache.hc.core5.util.ByteArrayBuffer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * <p>
 * Request executor in the request execution chain that is responsible for
 * transparent client-side caching.
 * </p>
 * <p>
 * The current implementation is conditionally
 * compliant with HTTP/1.1 (meaning all the MUST and MUST NOTs are obeyed),
 * although quite a lot, though not all, of the SHOULDs and SHOULD NOTs
 * are obeyed too.
 * </p>
 * <p>
 * Folks that would like to experiment with alternative storage backends
 * should look at the {@link HttpCacheStorage} interface and the related
 * package documentation there. You may also be interested in the provided
 * {@link org.apache.hc.client5.http.impl.cache.ehcache.EhcacheHttpCacheStorage
 * EhCache} and {@link
 * org.apache.hc.client5.http.impl.cache.memcached.MemcachedHttpCacheStorage
 * memcached} storage backends.
 * </p>
 * <p>
 * Further responsibilities such as communication with the opposite
 * endpoint is delegated to the next executor in the request execution
 * chain.
 * </p>
 *
 * @since 4.3
 */
class CachingExec extends CachingExecBase implements ExecChainHandler {

    private final HttpCache responseCache;
    private final DefaultCacheRevalidator cacheRevalidator;
    private final ConditionalRequestBuilder conditionalRequestBuilder;

    private static final Logger LOG = LoggerFactory.getLogger(CachingExec.class);

    CachingExec(final HttpCache cache, final DefaultCacheRevalidator cacheRevalidator, final CacheConfig config) {
        super(config);
        this.responseCache = Args.notNull(cache, "Response cache");
        this.cacheRevalidator = cacheRevalidator;
        this.conditionalRequestBuilder = new ConditionalRequestBuilder();
    }

    @Override
    public ClassicHttpResponse execute(
            final ClassicHttpRequest request,
            final ExecChain.Scope scope,
            final ExecChain chain) throws IOException, HttpException {
        Args.notNull(request, "HTTP request");
        Args.notNull(scope, "Scope");

        final HttpRoute route = scope.route;
        final HttpClientContext context = scope.clientContext;

        final URIAuthority authority = request.getAuthority();
        final String scheme = request.getScheme();
        final HttpHost target = authority != null ? new HttpHost(scheme, authority) : route.getTargetHost();
        final ClassicHttpResponse response = doExecute(target, request, scope, chain);

        context.setRequest(request);
        context.setResponse(response);
        applyCacheStatus(response, HttpCacheContext.cast(context));

        return response;
    }

    ClassicHttpResponse doExecute(
            final HttpHost target,
            final ClassicHttpRequest request,
            final ExecChain.Scope scope,
            final ExecChain chain) throws IOException, HttpException {
        final String exchangeId = scope.exchangeId;
        final HttpCacheContext context = HttpCacheContext.cast(scope.clientContext);

        if (LOG.isDebugEnabled()) {
            LOG.debug("{} request via cache: {} {}", exchangeId, request.getMethod(), request.getRequestUri());
        }

        context.setCacheEntry(null);
        final CacheStatus cacheStatus = new CacheStatus();
        cacheStatus.forward(CacheStatus.ForwardReason.MISS);
        context.setCacheStatus(cacheStatus);

        if (clientRequestsOurOptions(request)) {
            cacheStatus.suppress();
            return new BasicClassicHttpResponse(HttpStatus.SC_NOT_IMPLEMENTED);
        }

        final SimpleHttpRequest cacheRequest = prepareRequest(request);
        if (cacheRequest == null) {
            if (LOG.isDebugEnabled()) {
                LOG.debug("{} request cannot be correctly executed and cached", exchangeId);
            }
            // The request could not be represented for caching. A cache-supported method whose
            // body/representation prevents processing is a bypass; any other method is not handled
            // by the cache at all.
            cacheStatus.forward(CacheSupport.isMethodCacheSupported(request.getMethod())
                    ? CacheStatus.ForwardReason.BYPASS
                    : CacheStatus.ForwardReason.METHOD);
            // The content is not needed to find the entries invalidated by the exchange
            final SimpleHttpRequest requestHead = SimpleRequestBuilder.copy(request).build();
            final ClassicHttpResponse backendResponse = chain.proceed(request, scope);
            try {
                responseCache.evictInvalidatedEntries(target, requestHead, backendResponse);
                return backendResponse;
            } catch (final RuntimeException ex) {
                backendResponse.close();
                throw ex;
            }
        }

        final RequestCacheControl requestCacheControl;
        if (request.containsHeader(HttpHeaders.CACHE_CONTROL)) {
            requestCacheControl = CacheControlHeaderParser.INSTANCE.parse(request);
        } else {
            requestCacheControl = context.getRequestCacheControlOrDefault();
            CacheControlHeaderGenerator.INSTANCE.generate(requestCacheControl, request);
        }

        if (LOG.isDebugEnabled()) {
            LOG.debug("Request cache control: {}", requestCacheControl);
        }
        if (!cacheableRequestPolicy.canBeServedFromCache(requestCacheControl, cacheRequest)) {
            if (LOG.isDebugEnabled()) {
                LOG.debug("{} request cannot be served from cache", exchangeId);
            }
            // The cache lookup is bypassed here (non-cacheable method, or a no-store / no-cache
            // request), so no stored response was ever selected; this is not fwd=request.
            cacheStatus.forward(CacheSupport.isMethodCacheSupported(request.getMethod())
                    ? CacheStatus.ForwardReason.BYPASS
                    : CacheStatus.ForwardReason.METHOD);
            return callBackend(requestCacheControl, target, cacheRequest, scope, chain);
        }

        final CacheMatch result = responseCache.match(target, cacheRequest);
        final CacheHit hit = result != null ? result.hit : null;
        final CacheHit root = result != null ? result.root : null;

        if (hit == null) {
            return handleCacheMiss(requestCacheControl, root, target, cacheRequest, scope, chain);
        }
        final ResponseCacheControl responseCacheControl = CacheControlHeaderParser.INSTANCE.parse(hit.entry);
        context.setResponseCacheControl(responseCacheControl);
        if (LOG.isDebugEnabled()) {
            LOG.debug("{} response cache control: {}", exchangeId, responseCacheControl);
        }
        return handleCacheHit(requestCacheControl, responseCacheControl, hit, target, cacheRequest, scope, chain);
    }

    private static ClassicHttpResponse convert(final SimpleHttpResponse cacheResponse) {
        if (cacheResponse == null) {
            return null;
        }
        final ClassicHttpResponse response = new BasicClassicHttpResponse(cacheResponse.getCode(), cacheResponse.getReasonPhrase());
        for (final Iterator<Header> it = cacheResponse.headerIterator(); it.hasNext(); ) {
            response.addHeader(it.next());
        }
        response.setVersion(cacheResponse.getVersion() != null ? cacheResponse.getVersion() : HttpVersion.DEFAULT);
        final SimpleBody body = cacheResponse.getBody();
        if (body != null) {
            final ContentType contentType = body.getContentType();
            final Header h = response.getFirstHeader(HttpHeaders.CONTENT_ENCODING);
            final String contentEncoding = h != null ? h.getValue() : null;
            if (body.isText()) {
                response.setEntity(new StringEntity(body.getBodyText(), contentType, contentEncoding, false));
            } else {
                response.setEntity(new ByteArrayEntity(body.getBodyBytes(), contentType, contentEncoding, false));
            }
        }
        return response;
    }

    SimpleHttpRequest prepareRequest(final ClassicHttpRequest request) throws IOException {
        final HttpEntity entity = request.getEntity();
        if (entity == null) {
            return SimpleRequestBuilder.copy(request).build();
        }
        // QUERY content must be read in full in order to determine the cache key
        if (Method.QUERY.isSame(request.getMethod())
                && entity.isRepeatable()
                && entity.getContentEncoding() == null
                && entity.getContentLength() <= MAX_BUFFERED_CONTENT_LENGTH) {
            // Read one byte past the limit in order to distinguish an at-limit body from an oversized one
            final byte[] content = EntityUtils.toByteArray(entity, MAX_BUFFERED_CONTENT_LENGTH + 1);
            if (content != null && content.length > MAX_BUFFERED_CONTENT_LENGTH) {
                return null;
            }
            final SimpleRequestBuilder builder = SimpleRequestBuilder.copy(request);
            if (content != null) {
                builder.setBody(content, ContentType.parseLenient(entity.getContentType()));
                if (entity.getContentType() != null) {
                    builder.setHeader(HttpHeaders.CONTENT_TYPE, entity.getContentType());
                }
            }
            return builder.build();
        }
        return null;
    }

    ClassicHttpResponse callBackend(
            final RequestCacheControl requestCacheControl,
            final HttpHost target,
            final SimpleHttpRequest request,
            final ExecChain.Scope scope,
            final ExecChain chain) throws IOException, HttpException {

        final String exchangeId = scope.exchangeId;
        final Instant requestDate = getCurrentDate();

        if (LOG.isDebugEnabled()) {
            LOG.debug("{} calling the backend", exchangeId);
        }
        final ClassicHttpResponse backendResponse = callChain(request, scope, chain);
        try {
            return handleBackendResponse(requestCacheControl, target, request, scope, requestDate, getCurrentDate(), backendResponse);
        } catch (final IOException | RuntimeException ex) {
            backendResponse.close();
            throw ex;
        }
    }

    ClassicHttpResponse callChain(
            final SimpleHttpRequest request,
            final ExecChain.Scope scope,
            final ExecChain chain) throws IOException, HttpException {
        final SimpleBody body = request.getBody();
        final HttpEntity entity;
        if (body != null) {
            if (body.isText()) {
                entity = new StringEntity(body.getBodyText(), body.getContentType());
            } else {
                entity = new ByteArrayEntity(body.getBodyBytes(), body.getContentType());
            }
        } else {
            entity = null;
        }
        final ClassicHttpRequest backendRequest = ClassicRequestBuilder.copy(request)
                .setEntity(entity)
                .build();
        return chain.proceed(backendRequest, scope);
    }

    private ClassicHttpResponse handleCacheHit(
            final RequestCacheControl requestCacheControl,
            final ResponseCacheControl responseCacheControl,
            final CacheHit hit,
            final HttpHost target,
            final SimpleHttpRequest request,
            final ExecChain.Scope scope,
            final ExecChain chain) throws IOException, HttpException {
        final String exchangeId = scope.exchangeId;
        final HttpCacheContext context = HttpCacheContext.cast(scope.clientContext);

        if (LOG.isDebugEnabled()) {
            LOG.debug("{} cache hit: {} {}", exchangeId, request.getMethod(), request.getRequestUri());
        }

        cacheHits.getAndIncrement();

        final Instant now = getCurrentDate();

        final CacheSuitability cacheSuitability = suitabilityChecker.assessSuitability(requestCacheControl, responseCacheControl, request, hit.entry, now);
        if (LOG.isDebugEnabled()) {
            LOG.debug("{} cache suitability: {}", exchangeId, cacheSuitability);
        }
        if (cacheSuitability == CacheSuitability.FRESH || cacheSuitability == CacheSuitability.FRESH_ENOUGH) {
            if (LOG.isDebugEnabled()) {
                LOG.debug("{} cache hit is fresh enough", exchangeId);
            }
            try {
                final SimpleHttpResponse cacheResponse = generateCachedResponse(request, hit.entry, now);
                context.setCacheEntry(hit.entry);
                cacheStatus(context).hit();
                return convert(cacheResponse);
            } catch (final ResourceIOException ex) {
                if (requestCacheControl.isOnlyIfCached()) {
                    if (LOG.isDebugEnabled()) {
                        LOG.debug("{} request marked only-if-cached", exchangeId);
                    }
                    cacheStatus(context).suppress();
                    return convert(generateGatewayTimeout());
                }
                cacheStatus(context).fail();
                return callChain(request, scope, chain);
            }
        }
        if (requestCacheControl.isOnlyIfCached()) {
            if (LOG.isDebugEnabled()) {
                LOG.debug("{} cache entry not is not fresh and only-if-cached requested", exchangeId);
            }
            cacheStatus(context).suppress();
            return convert(generateGatewayTimeout());
        } else if (cacheSuitability == CacheSuitability.MISMATCH) {
            if (LOG.isDebugEnabled()) {
                LOG.debug("{} cache entry does not match the request; calling backend", exchangeId);
            }
            return callBackend(requestCacheControl, target, request, scope, chain);
        } else if (hit.entry.getStatus() == HttpStatus.SC_NOT_MODIFIED && !suitabilityChecker.isConditional(request)) {
            if (LOG.isDebugEnabled()) {
                LOG.debug("{} non-modified cache entry does not match the non-conditional request; calling backend", exchangeId);
            }
            return callBackend(requestCacheControl, target, request, scope, chain);
        } else if (cacheSuitability == CacheSuitability.REVALIDATION_REQUIRED) {
            if (LOG.isDebugEnabled()) {
                LOG.debug("{} revalidation required; revalidating cache entry", exchangeId);
            }
            // fwd=request only when a still-fresh stored response could not be used because of
            // request semantics; a stale entry that must be revalidated is fwd=stale.
            final boolean stale = validityPolicy.getCurrentAge(hit.entry, now)
                    .compareTo(validityPolicy.getFreshnessLifetime(responseCacheControl, hit.entry)) >= 0;
            final boolean requestForced = requestCacheControl.isNoCache()
                    || requestCacheControl.getMaxAge() >= 0
                    || requestCacheControl.getMinFresh() >= 0;
            cacheStatus(context).forward(!stale && requestForced
                    ? CacheStatus.ForwardReason.REQUEST
                    : CacheStatus.ForwardReason.STALE);
            return revalidateCacheEntryWithoutFallback(requestCacheControl, responseCacheControl, hit, target, request, scope, chain);
        } else if (cacheSuitability == CacheSuitability.STALE_WHILE_REVALIDATED) {
            if (cacheRevalidator != null) {
                if (LOG.isDebugEnabled()) {
                    LOG.debug("{} serving stale with asynchronous revalidation", exchangeId);
                }
                final String revalidationExchangeId = ExecSupport.getNextExchangeId();
                context.setExchangeId(revalidationExchangeId);
                final ExecChain.Scope fork = new ExecChain.Scope(
                        revalidationExchangeId,
                        scope.route,
                        ClassicRequestBuilder.copy(scope.originalRequest).build(),
                        scope.execRuntime.fork(null),
                        createRevalidationContext(context));
                if (LOG.isDebugEnabled()) {
                    LOG.debug("{} starting asynchronous revalidation exchange {}", exchangeId, revalidationExchangeId);
                }
                cacheRevalidator.revalidateCacheEntry(
                        hit.getEntryKey(),
                        () -> revalidateCacheEntry(requestCacheControl, responseCacheControl, hit, target, request, fork, chain));
                final SimpleHttpResponse cacheResponse = responseGenerator.generateResponse(request, hit.entry);
                context.setCacheEntry(hit.entry);
                cacheStatus(context).hit();
                cacheStatus(context).moduleResponse();
                return convert(cacheResponse);
            }
            if (LOG.isDebugEnabled()) {
                LOG.debug("{} revalidating stale cache entry (asynchronous revalidation disabled)", exchangeId);
            }
            return revalidateCacheEntryWithFallback(requestCacheControl, responseCacheControl, hit, target, request, scope, chain);
        } else if (cacheSuitability == CacheSuitability.STALE) {
            if (LOG.isDebugEnabled()) {
                LOG.debug("{} revalidating stale cache entry", exchangeId);
            }
            return revalidateCacheEntryWithFallback(requestCacheControl, responseCacheControl, hit, target, request, scope, chain);
        } else {
            if (LOG.isDebugEnabled()) {
                LOG.debug("{} cache entry not usable; calling backend", exchangeId);
            }
            return callBackend(requestCacheControl, target, request, scope, chain);
        }
    }

    ClassicHttpResponse revalidateCacheEntry(
            final RequestCacheControl requestCacheControl,
            final ResponseCacheControl responseCacheControl,
            final CacheHit hit,
            final HttpHost target,
            final SimpleHttpRequest request,
            final ExecChain.Scope scope,
            final ExecChain chain) throws IOException, HttpException {
        final HttpCacheContext context = HttpCacheContext.cast(scope.clientContext);
        Instant requestDate = getCurrentDate();
        final SimpleHttpRequest conditional = conditionalRequestBuilder.makeConditional(responseCacheControl, request, hit.entry);

        ClassicHttpResponse backendResponse = callChain(conditional, scope, chain);
        try {
            Instant responseDate = getCurrentDate();

            if (HttpCacheEntry.isNewer(hit.entry, backendResponse)) {
                backendResponse.close();

                final SimpleHttpRequest unconditional = conditionalRequestBuilder.makeUnconditional(request);
                requestDate = getCurrentDate();
                backendResponse = callChain(unconditional, scope, chain);
                responseDate = getCurrentDate();
            }

            final int statusCode = backendResponse.getCode();
            if (statusCode == HttpStatus.SC_NOT_MODIFIED || statusCode == HttpStatus.SC_OK) {
                cacheStatus(context).forwardStatus(statusCode);
                cacheUpdates.getAndIncrement();
            }
            if (statusCode == HttpStatus.SC_NOT_MODIFIED) {
                final CacheHit updated = responseCache.update(hit, target, request, backendResponse, requestDate, responseDate);
                final SimpleHttpResponse cacheResponse = generateCachedResponse(request, updated.entry, responseDate);
                context.setCacheEntry(updated.entry);
                return convert(cacheResponse);
            }
            return handleBackendResponse(requestCacheControl, target, conditional, scope, requestDate, responseDate, backendResponse);
        } catch (final IOException | RuntimeException ex) {
            backendResponse.close();
            throw ex;
        }
    }

    ClassicHttpResponse revalidateCacheEntryWithoutFallback(
            final RequestCacheControl requestCacheControl,
            final ResponseCacheControl responseCacheControl,
            final CacheHit hit,
            final HttpHost target,
            final SimpleHttpRequest request,
            final ExecChain.Scope scope,
            final ExecChain chain) throws HttpException {
        final String exchangeId = scope.exchangeId;
        final HttpCacheContext context = HttpCacheContext.cast(scope.clientContext);
        try {
            return revalidateCacheEntry(requestCacheControl, responseCacheControl, hit, target, request, scope, chain);
        } catch (final IOException ex) {
            if (LOG.isDebugEnabled()) {
                LOG.debug("{} I/O error while revalidating cache entry", exchangeId, ex);
            }
            cacheStatus(context).suppress();
            return convert(generateGatewayTimeout());
        }
    }

    ClassicHttpResponse revalidateCacheEntryWithFallback(
            final RequestCacheControl requestCacheControl,
            final ResponseCacheControl responseCacheControl,
            final CacheHit hit,
            final HttpHost target,
            final SimpleHttpRequest request,
            final ExecChain.Scope scope,
            final ExecChain chain) throws HttpException, IOException {
        final String exchangeId = scope.exchangeId;
        final HttpCacheContext context = HttpCacheContext.cast(scope.clientContext);
        cacheStatus(context).forward(CacheStatus.ForwardReason.STALE);
        final ClassicHttpResponse response;
        try {
            response = revalidateCacheEntry(requestCacheControl, responseCacheControl, hit, target, request, scope, chain);
        } catch (final IOException ex) {
            if (LOG.isDebugEnabled()) {
                LOG.debug("{} I/O error while revalidating cache entry", exchangeId, ex);
            }
            if (suitabilityChecker.isSuitableIfError(requestCacheControl, responseCacheControl, hit.entry, getCurrentDate())) {
                if (LOG.isDebugEnabled()) {
                    LOG.debug("{} serving stale response due to IOException and stale-if-error enabled", exchangeId);
                }
                final SimpleHttpResponse cacheResponse = responseGenerator.generateResponse(request, hit.entry);
                context.setCacheEntry(hit.entry);
                cacheStatus(context).moduleResponse();
                return convert(cacheResponse);
            }
            cacheStatus(context).suppress();
            return convert(generateGatewayTimeout());
        }
        final int status = response.getCode();
        if (staleIfErrorAppliesTo(status) &&
                suitabilityChecker.isSuitableIfError(requestCacheControl, responseCacheControl, hit.entry, getCurrentDate())) {
            if (LOG.isDebugEnabled()) {
                LOG.debug("{} serving stale response due to {} status and stale-if-error enabled", exchangeId, status);
            }
            EntityUtils.consume(response.getEntity());
            cacheStatus(context).forwardStatus(status);
            cacheStatus(context).moduleResponse();
            final SimpleHttpResponse cacheResponse = responseGenerator.generateResponse(request, hit.entry);
            context.setCacheEntry(hit.entry);
            return convert(cacheResponse);
        }
        return response;
    }

    ClassicHttpResponse handleBackendResponse(
            final RequestCacheControl requestCacheControl,
            final HttpHost target,
            final SimpleHttpRequest request,
            final ExecChain.Scope scope,
            final Instant requestDate,
            final Instant responseDate,
            final ClassicHttpResponse backendResponse) throws IOException {
        final String exchangeId = scope.exchangeId;
        responseCache.evictInvalidatedEntries(target, request, backendResponse);
        if (isResponseTooBig(backendResponse.getEntity())) {
            if (LOG.isDebugEnabled()) {
                LOG.debug("{} backend response is known to be too big", exchangeId);
            }
            return backendResponse;
        }
        final HttpCacheContext context = HttpCacheContext.cast(scope.clientContext);
        final ResponseCacheControl responseCacheControl = CacheControlHeaderParser.INSTANCE.parse(backendResponse);
        context.setResponseCacheControl(responseCacheControl);
        final boolean cacheable = responseCachingPolicy.isResponseCacheable(
                requestCacheControl, responseCacheControl, request, backendResponse,
                isTargetAuthenticated(context, scope.route));
        if (cacheable) {
            storeRequestIfModifiedSinceFor304Response(request, backendResponse);
            if (LOG.isDebugEnabled()) {
                LOG.debug("{} caching backend response", exchangeId);
            }
            return cacheAndReturnResponse(target, request, scope, backendResponse, requestDate, responseDate);
        }
        if (LOG.isDebugEnabled()) {
            LOG.debug("{} backend response is not cacheable", exchangeId);
        }
        return backendResponse;
    }

    /**
     * Returns the match only if the entry can be used for the method of the request. An entry
     * stored for a HEAD request may have no content and cannot be used for a GET request.
     */
    private CacheHit usableHit(final CacheMatch result, final HttpRequest request) {
        final CacheHit hit = result != null ? result.hit : null;
        return hit != null && suitabilityChecker.requestMethodMatch(request, hit.entry) ? hit : null;
    }

    ClassicHttpResponse cacheAndReturnResponse(
            final HttpHost target,
            final SimpleHttpRequest request,
            final ExecChain.Scope scope,
            final ClassicHttpResponse backendResponse,
            final Instant requestSent,
            final Instant responseReceived) throws IOException {
        final String exchangeId = scope.exchangeId;
        final HttpCacheContext context = HttpCacheContext.cast(scope.clientContext);
        final int statusCode = backendResponse.getCode();
        // handle 304 Not Modified responses
        if (statusCode == HttpStatus.SC_NOT_MODIFIED) {
            final CacheMatch result = responseCache.match(target ,request);
            final CacheHit hit = usableHit(result, request);
            if (hit != null) {
                final CacheHit updated = responseCache.update(
                        hit,
                        target,
                        request,
                        backendResponse,
                        requestSent,
                        responseReceived);
                final SimpleHttpResponse cacheResponse = responseGenerator.generateResponse(request, updated.entry);
                context.setCacheEntry(hit.entry);
                return convert(cacheResponse);
            }
        }

        final ByteArrayBuffer buf;
        final HttpEntity entity = backendResponse.getEntity();
        if (entity != null) {
            buf = new ByteArrayBuffer(1024);
            final InputStream inStream = entity.getContent();
            final byte[] tmp = new byte[2048];
            long total = 0;
            int l;
            while ((l = inStream.read(tmp)) != -1) {
                buf.append(tmp, 0, l);
                total += l;
                if (total > cacheConfig.getMaxObjectSize()) {
                    if (LOG.isDebugEnabled()) {
                        LOG.debug("{} backend response content length exceeds maximum", exchangeId);
                    }
                    backendResponse.setEntity(new CombinedEntity(entity, buf));
                    return backendResponse;
                }
            }
        } else {
            buf = null;
        }
        backendResponse.close();

        CacheHit hit;
        if (cacheConfig.isFreshnessCheckEnabled() && statusCode != HttpStatus.SC_NOT_MODIFIED) {
            final CacheMatch result = responseCache.match(target ,request);
            hit = usableHit(result, request);
            if (HttpCacheEntry.isNewer(hit != null ? hit.entry : null, backendResponse)) {
                if (LOG.isDebugEnabled()) {
                    LOG.debug("{} backend already contains fresher cache entry", exchangeId);
                }
            } else {
                hit = responseCache.store(target, request, backendResponse, buf, requestSent, responseReceived);
                if (LOG.isDebugEnabled()) {
                    LOG.debug("{} backend response successfully cached", exchangeId);
                }
            }
        } else {
            hit = responseCache.store(target, request, backendResponse, buf, requestSent, responseReceived);
            if (LOG.isDebugEnabled()) {
                LOG.debug("{} backend response successfully cached (freshness check skipped)", exchangeId);
            }
        }
        final SimpleHttpResponse cacheResponse = responseGenerator.generateResponse(request, hit.entry);
        context.setCacheEntry(hit.entry);
        return convert(cacheResponse);
    }

    private ClassicHttpResponse handleCacheMiss(
            final RequestCacheControl requestCacheControl,
            final CacheHit partialMatch,
            final HttpHost target,
            final SimpleHttpRequest request,
            final ExecChain.Scope scope,
            final ExecChain chain) throws IOException, HttpException {
        final String exchangeId = scope.exchangeId;

        if (LOG.isDebugEnabled()) {
            LOG.debug("{} cache miss: {} {}", exchangeId, request.getMethod(), request.getRequestUri());
        }
        cacheMisses.getAndIncrement();

        final HttpCacheContext context = HttpCacheContext.cast(scope.clientContext);
        if (requestCacheControl.isOnlyIfCached()) {
            if (LOG.isDebugEnabled()) {
                LOG.debug("{} request marked only-if-cached", exchangeId);
            }
            cacheStatus(context).suppress();
            return convert(generateGatewayTimeout());
        }
        if (partialMatch != null && partialMatch.entry.hasVariants() && request.getBody() == null) {
            final List<CacheHit> variants = responseCache.getVariants(partialMatch);
            if (variants != null && !variants.isEmpty()) {
                return negotiateResponseFromVariants(requestCacheControl, target, request, scope, chain, variants);
            }
        }

        // A URI-level match that could not select a stored variant is a vary-miss; no match at all
        // is a uri-miss.
        cacheStatus(context).forward(partialMatch != null
                ? CacheStatus.ForwardReason.VARY_MISS
                : CacheStatus.ForwardReason.URI_MISS);
        return callBackend(requestCacheControl, target, request, scope, chain);
    }

    ClassicHttpResponse negotiateResponseFromVariants(
            final RequestCacheControl requestCacheControl,
            final HttpHost target,
            final SimpleHttpRequest request,
            final ExecChain.Scope scope,
            final ExecChain chain,
            final List<CacheHit> variants) throws IOException, HttpException {
        final String exchangeId = scope.exchangeId;
        cacheStatus(HttpCacheContext.cast(scope.clientContext)).forward(CacheStatus.ForwardReason.VARY_MISS);

        final Map<ETag, CacheHit> variantMap = new HashMap<>();
        for (final CacheHit variant : variants) {
            final ETag eTag = variant.entry.getETag();
            if (eTag != null && suitabilityChecker.requestMethodMatch(request, variant.entry)) {
                variantMap.put(eTag, variant);
            }
        }
        if (variantMap.isEmpty()) {
            return callBackend(requestCacheControl, target, request, scope, chain);
        }

        final SimpleHttpRequest conditional = conditionalRequestBuilder.makeConditionalRequestVariants(
                request,
                variantMap.keySet());

        final Instant requestDate = getCurrentDate();
        final ClassicHttpResponse backendResponse = callChain(conditional, scope, chain);
        try {
            final Instant responseDate = getCurrentDate();

            if (backendResponse.getCode() != HttpStatus.SC_NOT_MODIFIED) {
                return handleBackendResponse(requestCacheControl, target, request, scope, requestDate, responseDate, backendResponse);
            }
            // 304 response are not expected to have an enclosed content body, but still
            backendResponse.close();

            final ETag resultEtag = ETag.get(backendResponse);
            if (resultEtag == null) {
                if (LOG.isDebugEnabled()) {
                    LOG.debug("{} 304 response did not contain ETag", exchangeId);
                }
                return callBackend(requestCacheControl, target, request, scope, chain);
            }

            final CacheHit match = variantMap.get(resultEtag);
            if (match == null) {
                if (LOG.isDebugEnabled()) {
                    LOG.debug("{} 304 response did not contain ETag matching one sent in If-None-Match", exchangeId);
                }
                return callBackend(requestCacheControl, target, request, scope, chain);
            }

            if (HttpCacheEntry.isNewer(match.entry, backendResponse)) {
                final SimpleHttpRequest unconditional = conditionalRequestBuilder.makeUnconditional(request);
                return callBackend(requestCacheControl, target, unconditional, scope, chain);
            }

            final HttpCacheContext context = HttpCacheContext.cast(scope.clientContext);
            cacheUpdates.getAndIncrement();
            cacheStatus(context).forwardStatus(HttpStatus.SC_NOT_MODIFIED);

            final CacheHit hit = responseCache.storeFromNegotiated(match, target, request, backendResponse, requestDate, responseDate);
            final SimpleHttpResponse cacheResponse = generateCachedResponse(request, hit.entry, responseDate);
            context.setCacheEntry(hit.entry);
            return convert(cacheResponse);
        } catch (final IOException | RuntimeException ex) {
            backendResponse.close();
            throw ex;
        }
    }

}
