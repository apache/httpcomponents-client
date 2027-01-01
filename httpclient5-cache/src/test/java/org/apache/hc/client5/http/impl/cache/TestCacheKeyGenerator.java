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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

import org.apache.hc.client5.http.async.methods.SimpleHttpRequest;
import org.apache.hc.client5.http.async.methods.SimpleRequestBuilder;
import org.apache.hc.client5.http.cache.HttpCacheEntry;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.HttpHeaders;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.HttpRequest;
import org.apache.hc.core5.http.message.BasicHeader;
import org.apache.hc.core5.http.message.BasicHeaderIterator;
import org.apache.hc.core5.http.message.BasicHttpRequest;
import org.apache.hc.core5.http.support.BasicRequestBuilder;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@SuppressWarnings({"boxing","static-access"}) // this is test code
class TestCacheKeyGenerator {

    private CacheKeyGenerator extractor;

    private String generateKey(final HttpHost host, final HttpRequest req) {
        return extractor.generateKey(host, req, r -> null);
    }

    @BeforeEach
    void setUp() {
        extractor = CacheKeyGenerator.INSTANCE;
    }

    @Test
    void testExtractsUriFromAbsoluteUriInRequest() {
        final HttpHost host = new HttpHost("bar.example.com");
        final HttpRequest req = new HttpGet("http://foo.example.com/");
        Assertions.assertEquals("http://foo.example.com:80/", generateKey(host, req));
    }

    @Test
    void testGetURIWithDefaultPortAndScheme() {
        Assertions.assertEquals("http://www.comcast.net:80/", generateKey(
                new HttpHost("www.comcast.net"),
                new BasicHttpRequest("GET", "/")));

        Assertions.assertEquals("http://www.fancast.com:80/full_episodes", generateKey(
                new HttpHost("www.fancast.com"),
                new BasicHttpRequest("GET", "/full_episodes")));
    }

    @Test
    void testGetURIWithDifferentScheme() {
        Assertions.assertEquals("https://www.comcast.net:443/", generateKey(
                new HttpHost("https", "www.comcast.net", -1),
                new BasicHttpRequest("GET", "/")));

        Assertions.assertEquals("myhttp://www.fancast.com/full_episodes", generateKey(
                new HttpHost("myhttp", "www.fancast.com", -1),
                new BasicHttpRequest("GET", "/full_episodes")));
    }

    @Test
    void testGetURIWithDifferentPort() {
        Assertions.assertEquals("http://www.comcast.net:8080/", generateKey(
                new HttpHost("www.comcast.net", 8080),
                new BasicHttpRequest("GET", "/")));

        Assertions.assertEquals("http://www.fancast.com:9999/full_episodes", generateKey(
                new HttpHost("www.fancast.com", 9999),
                new BasicHttpRequest("GET", "/full_episodes")));
    }

    @Test
    void testGetURIWithDifferentPortAndScheme() {
        Assertions.assertEquals("https://www.comcast.net:8080/", generateKey(
                new HttpHost("https", "www.comcast.net", 8080),
                new BasicHttpRequest("GET", "/")));

        Assertions.assertEquals("myhttp://www.fancast.com:9999/full_episodes", generateKey(
                new HttpHost("myhttp", "www.fancast.com", 9999),
                new BasicHttpRequest("GET", "/full_episodes")));
    }

    @Test
    void testEmptyPortEquivalentToDefaultPortForHttp() {
        final HttpHost host1 = new HttpHost("foo.example.com:");
        final HttpHost host2 = new HttpHost("foo.example.com:80");
        final HttpRequest req = new BasicHttpRequest("GET", "/");
        Assertions.assertEquals(generateKey(host1, req), generateKey(host2, req));
    }

    @Test
    void testEmptyPortEquivalentToDefaultPortForHttps() {
        final HttpHost host1 = new HttpHost("https", "foo.example.com", -1);
        final HttpHost host2 = new HttpHost("https", "foo.example.com", 443);
        final HttpRequest req = new BasicHttpRequest("GET", "/");
        final String uri1 = generateKey(host1, req);
        final String uri2 = generateKey(host2, req);
        Assertions.assertEquals(uri1, uri2);
    }

