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

package org.apache.http.client.methods;

import org.apache.http.Consts;
import org.apache.http.Header;
import org.apache.http.HttpEntity;
import org.apache.http.HttpEntityEnclosingRequest;
import org.apache.http.HttpRequest;
import org.apache.http.HttpVersion;
import org.apache.http.NameValuePair;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.entity.BasicHttpEntity;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.message.BasicHeader;
import org.apache.http.message.BasicNameValuePair;
import org.apache.http.util.EntityUtils;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.List;

class TestRequestBuilder {

    @Test
    void testBasicGet() throws Exception {
        final HttpUriRequest request = RequestBuilder.get().build();
        Assertions.assertNotNull(request);
        Assertions.assertEquals("GET", request.getMethod());
        Assertions.assertEquals(URI.create("/"), request.getURI());
        Assertions.assertEquals(HttpVersion.HTTP_1_1, request.getProtocolVersion());
        Assertions.assertFalse(request instanceof HttpEntityEnclosingRequest);
    }

    @Test
    void testArbitraryMethod() throws Exception {
        final HttpUriRequest request = RequestBuilder.create("Whatever").build();
        Assertions.assertNotNull(request);
        Assertions.assertEquals("Whatever", request.getMethod());
        Assertions.assertEquals(URI.create("/"), request.getURI());
        Assertions.assertEquals(HttpVersion.HTTP_1_1, request.getProtocolVersion());
    }

    @Test
    void testBasicWithEntity() throws Exception {
        final HttpEntity entity = new BasicHttpEntity();
        final HttpUriRequest request = RequestBuilder.post().setEntity(entity).build();
        Assertions.assertNotNull(request);
        Assertions.assertEquals("POST", request.getMethod());
        Assertions.assertEquals(URI.create("/"), request.getURI());
        Assertions.assertEquals(HttpVersion.HTTP_1_1, request.getProtocolVersion());
        Assertions.assertTrue(request instanceof HttpEntityEnclosingRequest);
        Assertions.assertSame(entity, ((HttpEntityEnclosingRequest) request).getEntity());
    }

    @Test
    void testGetWithEntity() throws Exception {
        final HttpEntity entity = new BasicHttpEntity();
        final HttpUriRequest request = RequestBuilder.get().setEntity(entity).build();
        Assertions.assertNotNull(request);
        Assertions.assertEquals("GET", request.getMethod());
        Assertions.assertEquals(URI.create("/"), request.getURI());
        Assertions.assertEquals(HttpVersion.HTTP_1_1, request.getProtocolVersion());
        Assertions.assertTrue(request instanceof HttpEntityEnclosingRequest);
        Assertions.assertSame(entity, ((HttpEntityEnclosingRequest) request).getEntity());
    }

    @Test
    void testAddParameters1() throws Exception {
        final HttpUriRequest request = RequestBuilder.get()
                .addParameter("p1", "this")
                .addParameter("p2", "that")
                .build();
        Assertions.assertFalse(request instanceof HttpEntityEnclosingRequest);
        Assertions.assertEquals(new URI("/?p1=this&p2=that"), request.getURI());
    }

    @Test
    void testAddParameters2() throws Exception {
        final HttpUriRequest request = RequestBuilder.get()
                .addParameter("p1", "this")
                .addParameters(new BasicNameValuePair("p2", "that"))
                .build();
        Assertions.assertFalse(request instanceof HttpEntityEnclosingRequest);
        Assertions.assertEquals(new URI("/?p1=this&p2=that"), request.getURI());
    }

    @Test
    void testAddParameters3() throws Exception {
        final HttpUriRequest request = RequestBuilder.post()
                .addParameter("p1", "this")
                .addParameter("p2", "that")
                .build();
        Assertions.assertTrue(request instanceof HttpEntityEnclosingRequest);
        final HttpEntity entity = ((HttpEntityEnclosingRequest) request).getEntity();
        Assertions.assertNotNull(entity);
        Assertions.assertEquals(new URI("/"), request.getURI());
        Assertions.assertEquals("p1=this&p2=that", EntityUtils.toString(entity));
    }

    @Test
    void testAddParameters4() throws Exception {
        final HttpUriRequest request = RequestBuilder.post()
                .setUri("http://targethost/?blah")
                .addParameter("p1", "this")
                .addParameter("p2", "that")
                .setEntity(new StringEntity("blah"))
                .build();
        Assertions.assertTrue(request instanceof HttpEntityEnclosingRequest);
        Assertions.assertEquals(new URI("http://targethost/?blah&p1=this&p2=that"), request.getURI());
    }

    @Test
    void testCopy() throws Exception {
        final HttpEntity entity = new StringEntity("stuff");
        final RequestConfig config = RequestConfig.custom().build();
        final HttpUriRequest request = RequestBuilder.put()
            .setUri(URI.create("/stuff"))
            .setVersion(HttpVersion.HTTP_1_0)
            .addHeader("header1", "stuff")
            .setHeader("header2", "more stuff")
            .setEntity(entity)
            .setConfig(config)
            .build();
        Assertions.assertNotNull(request);
        Assertions.assertEquals("PUT", request.getMethod());
        Assertions.assertEquals(URI.create("/stuff"), request.getURI());
        Assertions.assertEquals(HttpVersion.HTTP_1_0, request.getProtocolVersion());
        Assertions.assertTrue(request instanceof HttpEntityEnclosingRequest);

        final HttpUriRequest copy = RequestBuilder.copy(request).setUri("/other-stuff").build();
        Assertions.assertEquals("PUT", copy.getMethod());
        Assertions.assertEquals(URI.create("/other-stuff"), copy.getURI());
        Assertions.assertTrue(copy instanceof HttpEntityEnclosingRequest);
        Assertions.assertSame(entity, ((HttpEntityEnclosingRequest) copy).getEntity());
        Assertions.assertTrue(copy instanceof Configurable);
        Assertions.assertSame(config, ((Configurable) copy).getConfig());
    }

