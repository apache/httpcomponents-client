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


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.apache.hc.client5.http.HeadersMatcher;
import org.apache.hc.client5.http.async.methods.SimpleHttpRequest;
import org.apache.hc.client5.http.cache.HttpCacheEntry;
import org.apache.hc.client5.http.cache.HttpCacheStorageEntry;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.utils.DateUtils;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HttpHeaders;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.HttpRequest;
import org.apache.hc.core5.http.HttpResponse;
import org.apache.hc.core5.http.HttpStatus;
import org.apache.hc.core5.http.message.BasicHeader;
import org.apache.hc.core5.http.message.BasicHttpResponse;
import org.apache.hc.core5.net.URIBuilder;
import org.apache.hc.core5.util.ByteArrayBuffer;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class TestBasicHttpCache {

    private HttpHost host;
    private Instant now;
    private Instant tenSecondsAgo;
    private SimpleHttpCacheStorage backing;
    private CacheKeyGenerator keyGenerator;
    private BasicHttpCache impl;

    @BeforeEach
    void setUp() {
        host = new HttpHost("foo.example.com");
        now = Instant.now();
        tenSecondsAgo = now.minusSeconds(10);
        backing = Mockito.spy(new SimpleHttpCacheStorage());
        keyGenerator = CacheKeyGenerator.INSTANCE;
        impl = new BasicHttpCache(new HeapResourceFactory(), backing);
    }

    @Test
    void testGetCacheEntryReturnsNullOnCacheMiss() {
        final HttpHost host = new HttpHost("foo.example.com");
        final SimpleHttpRequest request = new SimpleHttpRequest("GET", "http://foo.example.com/bar");
        final CacheMatch result = impl.match(host, request);
        assertNull(result);
    }

    @Test
    void testGetCacheEntryFetchesFromCacheOnCacheHitIfNoVariants() {
        final HttpCacheEntry entry = HttpTestUtils.makeCacheEntry();
        assertFalse(entry.hasVariants());
        final HttpHost host = new HttpHost("foo.example.com");
        final SimpleHttpRequest request = new SimpleHttpRequest("GET", "http://foo.example.com/bar");

        final String key = keyGenerator.generateKey(host, request, SimpleHttpRequest::getBodyBytes);

        backing.map.put(key,entry);

        final CacheMatch result = impl.match(host, request);
        assertNotNull(result);
        assertNotNull(result.hit);
        assertSame(entry, result.hit.entry);
    }

    @Test
    void testStoreRetainsRequestContent() {
        final SimpleHttpRequest request = new SimpleHttpRequest("QUERY", "http://foo.example.com/bar");
        request.setBody("{\"criteria\":\"value\"}", ContentType.APPLICATION_JSON);

        final HttpResponse origResponse = new BasicHttpResponse(HttpStatus.SC_OK, "OK");
        origResponse.setHeader("Date", DateUtils.formatStandardDate(now));
        origResponse.setHeader("Cache-Control", "max-age=3600, public");

        final CacheHit hit = impl.store(host, request, origResponse, HttpTestUtils.makeRandomBuffer(128), now, now);
        Assertions.assertArrayEquals(request.getBodyBytes(), hit.entry.getRequestContent());
    }

    @Test
    void testGetCacheEntryReturnsNullIfNoVariantInCache() {
        final SimpleHttpRequest origRequest = new SimpleHttpRequest("GET", "http://foo.example.com/bar");
        origRequest.setHeader("Accept-Encoding","gzip");

        final ByteArrayBuffer buf = HttpTestUtils.makeRandomBuffer(128);
        final HttpResponse origResponse = new BasicHttpResponse(HttpStatus.SC_OK, "OK");
        origResponse.setHeader("Date", DateUtils.formatStandardDate(now));
        origResponse.setHeader("Cache-Control", "max-age=3600, public");
        origResponse.setHeader("ETag", "\"etag\"");
        origResponse.setHeader("Vary", "Accept-Encoding");
        origResponse.setHeader("Content-Encoding","gzip");

        impl.store(host, origRequest, origResponse, buf, now, now);

        final SimpleHttpRequest request = new SimpleHttpRequest("GET", "http://foo.example.com/bar");
        final CacheMatch result = impl.match(host, request);
        assertNotNull(result);
        assertNull(result.hit);
    }

    @Test
    void testGetCacheEntryReturnsVariantIfPresentInCache() {
        final SimpleHttpRequest origRequest = new SimpleHttpRequest("GET", "http://foo.example.com/bar");
        origRequest.setHeader("Accept-Encoding","gzip");

        final ByteArrayBuffer buf = HttpTestUtils.makeRandomBuffer(128);
        final HttpResponse origResponse = new BasicHttpResponse(HttpStatus.SC_OK, "OK");
        origResponse.setHeader("Date", DateUtils.formatStandardDate(now));
        origResponse.setHeader("Cache-Control", "max-age=3600, public");
        origResponse.setHeader("ETag", "\"etag\"");
        origResponse.setHeader("Vary", "Accept-Encoding");
        origResponse.setHeader("Content-Encoding","gzip");

        impl.store(host, origRequest, origResponse, buf, now, now);

        final SimpleHttpRequest request = new SimpleHttpRequest("GET", "http://foo.example.com/bar");
        request.setHeader("Accept-Encoding","gzip");
        final CacheMatch result = impl.match(host, request);
        assertNotNull(result);
        assertNotNull(result.hit);
    }

    @Test
    void testGetCacheEntryReturnsVariantWithMostRecentDateHeader() {
        final SimpleHttpRequest origRequest = new SimpleHttpRequest("GET", "http://foo.example.com/bar");
        origRequest.setHeader("Accept-Encoding", "gzip");

        final ByteArrayBuffer buf = HttpTestUtils.makeRandomBuffer(128);

        // Create two response variants with different Date headers
        final HttpResponse origResponse1 = new BasicHttpResponse(HttpStatus.SC_OK, "OK");
        origResponse1.setHeader(HttpHeaders.DATE, DateUtils.formatStandardDate(now.minusSeconds(3600)));
        origResponse1.setHeader(HttpHeaders.CACHE_CONTROL, "max-age=3600, public");
        origResponse1.setHeader(HttpHeaders.ETAG, "\"etag1\"");
        origResponse1.setHeader(HttpHeaders.VARY, "Accept-Encoding");

        final HttpResponse origResponse2 = new BasicHttpResponse(HttpStatus.SC_OK, "OK");
        origResponse2.setHeader(HttpHeaders.DATE, DateUtils.formatStandardDate(now));
        origResponse2.setHeader(HttpHeaders.CACHE_CONTROL, "max-age=3600, public");
        origResponse2.setHeader(HttpHeaders.ETAG, "\"etag2\"");
        origResponse2.setHeader(HttpHeaders.VARY, "Accept-Encoding");

        // Store the two variants in cache
        impl.store(host, origRequest, origResponse1, buf, now, now);
        impl.store(host, origRequest, origResponse2, buf, now, now);

        final SimpleHttpRequest request = new SimpleHttpRequest("GET", "http://foo.example.com/bar");
        request.setHeader("Accept-Encoding", "gzip");
        final CacheMatch result = impl.match(host, request);
        assertNotNull(result);
        assertNotNull(result.hit);
        final HttpCacheEntry entry = result.hit.entry;
        assertNotNull(entry);

        // Retrieve the ETag header value from the original response and assert that
        // the returned cache entry has the same ETag value
        final String expectedEtag = origResponse2.getFirstHeader(HttpHeaders.ETAG).getValue();
        final String actualEtag = entry.getFirstHeader(HttpHeaders.ETAG).getValue();

        assertEquals(expectedEtag, actualEtag);
    }

    @Test
    void testGetVariantsRootNoVariants() {
        final HttpCacheEntry root = HttpTestUtils.makeCacheEntry();
        final List<CacheHit> variants = impl.getVariants(new CacheHit("root-key", root));

        assertNotNull(variants);
        assertEquals(0, variants.size());
    }

    @Test
    void testGetVariantsRootNonExistentVariants() {
        final Set<String> varinats = new HashSet<>();
        varinats.add("variant1");
        varinats.add("variant2");
        final HttpCacheEntry root = HttpTestUtils.makeCacheEntry(varinats);
        final List<CacheHit> variants = impl.getVariants(new CacheHit("root-key", root));

        assertNotNull(variants);
        assertEquals(0, variants.size());
    }

    @Test
    void testGetVariantCacheEntriesReturnsAllVariants() throws Exception {
        final HttpHost host = new HttpHost("foo.example.com");
        final URI uri = new URI("http://foo.example.com/bar");
        final SimpleHttpRequest req1 = new SimpleHttpRequest("GET", uri);
        req1.setHeader("Accept-Encoding", "gzip");

        final String rootKey = CacheKeyGenerator.INSTANCE.generateKey(uri);

        final HttpResponse resp1 = HttpTestUtils.make200Response();
        resp1.setHeader("Date", DateUtils.formatStandardDate(now));
        resp1.setHeader("Cache-Control", "max-age=3600, public");
        resp1.setHeader("ETag", "\"etag1\"");
        resp1.setHeader("Vary", "Accept-Encoding");
        resp1.setHeader("Content-Encoding","gzip");

        final SimpleHttpRequest req2 = new SimpleHttpRequest("GET", uri);
        req2.setHeader("Accept-Encoding", "identity");

        final HttpResponse resp2 = HttpTestUtils.make200Response();
        resp2.setHeader("Date", DateUtils.formatStandardDate(now));
        resp2.setHeader("Cache-Control", "max-age=3600, public");
        resp2.setHeader("ETag", "\"etag2\"");
        resp2.setHeader("Vary", "Accept-Encoding");
        resp2.setHeader("Content-Encoding","gzip");

        final CacheHit hit1 = impl.store(host, req1, resp1, null, now, now);
        final CacheHit hit2 = impl.store(host, req2, resp2, null, now, now);

        final Set<String> variants = new HashSet<>();
        variants.add("{accept-encoding=gzip}");
        variants.add("{accept-encoding=identity}");

        final Map<String, HttpCacheEntry> variantMap = impl.getVariants(new CacheHit(hit1.rootKey,
                        HttpTestUtils.makeCacheEntry(variants))).stream()
                .collect(Collectors.toMap(CacheHit::getEntryKey, e -> e.entry));

        assertNotNull(variantMap);
        assertEquals(2, variantMap.size());
        HttpCacheEntryMatcher.assertEquivalent(variantMap.get("{accept-encoding=gzip}" + rootKey), hit1.entry);
        HttpCacheEntryMatcher.assertEquivalent(variantMap.get("{accept-encoding=identity}" + rootKey), hit2.entry);
    }

    @Test
    void testUpdateCacheEntry() throws Exception {
        final HttpHost host = new HttpHost("foo.example.com");
        final URI uri = new URI("http://foo.example.com/bar");
        final SimpleHttpRequest req1 = new SimpleHttpRequest("GET", uri);

        final HttpResponse resp1 = HttpTestUtils.make200Response();
        resp1.setHeader("Date", DateUtils.formatStandardDate(tenSecondsAgo));
        resp1.setHeader("Cache-Control", "max-age=3600, public");
        resp1.setHeader("ETag", "\"etag1\"");
        resp1.setHeader("Content-Encoding","gzip");

        final HttpRequest revalidate = new HttpGet(uri);
        revalidate.setHeader("If-None-Match","\"etag1\"");

        final HttpResponse resp2 = HttpTestUtils.make304Response();
        resp2.setHeader("Date", DateUtils.formatStandardDate(now));
        resp2.setHeader("Cache-Control", "max-age=3600, public");

        final CacheHit hit1 = impl.store(host, req1, resp1, null, now, now);
        Assertions.assertNotNull(hit1);
        Assertions.assertEquals(1, backing.map.size());
        Assertions.assertSame(hit1.entry, backing.map.get(hit1.getEntryKey()));

        final CacheHit updated = impl.update(hit1, host, req1, resp2, now, now);
        Assertions.assertNotNull(updated);
        Assertions.assertEquals(1, backing.map.size());
        Assertions.assertSame(updated.entry, backing.map.get(hit1.getEntryKey()));

        HeadersMatcher.assertSame(
                updated.entry.getHeaders(),
                new BasicHeader("Server", "MockOrigin/1.0"),
                new BasicHeader("ETag", "\"etag1\""),
                new BasicHeader("Content-Encoding","gzip"),
                new BasicHeader("Date", DateUtils.formatStandardDate(now)),
                new BasicHeader("Cache-Control", "max-age=3600, public")
        );
    }

    @Test
    void testUpdateVariantCacheEntry() throws Exception {
        final HttpHost host = new HttpHost("foo.example.com");
        final URI uri = new URI("http://foo.example.com/bar");
        final SimpleHttpRequest req1 = new SimpleHttpRequest("GET", uri);
        req1.setHeader("User-Agent", "agent1");

        final HttpResponse resp1 = HttpTestUtils.make200Response();
        resp1.setHeader("Date", DateUtils.formatStandardDate(tenSecondsAgo));
        resp1.setHeader("Cache-Control", "max-age=3600, public");
        resp1.setHeader("ETag", "\"etag1\"");
        resp1.setHeader("Content-Encoding","gzip");
        resp1.setHeader("Vary", "User-Agent");

        final HttpRequest revalidate = new HttpGet(uri);
        revalidate.setHeader("If-None-Match","\"etag1\"");

        final HttpResponse resp2 = HttpTestUtils.make304Response();
        resp2.setHeader("Date", DateUtils.formatStandardDate(now));
        resp2.setHeader("Cache-Control", "max-age=3600, public");

        final CacheHit hit1 = impl.store(host, req1, resp1, null, now, now);
        Assertions.assertNotNull(hit1);
        Assertions.assertEquals(2, backing.map.size());
        Assertions.assertSame(hit1.entry, backing.map.get(hit1.getEntryKey()));

        final CacheHit updated = impl.update(hit1, host, req1, resp2, now, now);
        Assertions.assertNotNull(updated);
        Assertions.assertEquals(2, backing.map.size());
        Assertions.assertSame(updated.entry, backing.map.get(hit1.getEntryKey()));

        HeadersMatcher.assertSame(
                updated.entry.getHeaders(),
                new BasicHeader("Server", "MockOrigin/1.0"),
                new BasicHeader("ETag", "\"etag1\""),
                new BasicHeader("Content-Encoding","gzip"),
                new BasicHeader("Vary","User-Agent"),
                new BasicHeader("Date", DateUtils.formatStandardDate(now)),
                new BasicHeader("Cache-Control", "max-age=3600, public")
        );
    }

    @Test
    void testUpdateCacheEntryTurnsVariant() throws Exception {
        final HttpHost host = new HttpHost("foo.example.com");
        final URI uri = new URI("http://foo.example.com/bar");
        final SimpleHttpRequest req1 = new SimpleHttpRequest("GET", uri);
        req1.setHeader("User-Agent", "agent1");

        final HttpResponse resp1 = HttpTestUtils.make200Response();
        resp1.setHeader("Date", DateUtils.formatStandardDate(tenSecondsAgo));
        resp1.setHeader("Cache-Control", "max-age=3600, public");
        resp1.setHeader("ETag", "\"etag1\"");
        resp1.setHeader("Content-Encoding","gzip");

        final HttpRequest revalidate = new HttpGet(uri);
        revalidate.setHeader("If-None-Match","\"etag1\"");

        final HttpResponse resp2 = HttpTestUtils.make304Response();
        resp2.setHeader("Date", DateUtils.formatStandardDate(now));
        resp2.setHeader("Cache-Control", "max-age=3600, public");
        resp2.setHeader("Vary", "User-Agent");

        final CacheHit hit1 = impl.store(host, req1, resp1, null, now, now);
        Assertions.assertNotNull(hit1);
        Assertions.assertEquals(1, backing.map.size());
        Assertions.assertSame(hit1.entry, backing.map.get(hit1.getEntryKey()));

        final CacheHit updated = impl.update(hit1, host, req1, resp2, now, now);
        Assertions.assertNotNull(updated);
        Assertions.assertEquals(2, backing.map.size());

        HeadersMatcher.assertSame(
                updated.entry.getHeaders(),
                new BasicHeader("Server", "MockOrigin/1.0"),
                new BasicHeader("ETag", "\"etag1\""),
                new BasicHeader("Content-Encoding","gzip"),
                new BasicHeader("Date", DateUtils.formatStandardDate(now)),
                new BasicHeader("Cache-Control", "max-age=3600, public"),
                new BasicHeader("Vary","User-Agent")
        );
    }

    @Test
    void testStoreFromNegotiatedVariant() throws Exception {
        final HttpHost host = new HttpHost("foo.example.com");
        final URI uri = new URI("http://foo.example.com/bar");
        final SimpleHttpRequest req1 = new SimpleHttpRequest("GET", uri);
        req1.setHeader("User-Agent", "agent1");

        final HttpResponse resp1 = HttpTestUtils.make200Response();
        resp1.setHeader("Date", DateUtils.formatStandardDate(tenSecondsAgo));
        resp1.setHeader("Cache-Control", "max-age=3600, public");
        resp1.setHeader("ETag", "\"etag1\"");
        resp1.setHeader("Content-Encoding","gzip");
        resp1.setHeader("Vary", "User-Agent");

        final CacheHit hit1 = impl.store(host, req1, resp1, null, now, now);
        Assertions.assertNotNull(hit1);
        Assertions.assertEquals(2, backing.map.size());
        Assertions.assertSame(hit1.entry, backing.map.get(hit1.getEntryKey()));

        final SimpleHttpRequest req2 = new SimpleHttpRequest("GET", uri);
        req2.setHeader("User-Agent", "agent2");

        final HttpResponse resp2 = HttpTestUtils.make304Response();
        resp2.setHeader("Date", DateUtils.formatStandardDate(now));
        resp2.setHeader("Cache-Control", "max-age=3600, public");

        final CacheHit hit2 = impl.storeFromNegotiated(hit1, host, req2, resp2, now, now);
        Assertions.assertNotNull(hit2);
        Assertions.assertEquals(3, backing.map.size());

        HeadersMatcher.assertSame(
                hit2.entry.getHeaders(),
                new BasicHeader("Server", "MockOrigin/1.0"),
                new BasicHeader("ETag", "\"etag1\""),
                new BasicHeader("Content-Encoding","gzip"),
                new BasicHeader("Vary","User-Agent"),
                new BasicHeader("Date", DateUtils.formatStandardDate(now)),
                new BasicHeader("Cache-Control", "max-age=3600, public")
        );
    }

    @Test
    void testInvalidatesUnsafeRequests() throws Exception {
        final SimpleHttpRequest request = new SimpleHttpRequest( "POST","/path");
        final String key = keyGenerator.generateKey(host, request, SimpleHttpRequest::getBodyBytes);

        final HttpResponse response = HttpTestUtils.make200Response();

        backing.putEntry(key, HttpTestUtils.makeCacheEntry());

        impl.evictInvalidatedEntries(host, request, response);

        verify(backing).getEntry(key);
        verify(backing).removeEntry(key);

        Assertions.assertNull(backing.getEntry(key));
    }

    @Test
    void testDoesNotInvalidateSafeRequests() {
        final SimpleHttpRequest request1 = new SimpleHttpRequest( "GET","/");
        final HttpResponse response1 = HttpTestUtils.make200Response();

        impl.evictInvalidatedEntries(host, request1, response1);

        verifyNoMoreInteractions(backing);

        final SimpleHttpRequest request2 = new SimpleHttpRequest("HEAD","/");
        final HttpResponse response2 = HttpTestUtils.make200Response();
        impl.evictInvalidatedEntries(host, request2, response2);

        verifyNoMoreInteractions(backing);
    }

    @Test
    void testNegotiatedVariantDoesNotExposeSensitiveHeader() throws Exception {
        final SimpleHttpRequest request1 = new SimpleHttpRequest("GET", "http://foo.example.com/bar");
        request1.setHeader("X-API-Key", "public");

        final HttpResponse response1 = new BasicHttpResponse(HttpStatus.SC_OK, "OK");
        response1.setHeader("Date", DateUtils.formatStandardDate(tenSecondsAgo));
        response1.setHeader("Cache-Control", "max-age=3600, public");
        response1.setHeader("ETag", "\"etag1\"");
        response1.setHeader("Vary", "X-API-Key");
        final CacheHit hit = impl.store(host, request1, response1, HttpTestUtils.makeRandomBuffer(128), tenSecondsAgo, tenSecondsAgo);

        final SimpleHttpRequest request2 = new SimpleHttpRequest("GET", "http://foo.example.com/bar");
        request2.setHeader(new BasicHeader("X-API-Key", "super-secret", true));
        final HttpResponse response2 = new BasicHttpResponse(HttpStatus.SC_NOT_MODIFIED);
        response2.setHeader("Date", DateUtils.formatStandardDate(now));
        response2.setHeader("ETag", "\"etag1\"");
        impl.storeFromNegotiated(hit, host, request2, response2, now, now);

        for (final Map.Entry<String, HttpCacheEntry> e : backing.map.entrySet()) {
            final byte[] bytes = HttpByteArrayCacheEntrySerializer.INSTANCE.serialize(
                    new HttpCacheStorageEntry(e.getKey(), e.getValue()));
            assertFalse(new String(bytes, StandardCharsets.ISO_8859_1).contains("super-secret"));
        }
    }

    @Test
    void testInvalidatesUnsafeRequestsWithVariants() throws Exception {
        final SimpleHttpRequest request = new SimpleHttpRequest( "POST","/path");
        final String rootKey = keyGenerator.generateKey(host, request, SimpleHttpRequest::getBodyBytes);
        final Set<String> variants = new HashSet<>();
        variants.add("{var1}");
        variants.add("{var2}");
        final String variantKey1 = "{var1}" + rootKey;
        final String variantKey2 = "{var2}" + rootKey;

        final HttpResponse response = HttpTestUtils.make200Response();

        backing.putEntry(rootKey, HttpTestUtils.makeCacheEntry(variants));
        backing.putEntry(variantKey1, HttpTestUtils.makeCacheEntry());
        backing.putEntry(variantKey2, HttpTestUtils.makeCacheEntry());

        impl.evictInvalidatedEntries(host, request, response);

        verify(backing).getEntry(rootKey);
        verify(backing).removeEntry(rootKey);
        verify(backing).removeEntry(variantKey1);
        verify(backing).removeEntry(variantKey2);

        Assertions.assertNull(backing.getEntry(rootKey));
        Assertions.assertNull(backing.getEntry(variantKey1));
        Assertions.assertNull(backing.getEntry(variantKey2));
    }

    @Test
    void testInvalidateUriSpecifiedByContentLocationAndFresher() throws Exception {
        final SimpleHttpRequest request = new SimpleHttpRequest( "PUT", "/foo");
        final String rootKey = keyGenerator.generateKey(host, request, SimpleHttpRequest::getBodyBytes);
        final URI contentUri = new URIBuilder()
                .setHttpHost(host)
                .setPath("/bar")
                .build();
        final String contentKey = CacheKeyGenerator.INSTANCE.generateKey(contentUri);

        final HttpResponse response = HttpTestUtils.make200Response();
        response.setHeader("ETag","\"new-etag\"");
        response.setHeader("Date", DateUtils.formatStandardDate(now));
        response.setHeader("Content-Location", contentUri.toASCIIString());

        backing.putEntry(rootKey, HttpTestUtils.makeCacheEntry());
        backing.putEntry(contentKey, HttpTestUtils.makeCacheEntry(
                new BasicHeader("Date", DateUtils.formatStandardDate(tenSecondsAgo)),
                new BasicHeader("ETag", "\"old-etag\"")
        ));

        impl.evictInvalidatedEntries(host, request, response);

        verify(backing).getEntry(rootKey);
        verify(backing).removeEntry(rootKey);
        verify(backing).getEntry(contentKey);
        verify(backing).removeEntry(contentKey);
    }

    @Test
    void testInvalidateUriSpecifiedByLocationAndFresher() throws Exception {
        final SimpleHttpRequest request = new SimpleHttpRequest( "PUT", "/foo");
        final String rootKey = keyGenerator.generateKey(host, request, SimpleHttpRequest::getBodyBytes);
        final URI contentUri = new URIBuilder()
                .setHttpHost(host)
                .setPath("/bar")
                .build();
        final String contentKey = CacheKeyGenerator.INSTANCE.generateKey(contentUri);

        final HttpResponse response = HttpTestUtils.make200Response();
        response.setHeader("ETag","\"new-etag\"");
        response.setHeader("Date", DateUtils.formatStandardDate(now));
        response.setHeader("Location", contentUri.toASCIIString());

        backing.putEntry(rootKey, HttpTestUtils.makeCacheEntry());
        backing.putEntry(contentKey, HttpTestUtils.makeCacheEntry(
                new BasicHeader("Date", DateUtils.formatStandardDate(tenSecondsAgo)),
                new BasicHeader("ETag", "\"old-etag\"")
        ));

        impl.evictInvalidatedEntries(host, request, response);

        verify(backing).getEntry(rootKey);
        verify(backing).removeEntry(rootKey);
        verify(backing).getEntry(contentKey);
        verify(backing).removeEntry(contentKey);
    }

    @Test
    void testDoesNotInvalidateForUnsuccessfulResponse() throws Exception {
        final SimpleHttpRequest request = new SimpleHttpRequest( "PUT", "/foo");
        final URI contentUri = new URIBuilder()
                .setHttpHost(host)
                .setPath("/bar")
                .build();
        final HttpResponse response = HttpTestUtils.make500Response();
        response.setHeader("ETag","\"new-etag\"");
        response.setHeader("Date", DateUtils.formatStandardDate(now));
        response.setHeader("Content-Location", contentUri.toASCIIString());

        impl.evictInvalidatedEntries(host, request, response);

        verifyNoMoreInteractions(backing);
    }

    @Test
    void testInvalidateUriSpecifiedByContentLocationNonCanonical() throws Exception {
        final SimpleHttpRequest request = new SimpleHttpRequest( "PUT", "/foo");
        final String rootKey = keyGenerator.generateKey(host, request, SimpleHttpRequest::getBodyBytes);
        final URI contentUri = new URIBuilder()
                .setHttpHost(host)
                .setPath("/bar")
                .build();
        final String contentKey = CacheKeyGenerator.INSTANCE.generateKey(contentUri);

        final HttpResponse response = HttpTestUtils.make200Response();
        response.setHeader("ETag","\"new-etag\"");
        response.setHeader("Date", DateUtils.formatStandardDate(now));

        response.setHeader("Content-Location", contentUri.toASCIIString());

        backing.putEntry(rootKey, HttpTestUtils.makeCacheEntry());

        backing.putEntry(contentKey, HttpTestUtils.makeCacheEntry(
                new BasicHeader("Date", DateUtils.formatStandardDate(tenSecondsAgo)),
                new BasicHeader("ETag", "\"old-etag\"")));

        impl.evictInvalidatedEntries(host, request, response);

        verify(backing).getEntry(rootKey);
        verify(backing).removeEntry(rootKey);
        verify(backing).getEntry(contentKey);
        verify(backing).removeEntry(contentKey);
        Assertions.assertNull(backing.getEntry(rootKey));
        Assertions.assertNull(backing.getEntry(contentKey));
    }

    @Test
    void testInvalidateUriSpecifiedByContentLocationRelative() throws Exception {
        final SimpleHttpRequest request = new SimpleHttpRequest( "PUT", "/foo");
        final String rootKey = keyGenerator.generateKey(host, request, SimpleHttpRequest::getBodyBytes);
        final URI contentUri = new URIBuilder()
                .setHttpHost(host)
                .setPath("/bar")
                .build();
        final String contentKey = CacheKeyGenerator.INSTANCE.generateKey(contentUri);

        final HttpResponse response = HttpTestUtils.make200Response();
        response.setHeader("ETag","\"new-etag\"");
        response.setHeader("Date", DateUtils.formatStandardDate(now));

        response.setHeader("Content-Location", "/bar");

        backing.putEntry(rootKey, HttpTestUtils.makeCacheEntry());

        backing.putEntry(contentKey, HttpTestUtils.makeCacheEntry(
                new BasicHeader("Date", DateUtils.formatStandardDate(tenSecondsAgo)),
                new BasicHeader("ETag", "\"old-etag\"")));

        impl.evictInvalidatedEntries(host, request, response);

        verify(backing).getEntry(rootKey);
        verify(backing).removeEntry(rootKey);
        verify(backing).getEntry(contentKey);
        verify(backing).removeEntry(contentKey);
        Assertions.assertNull(backing.getEntry(rootKey));
        Assertions.assertNull(backing.getEntry(contentKey));
    }

    @Test
    void testDoesNotInvalidateUriSpecifiedByContentLocationOtherOrigin() throws Exception {
        final SimpleHttpRequest request = new SimpleHttpRequest( "PUT", "/");
        final URI contentUri = new URIBuilder()
                .setHost("bar.example.com")
                .setPath("/")
                .build();
        final String contentKey = CacheKeyGenerator.INSTANCE.generateKey(contentUri);

        final HttpResponse response = HttpTestUtils.make200Response();
        response.setHeader("ETag","\"new-etag\"");
        response.setHeader("Date", DateUtils.formatStandardDate(now));
        response.setHeader("Content-Location", contentUri.toASCIIString());

        backing.putEntry(contentKey, HttpTestUtils.makeCacheEntry());

        impl.evictInvalidatedEntries(host, request, response);

        verify(backing, Mockito.never()).getEntry(contentKey);
        verify(backing, Mockito.never()).removeEntry(contentKey);
    }

    @Test
    void testDoesNotInvalidateUriSpecifiedByContentLocationIfEtagsMatch() throws Exception {
        final SimpleHttpRequest request = new SimpleHttpRequest( "PUT", "/foo");
        final URI contentUri = new URIBuilder()
                .setHttpHost(host)
                .setPath("/bar")
                .build();
        final String contentKey = CacheKeyGenerator.INSTANCE.generateKey(contentUri);

        final HttpResponse response = HttpTestUtils.make200Response();
        response.setHeader("ETag","\"same-etag\"");
        response.setHeader("Date", DateUtils.formatStandardDate(now));
        response.setHeader("Content-Location", contentUri.toASCIIString());

        backing.putEntry(contentKey, HttpTestUtils.makeCacheEntry(
                new BasicHeader("Date", DateUtils.formatStandardDate(tenSecondsAgo)),
                new BasicHeader("ETag", "\"same-etag\"")));

        impl.evictInvalidatedEntries(host, request, response);

        verify(backing).getEntry(contentKey);
        verify(backing, Mockito.never()).removeEntry(contentKey);
    }

    @Test
    void testDoesNotInvalidateUriSpecifiedByContentLocationIfOlder() throws Exception {
        final SimpleHttpRequest request = new SimpleHttpRequest( "PUT", "/foo");
        final URI contentUri = new URIBuilder()
                .setHttpHost(host)
                .setPath("/bar")
                .build();
        final String contentKey = CacheKeyGenerator.INSTANCE.generateKey(contentUri);

        final HttpResponse response = HttpTestUtils.make200Response();
        response.setHeader("ETag","\"new-etag\"");
        response.setHeader("Date", DateUtils.formatStandardDate(tenSecondsAgo));
        response.setHeader("Content-Location", contentUri.toASCIIString());

        backing.putEntry(contentKey, HttpTestUtils.makeCacheEntry(
                new BasicHeader("Date", DateUtils.formatStandardDate(now)),
                new BasicHeader("ETag", "\"old-etag\"")));

        impl.evictInvalidatedEntries(host, request, response);

        verify(backing).getEntry(contentKey);
        verify(backing, Mockito.never()).removeEntry(contentKey);
    }

    @Test
    void testDoesNotInvalidateUriSpecifiedByContentLocationIfResponseHasNoEtag() throws Exception {
        final SimpleHttpRequest request = new SimpleHttpRequest( "PUT", "/foo");
        final URI contentUri = new URIBuilder()
                .setHttpHost(host)
                .setPath("/bar")
                .build();
        final String contentKey = CacheKeyGenerator.INSTANCE.generateKey(contentUri);

        final HttpResponse response = HttpTestUtils.make200Response();
        response.removeHeaders("ETag");
        response.setHeader("Date", DateUtils.formatStandardDate(now));
        response.setHeader("Content-Location", contentUri.toASCIIString());

        backing.putEntry(contentKey, HttpTestUtils.makeCacheEntry(
                new BasicHeader("Date", DateUtils.formatStandardDate(tenSecondsAgo)),
                new BasicHeader("ETag", "\"old-etag\"")));

        impl.evictInvalidatedEntries(host, request, response);

        verify(backing).getEntry(contentKey);
        verify(backing, Mockito.never()).removeEntry(contentKey);
    }

    @Test
    void testDoesNotInvalidateUriSpecifiedByContentLocationIfEntryHasNoEtag() throws Exception {
        final SimpleHttpRequest request = new SimpleHttpRequest( "PUT", "/foo");
        final URI contentUri = new URIBuilder()
                .setHttpHost(host)
                .setPath("/bar")
                .build();
        final String contentKey = CacheKeyGenerator.INSTANCE.generateKey(contentUri);

        final HttpResponse response = HttpTestUtils.make200Response();
        response.setHeader("ETag", "\"some-etag\"");
        response.setHeader("Date", DateUtils.formatStandardDate(now));
        response.setHeader("Content-Location", contentUri.toASCIIString());

        backing.putEntry(contentKey, HttpTestUtils.makeCacheEntry(
                new BasicHeader("Date", DateUtils.formatStandardDate(tenSecondsAgo))));

        impl.evictInvalidatedEntries(host, request, response);

        verify(backing).getEntry(contentKey);
        verify(backing, Mockito.never()).removeEntry(contentKey);
    }

    @Test
    void testInvalidatesUriSpecifiedByContentLocationIfResponseHasNoDate() throws Exception {
        final SimpleHttpRequest request = new SimpleHttpRequest( "PUT", "/foo");
        final URI contentUri = new URIBuilder()
                .setHttpHost(host)
                .setPath("/bar")
                .build();
        final String contentKey = CacheKeyGenerator.INSTANCE.generateKey(contentUri);

        final HttpResponse response = HttpTestUtils.make200Response();
        response.setHeader("ETag", "\"new-etag\"");
        response.removeHeaders("Date");
        response.setHeader("Content-Location", contentUri.toASCIIString());

        backing.putEntry(contentKey, HttpTestUtils.makeCacheEntry(
                new BasicHeader("ETag", "\"old-etag\""),
                new BasicHeader("Date", DateUtils.formatStandardDate(tenSecondsAgo))));

        impl.evictInvalidatedEntries(host, request, response);

        verify(backing).getEntry(contentKey);
        verify(backing).removeEntry(contentKey);
    }

    @Test
    void testInvalidatesUriSpecifiedByContentLocationIfEntryHasNoDate() throws Exception {
        final SimpleHttpRequest request = new SimpleHttpRequest( "PUT", "/foo");
        final URI contentUri = new URIBuilder()
                .setHttpHost(host)
                .setPath("/bar")
                .build();
        final String contentKey = CacheKeyGenerator.INSTANCE.generateKey(contentUri);

        final HttpResponse response = HttpTestUtils.make200Response();
        response.setHeader("ETag","\"new-etag\"");
        response.setHeader("Date", DateUtils.formatStandardDate(now));
        response.setHeader("Content-Location", contentUri.toASCIIString());

        backing.putEntry(contentKey, HttpTestUtils.makeCacheEntry(
                new BasicHeader("ETag", "\"old-etag\"")));

        impl.evictInvalidatedEntries(host, request, response);

        verify(backing).getEntry(contentKey);
        verify(backing).removeEntry(contentKey);
    }

    @Test
    void testInvalidatesUriSpecifiedByContentLocationIfResponseHasMalformedDate() throws Exception {
        final SimpleHttpRequest request = new SimpleHttpRequest( "PUT", "/foo");
        final URI contentUri = new URIBuilder()
                .setHttpHost(host)
                .setPath("/bar")
                .build();
        final String contentKey = CacheKeyGenerator.INSTANCE.generateKey(contentUri);

        final HttpResponse response = HttpTestUtils.make200Response();
        response.setHeader("ETag","\"new-etag\"");
        response.setHeader("Date", "huh?");
        response.setHeader("Content-Location", contentUri.toASCIIString());

        backing.putEntry(contentKey, HttpTestUtils.makeCacheEntry(
                new BasicHeader("ETag", "\"old-etag\""),
                new BasicHeader("Date", DateUtils.formatStandardDate(tenSecondsAgo))));

        impl.evictInvalidatedEntries(host, request, response);

        verify(backing).getEntry(contentKey);
        verify(backing).removeEntry(contentKey);
    }

    @Test
    void testInvalidatesUriSpecifiedByContentLocationIfEntryHasMalformedDate() throws Exception {
        final SimpleHttpRequest request = new SimpleHttpRequest( "PUT", "/foo");
        final URI contentUri = new URIBuilder()
                .setHttpHost(host)
                .setPath("/bar")
                .build();
        final String contentKey = CacheKeyGenerator.INSTANCE.generateKey(contentUri);

        final HttpResponse response = HttpTestUtils.make200Response();
        response.setHeader("ETag","\"new-etag\"");
        response.setHeader("Date", DateUtils.formatStandardDate(now));
        response.setHeader("Content-Location", contentUri.toASCIIString());

        backing.putEntry(contentKey, HttpTestUtils.makeCacheEntry(
                new BasicHeader("ETag", "\"old-etag\""),
                new BasicHeader("Date", "huh?")));

        impl.evictInvalidatedEntries(host, request, response);

        verify(backing).getEntry(contentKey);
        verify(backing).removeEntry(contentKey);
    }

}