    @Test
    void testEmptyPortEquivalentToDefaultPortForHttpsAbsoluteURI() {
        final HttpHost host = new HttpHost("https", "foo.example.com", -1);
        final HttpGet get1 = new HttpGet("https://bar.example.com:/");
        final HttpGet get2 = new HttpGet("https://bar.example.com:443/");
        final String uri1 = generateKey(host, get1);
        final String uri2 = generateKey(host, get2);
        Assertions.assertEquals(uri1, uri2);
    }

    @Test
    void testNotProvidedPortEquivalentToDefaultPortForHttpsAbsoluteURI() {
        final HttpHost host = new HttpHost("https", "foo.example.com", -1);
        final HttpGet get1 = new HttpGet("https://bar.example.com/");
        final HttpGet get2 = new HttpGet("https://bar.example.com:443/");
        final String uri1 = generateKey(host, get1);
        final String uri2 = generateKey(host, get2);
        Assertions.assertEquals(uri1, uri2);
    }

    @Test
    void testNotProvidedPortEquivalentToDefaultPortForHttp() {
        final HttpHost host1 = new HttpHost("foo.example.com");
        final HttpHost host2 = new HttpHost("foo.example.com:80");
        final HttpRequest req = new BasicHttpRequest("GET", "/");
        Assertions.assertEquals(generateKey(host1, req), generateKey(host2, req));
    }

    @Test
    void testHostNameComparisonsAreCaseInsensitive() {
        final HttpHost host1 = new HttpHost("foo.example.com");
        final HttpHost host2 = new HttpHost("FOO.EXAMPLE.COM");
        final HttpRequest req = new BasicHttpRequest("GET", "/");
        Assertions.assertEquals(generateKey(host1, req), generateKey(host2, req));
    }

    @Test
    void testSchemeNameComparisonsAreCaseInsensitive() {
        final HttpHost host1 = new HttpHost("http", "foo.example.com", -1);
        final HttpHost host2 = new HttpHost("HTTP", "foo.example.com", -1);
        final HttpRequest req = new BasicHttpRequest("GET", "/");
        Assertions.assertEquals(generateKey(host1, req), generateKey(host2, req));
    }

    @Test
    void testEmptyAbsPathIsEquivalentToSlash() {
        final HttpHost host = new HttpHost("foo.example.com");
        final HttpRequest req1 = new BasicHttpRequest("GET", "/");
        final HttpRequest req2 = new HttpGet("http://foo.example.com");
        Assertions.assertEquals(generateKey(host, req1), generateKey(host, req2));
    }

    @Test
    void testExtraDotSegmentsAreIgnored() {
        final HttpHost host = new HttpHost("foo.example.com");
        final HttpRequest req1 = new BasicHttpRequest("GET", "/");
        final HttpRequest req2 = new HttpGet("http://foo.example.com/./");
        Assertions.assertEquals(generateKey(host, req1), generateKey(host, req2));
    }

    @Test
    void testExtraDotDotSegmentsAreIgnored() {
        final HttpHost host = new HttpHost("foo.example.com");
        final HttpRequest req1 = new BasicHttpRequest("GET", "/");
        final HttpRequest req2 = new HttpGet("http://foo.example.com/.././../");
        Assertions.assertEquals(generateKey(host, req1), generateKey(host, req2));
    }

    @Test
    void testIntermidateDotDotSegementsAreEquivalent() {
        final HttpHost host = new HttpHost("foo.example.com");
        final HttpRequest req1 = new BasicHttpRequest("GET", "/home.html");
        final HttpRequest req2 = new BasicHttpRequest("GET", "/%7Esmith/../home.html");
        Assertions.assertEquals(generateKey(host, req1), generateKey(host, req2));
    }

