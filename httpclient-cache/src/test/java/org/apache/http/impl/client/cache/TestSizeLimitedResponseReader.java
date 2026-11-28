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
package org.apache.http.impl.client.cache;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicBoolean;

import org.apache.http.HttpEntity;
import org.apache.http.HttpRequest;
import org.apache.http.HttpResponse;
import org.apache.http.HttpStatus;
import org.apache.http.HttpVersion;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.entity.ByteArrayEntity;
import org.apache.http.entity.StringEntity;
import org.apache.http.message.BasicHttpResponse;
import org.apache.http.util.EntityUtils;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TestSizeLimitedResponseReader {

    private static final long MAX_SIZE = 4;

    private HttpRequest request;
    private SizeLimitedResponseReader impl;

    @BeforeEach
    void setUp() {
        request = new HttpGet("http://foo.example.com/bar");
    }

    @Test
    void testLargeResponseIsTooLarge() throws Exception {
        final byte[] buf = new byte[] { 1, 2, 3, 4, 5 };
        final CloseableHttpResponse response = make200Response(buf);

        impl = new SizeLimitedResponseReader(new HeapResourceFactory(), MAX_SIZE, request, response);

        impl.readResponse();
        final boolean tooLarge = impl.isLimitReached();
        final HttpResponse result = impl.getReconstructedResponse();
        final byte[] body = EntityUtils.toByteArray(result.getEntity());

        Assertions.assertTrue(tooLarge);
        Assertions.assertArrayEquals(buf, body);
    }

    @Test
    void testExactSizeResponseIsNotTooLarge() throws Exception {
        final byte[] buf = new byte[] { 1, 2, 3, 4 };
        final CloseableHttpResponse response = make200Response(buf);

        impl = new SizeLimitedResponseReader(new HeapResourceFactory(), MAX_SIZE, request, response);

        impl.readResponse();
        final boolean tooLarge = impl.isLimitReached();
        final HttpResponse reconstructed = impl.getReconstructedResponse();
        final byte[] result = EntityUtils.toByteArray(reconstructed.getEntity());

        Assertions.assertFalse(tooLarge);
        Assertions.assertArrayEquals(buf, result);
    }

    @Test
    void testSmallResponseIsNotTooLarge() throws Exception {
        final byte[] buf = new byte[] { 1, 2, 3 };
        final CloseableHttpResponse response = make200Response(buf);

        impl = new SizeLimitedResponseReader(new HeapResourceFactory(), MAX_SIZE, request, response);

        impl.readResponse();
        final boolean tooLarge = impl.isLimitReached();
        final HttpResponse reconstructed = impl.getReconstructedResponse();
        final byte[] result = EntityUtils.toByteArray(reconstructed.getEntity());

        Assertions.assertFalse(tooLarge);
        Assertions.assertArrayEquals(buf, result);
    }

    @Test
    void testResponseWithNoEntityIsNotTooLarge() throws Exception {
        final CloseableHttpResponse response = make200Response();

        impl = new SizeLimitedResponseReader(new HeapResourceFactory(), MAX_SIZE, request, response);

        impl.readResponse();
        final boolean tooLarge = impl.isLimitReached();

        Assertions.assertFalse(tooLarge);
    }

    @Test
    void testTooLargeEntityHasOriginalContentTypes() throws Exception {
        final CloseableHttpResponse response = make200Response();
        final StringEntity entity = new StringEntity("large entity content");
        response.setEntity(entity);

        impl = new SizeLimitedResponseReader(new HeapResourceFactory(), MAX_SIZE, request, response);

        impl.readResponse();
        final boolean tooLarge = impl.isLimitReached();
        final HttpResponse result = impl.getReconstructedResponse();
        final HttpEntity reconstructedEntity = result.getEntity();
        Assertions.assertEquals(entity.getContentEncoding(), reconstructedEntity.getContentEncoding());
        Assertions.assertEquals(entity.getContentType(), reconstructedEntity.getContentType());

        final String content = EntityUtils.toString(reconstructedEntity);

        Assertions.assertTrue(tooLarge);
        Assertions.assertEquals("large entity content", content);
    }

    @Test
    void testTooLargeResponseCombinedClosed() throws Exception {
        final AtomicBoolean closed = new AtomicBoolean(false);
        final CloseableHttpResponse response = (CloseableHttpResponse) Proxy
                .newProxyInstance(ResponseProxyHandler.class.getClassLoader(),
                        new Class<?>[] { CloseableHttpResponse.class },
                        new ResponseProxyHandler(new BasicHttpResponse(
                                HttpVersion.HTTP_1_1, HttpStatus.SC_OK, "OK")) {
                            @Override
                            public void close() throws IOException {
                                closed.set(true);
                            }
                        });
        final StringEntity entity = new StringEntity("large entity content");
        response.setEntity(entity);

        impl = new SizeLimitedResponseReader(new HeapResourceFactory(), MAX_SIZE, request, response);

        impl.readResponse();
        final boolean tooLarge = impl.isLimitReached();
        final CloseableHttpResponse result = impl.getReconstructedResponse();
        try {
            final HttpEntity reconstructedEntity = result.getEntity();
            Assertions.assertEquals(entity.getContentEncoding(), reconstructedEntity.getContentEncoding());
            Assertions.assertEquals(entity.getContentType(), reconstructedEntity.getContentType());

            Assertions.assertFalse(closed.get());
            final String content = EntityUtils.toString(reconstructedEntity);

            Assertions.assertTrue(tooLarge);
            Assertions.assertEquals("large entity content", content);
        } finally {
            result.close();
        }
        Assertions.assertTrue(closed.get());
    }

    @Test
    void testResponseCopiesAllOriginalHeaders() throws Exception {
        final byte[] buf = new byte[] { 1, 2, 3 };
        final CloseableHttpResponse response = make200Response(buf);
        response.setHeader("Content-Encoding", "gzip");

        impl = new SizeLimitedResponseReader(new HeapResourceFactory(), MAX_SIZE, request, response);

        impl.readResponse();
        final boolean tooLarge = impl.isLimitReached();
        final HttpResponse reconstructed = impl.getReconstructedResponse();
        final byte[] result = EntityUtils.toByteArray(reconstructed.getEntity());

        Assertions.assertFalse(tooLarge);
        Assertions.assertArrayEquals(buf, result);
        Assertions.assertEquals("gzip", reconstructed.getFirstHeader("Content-Encoding").getValue());
    }

    private CloseableHttpResponse make200Response() {
        return Proxies.enhanceResponse(new BasicHttpResponse(
                HttpVersion.HTTP_1_1, HttpStatus.SC_OK, "OK"));
    }

    private CloseableHttpResponse make200Response(final byte[] buf) {
        final HttpResponse response = new BasicHttpResponse(
                HttpVersion.HTTP_1_1, HttpStatus.SC_OK, "OK");
        response.setEntity(new ByteArrayEntity(buf));
        return Proxies.enhanceResponse(response);
    }

}
