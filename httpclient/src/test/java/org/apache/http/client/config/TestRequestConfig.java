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

package org.apache.http.client.config;

import java.net.InetAddress;
import java.util.Arrays;

import org.apache.http.HttpHost;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class TestRequestConfig {

    @Test
    void testBasics() {
        final RequestConfig config = RequestConfig.custom().build();
        config.toString();
    }

    @Test
    void testDefaults() {
        final RequestConfig config = RequestConfig.DEFAULT;
        Assertions.assertEquals(-1, config.getSocketTimeout());
        Assertions.assertEquals(-1, config.getConnectTimeout());
        Assertions.assertEquals(-1, config.getConnectionRequestTimeout());
        Assertions.assertEquals(false, config.isExpectContinueEnabled());
        Assertions.assertEquals(true, config.isAuthenticationEnabled());
        Assertions.assertEquals(true, config.isRedirectsEnabled());
        Assertions.assertEquals(true, config.isRelativeRedirectsAllowed());
        Assertions.assertEquals(false, config.isCircularRedirectsAllowed());
        Assertions.assertEquals(50, config.getMaxRedirects());
        Assertions.assertEquals(null, config.getCookieSpec());
        Assertions.assertEquals(null, config.getLocalAddress());
        Assertions.assertEquals(null, config.getProxy());
        Assertions.assertEquals(null, config.getTargetPreferredAuthSchemes());
        Assertions.assertEquals(null, config.getProxyPreferredAuthSchemes());
        Assertions.assertEquals(true, config.isContentCompressionEnabled());
    }

    @Test
    void testBuildAndCopy() throws Exception {
        final RequestConfig config0 = RequestConfig.custom()
                .setSocketTimeout(22)
                .setConnectTimeout(33)
                .setConnectionRequestTimeout(44)
                .setExpectContinueEnabled(true)
                .setAuthenticationEnabled(false)
                .setRedirectsEnabled(false)
                .setRelativeRedirectsAllowed(false)
                .setCircularRedirectsAllowed(true)
                .setMaxRedirects(100)
                .setCookieSpec(CookieSpecs.STANDARD)
                .setLocalAddress(InetAddress.getLocalHost())
                .setProxy(new HttpHost("someproxy"))
                .setTargetPreferredAuthSchemes(Arrays.asList(AuthSchemes.NTLM))
                .setProxyPreferredAuthSchemes(Arrays.asList(AuthSchemes.DIGEST))
                .setContentCompressionEnabled(false)
                .setNormalizeUri(false)
                .build();
        final RequestConfig config = RequestConfig.copy(config0).build();
        Assertions.assertEquals(22, config.getSocketTimeout());
        Assertions.assertEquals(33, config.getConnectTimeout());
        Assertions.assertEquals(44, config.getConnectionRequestTimeout());
        Assertions.assertEquals(true, config.isExpectContinueEnabled());
        Assertions.assertEquals(false, config.isAuthenticationEnabled());
        Assertions.assertEquals(false, config.isRedirectsEnabled());
        Assertions.assertEquals(false, config.isRelativeRedirectsAllowed());
        Assertions.assertEquals(true, config.isCircularRedirectsAllowed());
        Assertions.assertEquals(100, config.getMaxRedirects());
        Assertions.assertEquals(CookieSpecs.STANDARD, config.getCookieSpec());
        Assertions.assertEquals(InetAddress.getLocalHost(), config.getLocalAddress());
        Assertions.assertEquals(new HttpHost("someproxy"), config.getProxy());
        Assertions.assertEquals(Arrays.asList(AuthSchemes.NTLM), config.getTargetPreferredAuthSchemes());
        Assertions.assertEquals(Arrays.asList(AuthSchemes.DIGEST), config.getProxyPreferredAuthSchemes());
        Assertions.assertEquals(false, config.isContentCompressionEnabled());
        Assertions.assertEquals(false, config.isNormalizeUri());
    }

}