    @Test
    void testIntermidateEncodedDotDotSegementsAreEquivalent() {
        final HttpHost host = new HttpHost("foo.example.com");
        final HttpRequest req1 = new BasicHttpRequest("GET", "/home.html");
        final HttpRequest req2 = new BasicHttpRequest("GET", "/%7Esmith/../home.html");
        Assertions.assertEquals(generateKey(host, req1), generateKey(host, req2));
    }

    @Test
    void testIntermidateDotSegementsAreEquivalent() {
        final HttpHost host = new HttpHost("foo.example.com");
        final HttpRequest req1 = new BasicHttpRequest("GET", "/~smith/home.html");
        final HttpRequest req2 = new BasicHttpRequest("GET", "/%7Esmith/./home.html");
        Assertions.assertEquals(generateKey(host, req1), generateKey(host, req2));
    }

    @Test
    void testEquivalentPathEncodingsAreEquivalent() {
        final HttpHost host = new HttpHost("foo.example.com");
        final HttpRequest req1 = new BasicHttpRequest("GET", "/~smith/home.html");
        final HttpRequest req2 = new BasicHttpRequest("GET", "/%7Esmith/home.html");
        Assertions.assertEquals(generateKey(host, req1), generateKey(host, req2));
    }

    @Test
    void testEquivalentExtraPathEncodingsAreEquivalent() {
        final HttpHost host = new HttpHost("foo.example.com");
        final HttpRequest req1 = new BasicHttpRequest("GET", "/~smith/home.html");
        final HttpRequest req2 = new BasicHttpRequest("GET", "/%7Esmith/home.html");
        Assertions.assertEquals(generateKey(host, req1), generateKey(host, req2));
    }

    @Test
    void testEquivalentExtraPathEncodingsWithPercentAreEquivalent() {
        final HttpHost host = new HttpHost("foo.example.com");
        final HttpRequest req1 = new BasicHttpRequest("GET", "/~smith/home%20folder.html");
        final HttpRequest req2 = new BasicHttpRequest("GET", "/%7Esmith/home%20folder.html");
        Assertions.assertEquals(generateKey(host, req1), generateKey(host, req2));
    }

    @Test
    void testGetURIWithQueryParameters() {
        Assertions.assertEquals("http://www.comcast.net:80/?foo=bar", generateKey(
                new HttpHost("http", "www.comcast.net", -1), new BasicHttpRequest("GET", "/?foo=bar")));
        Assertions.assertEquals("http://www.fancast.com:80/full_episodes?foo=bar", generateKey(
                new HttpHost("http", "www.fancast.com", -1), new BasicHttpRequest("GET",
                        "/full_episodes?foo=bar")));
    }

    @Test
    void testPlusAndEncodedPlusInQueryAreNotEquivalent() {
        final HttpHost host = new HttpHost("foo.example.com");
        final HttpRequest req1 = new BasicHttpRequest("GET", "/search?q=a+b");
        final HttpRequest req2 = new BasicHttpRequest("GET", "/search?q=a%2Bb");
        final HttpRequest req3 = new BasicHttpRequest("GET", "/search?q=a%20b");
        Assertions.assertNotEquals(generateKey(host, req1), generateKey(host, req2));
        Assertions.assertEquals(generateKey(host, req1), generateKey(host, req3));
    }

    @Test
    void testOctetsThatAreNotUtf8AreNotEquivalent() {
        final HttpHost host = new HttpHost("foo.example.com");
        final HttpRequest req1 = new BasicHttpRequest("GET", "/%E9?q=%C4%E3");
        final HttpRequest req2 = new BasicHttpRequest("GET", "/%E8?q=%C4%E3");
        final HttpRequest req3 = new BasicHttpRequest("GET", "/%E9?q=%BA%C3");
        Assertions.assertEquals("http://foo.example.com:80/%E9?q=%C4%E3", generateKey(host, req1));
        Assertions.assertEquals("http://foo.example.com:80/%E8?q=%C4%E3", generateKey(host, req2));
        Assertions.assertEquals("http://foo.example.com:80/%E9?q=%BA%C3", generateKey(host, req3));
    }