    @Test
    void testCopyWithQueryParams() throws Exception {
        final HttpGet get = new HttpGet("/stuff?p1=this&p2=that");
        final RequestBuilder builder = RequestBuilder.copy(get);
        final List<NameValuePair> parameters = builder.getParameters();
        Assertions.assertNotNull(parameters);
        Assertions.assertEquals(0, parameters.size());
        Assertions.assertEquals(new URI("/stuff?p1=this&p2=that"), builder.getUri());
    }

    @Test
    void testCopyWithFormParams() throws Exception {
        final HttpPost post = new HttpPost("/stuff?p1=wtf");
        post.setEntity(new StringEntity("p1=this&p2=that", ContentType.APPLICATION_FORM_URLENCODED));
        final RequestBuilder builder = RequestBuilder.copy(post);
        final List<NameValuePair> parameters = builder.getParameters();
        Assertions.assertNotNull(parameters);
        Assertions.assertEquals(2, parameters.size());
        Assertions.assertEquals(new BasicNameValuePair("p1", "this"), parameters.get(0));
        Assertions.assertEquals(new BasicNameValuePair("p2", "that"), parameters.get(1));
        Assertions.assertEquals(new URI("/stuff?p1=wtf"), builder.getUri());
        Assertions.assertNull(builder.getEntity());
    }

    @Test
    void testCopyWithStringEntity() throws Exception {
        final HttpPost post = new HttpPost("/stuff?p1=wtf");
        final HttpEntity entity = new StringEntity("p1=this&p2=that", ContentType.TEXT_PLAIN);
        post.setEntity(entity);
        final RequestBuilder builder = RequestBuilder.copy(post);
        final List<NameValuePair> parameters = builder.getParameters();
        Assertions.assertNotNull(parameters);
        Assertions.assertEquals(0, parameters.size());
        Assertions.assertEquals(new URI("/stuff?p1=wtf"), builder.getUri());
        Assertions.assertSame(entity, builder.getEntity());
    }

    @Test
    void testCopyWithStringEntityAndCharset() throws Exception {
        final HttpPost post = new HttpPost("/stuff?p1=wtf");
        final HttpEntity entity = new StringEntity("p1=this&p2=that",
                ContentType.APPLICATION_FORM_URLENCODED.withCharset(Consts.ISO_8859_1));
        post.setEntity(entity);
        final RequestBuilder builder = RequestBuilder.copy(post);
        final List<NameValuePair> parameters = builder.getParameters();
        Assertions.assertNotNull(parameters);
        Assertions.assertEquals(2, parameters.size());
        Assertions.assertEquals(new URI("/stuff?p1=wtf"), builder.getUri());
        Assertions.assertNull(builder.getEntity());
        Assertions.assertEquals(Consts.ISO_8859_1, builder.getCharset());
    }

    @Test
    void testCopyAndSetUri() throws Exception {
        final URI uri1 = URI.create("http://host1.com/path?param=something");
        final URI uri2 = URI.create("http://host2.com/path?param=somethingdifferent");
        final HttpRequest request1 = new HttpGet(uri1);
        final HttpUriRequest request2 = RequestBuilder.copy(request1).setUri(uri2).build();
        Assertions.assertEquals(request2.getURI(), uri2);
    }

    @Test
    void testGettersAndMutators() throws Exception {
        final HttpEntity entity = new StringEntity("stuff");
        final RequestConfig config = RequestConfig.custom().build();
        final Header h1 = new BasicHeader("header1", "stuff");
        final Header h2 = new BasicHeader("header1", "more-stuff");
        final RequestBuilder builder = RequestBuilder.put()
            .setUri("/stuff")
            .setVersion(HttpVersion.HTTP_1_0)
            .addHeader(h1)
            .addHeader(h2)
            .setEntity(entity)
            .setConfig(config);
        Assertions.assertEquals("PUT", builder.getMethod());
        Assertions.assertEquals(URI.create("/stuff"), builder.getUri());
        Assertions.assertEquals(HttpVersion.HTTP_1_0, builder.getVersion());
        Assertions.assertSame(h1, builder.getFirstHeader("header1"));
        Assertions.assertSame(h2, builder.getLastHeader("header1"));
        Assertions.assertEquals(2, builder.getHeaders("header1").length);
        Assertions.assertSame(entity, builder.getEntity());
        Assertions.assertSame(config, builder.getConfig());

        builder.setUri((String) null)
            .setVersion(null)
            .removeHeader(h1)
            .removeHeaders("header1")
            .removeHeader(h2)
            .setEntity(null)
            .setConfig(null);
        Assertions.assertEquals(null, builder.getUri());
        Assertions.assertEquals(null, builder.getVersion());
        Assertions.assertSame(null, builder.getFirstHeader("header1"));
        Assertions.assertSame(null, builder.getLastHeader("header1"));
        Assertions.assertEquals(0, builder.getHeaders("header1").length);
        Assertions.assertSame(null, builder.getEntity());
        Assertions.assertSame(null, builder.getConfig());

        builder.setHeader(h2)
            .setHeader("header1", "a-lot-more-stuff");
        Assertions.assertSame("a-lot-more-stuff", builder.getLastHeader("header1").getValue());
        Assertions.assertEquals(1, builder.getHeaders("header1").length);
    }

    @Test
    void testCopyNull() throws Exception {
        Assertions.assertThrows(IllegalArgumentException.class, () -> RequestBuilder.copy(null));
    }

}