    @Test
    void testEncodingOfUtf8Octets() {
        final HttpHost host = new HttpHost("foo.example.com");
        final HttpRequest req = new BasicHttpRequest("GET", "/caf%c3%a9?q=%E2%82%AC");
        Assertions.assertEquals("http://foo.example.com:80/caf%C3%A9?q=%E2%82%AC", generateKey(host, req));
    }

    private static Iterator<Header> headers(final Header... headers) {
        return new BasicHeaderIterator(headers, null);
    }

    @Test
    void testNormalizeHeaderElements() {
        final List<String> tokens = new ArrayList<>();
        CacheKeyGenerator.normalizeElements(headers(
                new BasicHeader("Accept-Encoding", "gzip,zip,deflate")
        ), tokens::add);
        Assertions.assertEquals(Arrays.asList("deflate", "gzip", "zip"), tokens);

        tokens.clear();
        CacheKeyGenerator.normalizeElements(headers(
                new BasicHeader("Accept-Encoding", "  gZip  , Zip,  ,  ,  deflate  ")
        ), tokens::add);
        Assertions.assertEquals(Arrays.asList("deflate", "gzip", "zip"), tokens);

        tokens.clear();
        CacheKeyGenerator.normalizeElements(headers(
                new BasicHeader("Accept-Encoding", "gZip,Zip,,"),
                new BasicHeader("Accept-Encoding", "   gZip,Zip,,,"),
                new BasicHeader("Accept-Encoding", "gZip,  ,,,deflate")
        ), tokens::add);
        Assertions.assertEquals(Arrays.asList("deflate", "gzip", "zip"), tokens);

        tokens.clear();
        CacheKeyGenerator.normalizeElements(headers(
                new BasicHeader("Cookie", "name1 = value1 ;   p1 = v1 ; P2   = \"v2\""),
                new BasicHeader("Cookie", "name3;;;"),
                new BasicHeader("Cookie", "   name2 = \" value 2 \"   ; ; ; ,,,")
        ), tokens::add);
        Assertions.assertEquals(Arrays.asList("name1=value1;p1=v1;p2=v2", "name2=\" value 2 \"", "name3"), tokens);
    }

    @Test
    void testGetVariantKey() {
        final HttpRequest request = BasicRequestBuilder.get("/blah")
                .addHeader(HttpHeaders.USER_AGENT, "some-agent")
                .addHeader(HttpHeaders.ACCEPT_ENCODING, "gzip,zip")
                .addHeader(HttpHeaders.ACCEPT_ENCODING, "deflate")
                .build();

        Assertions.assertEquals("{user-agent=some-agent}",
                extractor.generateVariantKey(request, Collections.singletonList(HttpHeaders.USER_AGENT)));
        Assertions.assertEquals("{accept-encoding=deflate,gzip,zip}",
                extractor.generateVariantKey(request, Collections.singletonList(HttpHeaders.ACCEPT_ENCODING)));
        Assertions.assertEquals("{accept-encoding=deflate,gzip,zip&user-agent=some-agent}",
                extractor.generateVariantKey(request, Arrays.asList(HttpHeaders.USER_AGENT, HttpHeaders.ACCEPT_ENCODING)));
    }

    @Test
    void testGetVariantKeyInputNormalization() {
        final HttpRequest request = BasicRequestBuilder.get("/blah")
                .addHeader(HttpHeaders.USER_AGENT, "Some-Agent")
                .addHeader(HttpHeaders.ACCEPT_ENCODING, "gzip, ZIP,,")
                .addHeader(HttpHeaders.ACCEPT_ENCODING, "deflate")
                .build();

        Assertions.assertEquals("{user-agent=some-agent}",
                extractor.generateVariantKey(request, Collections.singletonList(HttpHeaders.USER_AGENT)));
        Assertions.assertEquals("{accept-encoding=deflate,gzip,zip}",
                extractor.generateVariantKey(request, Collections.singletonList(HttpHeaders.ACCEPT_ENCODING)));
        Assertions.assertEquals("{accept-encoding=deflate,gzip,zip&user-agent=some-agent}",
                extractor.generateVariantKey(request, Arrays.asList(HttpHeaders.USER_AGENT, HttpHeaders.ACCEPT_ENCODING)));
        Assertions.assertEquals("{accept-encoding=deflate,gzip,zip&user-agent=some-agent}",
                extractor.generateVariantKey(request, Arrays.asList(HttpHeaders.USER_AGENT, HttpHeaders.ACCEPT_ENCODING, "USER-AGENT", HttpHeaders.ACCEPT_ENCODING)));
    }

    private String userVariantKey(final String... values) {
        final BasicRequestBuilder builder = BasicRequestBuilder.get("/blah");
        for (final String value : values) {
            builder.addHeader("X-User", value);
        }
        return extractor.generateVariantKey(builder.build(), Collections.singletonList("X-User"));
    }

    @Test
    void testGetVariantKeyOtherHeadersAreNotNormalized() {
        Assertions.assertEquals("{x-user=Bob}", userVariantKey("Bob"));
        Assertions.assertEquals("{x-user=bob}", userVariantKey(" bob "));
        Assertions.assertEquals("{x-user=Ym9i%3D}", userVariantKey("Ym9i="));
        Assertions.assertEquals("{x-user=%3Dbob}", userVariantKey("=bob"));
        Assertions.assertEquals("{x-user=b%2C%20a}", userVariantKey("b, a"));
        Assertions.assertEquals("{x-user=b,a}", userVariantKey("b", "a"));
        Assertions.assertEquals("{x-user=}", userVariantKey());
    }

    @Test
    void testGetVariantKeyInputNormalizationReservedChars() {
        final HttpRequest request = BasicRequestBuilder.get("/blah")
                .addHeader(HttpHeaders.USER_AGENT, "*===some-agent===*")
                .build();

        Assertions.assertEquals("{user-agent=%2A%3D%3D%3Dsome-agent%3D%3D%3D%2A}",
                extractor.generateVariantKey(request, Collections.singletonList(HttpHeaders.USER_AGENT)));
    }

    @Test
    void testGetVariantKeyInputNoMatchingHeaders() {
        final HttpRequest request = BasicRequestBuilder.get("/blah")
                .build();

        Assertions.assertEquals("{accept-encoding=&user-agent=}",
                extractor.generateVariantKey(request, Arrays.asList(HttpHeaders.ACCEPT_ENCODING, HttpHeaders.USER_AGENT)));
    }

    @Test
    void testGetVariantKeyFromCachedResponse() {
        final HttpRequest request = BasicRequestBuilder.get("/blah")
                .addHeader("User-Agent", "agent1")
                .addHeader("Accept-Encoding", "text/plain")
                .build();

        final HttpCacheEntry entry1 = HttpTestUtils.makeCacheEntry();
        Assertions.assertNull(extractor.generateVariantKey(request, entry1));

        final HttpCacheEntry entry2 = HttpTestUtils.makeCacheEntry(
                new BasicHeader("Vary", "User-Agent, Accept-Encoding")
        );
        Assertions.assertEquals("{accept-encoding=text%2Fplain&user-agent=agent1}", extractor.generateVariantKey(request, entry2));
    }

    @Test
    void testVariantKeyDoesNotExposeSensitiveHeaders() {
        final HttpRequest request1 = BasicRequestBuilder.get("/blah")
                .addHeader("Accept-Encoding", "gzip")
                .addHeader("Cookie", "secret1")
                .addHeader(new BasicHeader("X-API-Key", "secret1", true))
                .build();
        final HttpRequest request2 = BasicRequestBuilder.get("/blah")
                .addHeader("Accept-Encoding", "gzip")
                .addHeader("Cookie", "secret1")
                .addHeader(new BasicHeader("X-API-Key", "secret2", true))
                .build();
        final List<String> variantNames = Arrays.asList("Accept-Encoding", "Cookie", "X-API-Key");

        final String key1 = extractor.generateVariantKey(request1, variantNames);
        Assertions.assertFalse(key1.contains("secret"));
        Assertions.assertTrue(key1.contains("accept-encoding=gzip"));
        Assertions.assertEquals(key1, extractor.generateVariantKey(request1, variantNames));
        Assertions.assertNotEquals(key1, extractor.generateVariantKey(request2, variantNames));
    }

    @Test
    void testQueryKeyIncorporatesRequestContent() {
        final HttpHost host = new HttpHost("foo.example.com");
        final SimpleHttpRequest query1 = SimpleRequestBuilder.query("http://foo.example.com/stuff")
                .setBody("select a", ContentType.TEXT_PLAIN)
                .setHeader(HttpHeaders.CONTENT_TYPE, ContentType.TEXT_PLAIN.toString())
                .build();
        final SimpleHttpRequest query2 = SimpleRequestBuilder.query("http://foo.example.com/stuff")
                .setBody("select b", ContentType.TEXT_PLAIN)
                .setHeader(HttpHeaders.CONTENT_TYPE, ContentType.TEXT_PLAIN.toString())
                .build();
        final SimpleHttpRequest query3 = SimpleRequestBuilder.query("http://foo.example.com/stuff")
                .setBody("select a", ContentType.TEXT_PLAIN)
                .setHeader(HttpHeaders.CONTENT_TYPE, ContentType.TEXT_PLAIN.toString())
                .build();

        Assertions.assertNotEquals(
                extractor.generateKey(host, query1, SimpleHttpRequest::getBodyBytes),
                extractor.generateKey(host, query2, SimpleHttpRequest::getBodyBytes));
        Assertions.assertEquals(
                extractor.generateKey(host, query1, SimpleHttpRequest::getBodyBytes),
                extractor.generateKey(host, query3, SimpleHttpRequest::getBodyBytes));
    }

    @Test
    void testQueryKeyIncorporatesContentType() {
        final HttpHost host = new HttpHost("foo.example.com");
        final SimpleHttpRequest query1 = SimpleRequestBuilder.query("http://foo.example.com/stuff")
                .setBody("select a", ContentType.TEXT_PLAIN)
                .setHeader(HttpHeaders.CONTENT_TYPE, ContentType.TEXT_PLAIN.toString())
                .build();
        final SimpleHttpRequest query2 = SimpleRequestBuilder.query("http://foo.example.com/stuff")
                .setBody("select a", ContentType.APPLICATION_JSON)
                .setHeader(HttpHeaders.CONTENT_TYPE, ContentType.APPLICATION_JSON.toString())
                .build();

        Assertions.assertNotEquals(
                extractor.generateKey(host, query1, SimpleHttpRequest::getBodyBytes),
                extractor.generateKey(host, query2, SimpleHttpRequest::getBodyBytes));
    }

    @Test
    void testQueryKeyDiffersFromUriKey() {
        final HttpHost host = new HttpHost("foo.example.com");
        final SimpleHttpRequest get = SimpleRequestBuilder.get("http://foo.example.com/stuff").build();
        final SimpleHttpRequest query = SimpleRequestBuilder.query("http://foo.example.com/stuff")
                .setBody("select a", ContentType.TEXT_PLAIN)
                .setHeader(HttpHeaders.CONTENT_TYPE, ContentType.TEXT_PLAIN.toString())
                .build();

        Assertions.assertNotEquals(
                extractor.generateKey(host, get, SimpleHttpRequest::getBodyBytes),
                extractor.generateKey(host, query, SimpleHttpRequest::getBodyBytes));
    }

    @Test
    void testQueryKeyWithoutContentMatchesUriKey() {
        final HttpHost host = new HttpHost("foo.example.com");
        final SimpleHttpRequest get = SimpleRequestBuilder.get("http://foo.example.com/stuff").build();
        final SimpleHttpRequest query = SimpleRequestBuilder.query("http://foo.example.com/stuff").build();

        Assertions.assertEquals(
                extractor.generateKey(host, get, SimpleHttpRequest::getBodyBytes),
                extractor.generateKey(host, query, SimpleHttpRequest::getBodyBytes));
    }

}
