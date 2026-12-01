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

package org.apache.http.impl.cookie;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link BasicClientCookie2}.
 */
class TestBasicClientCookie2 {

    @SuppressWarnings("unused")
    @Test
    void testConstructor() {
        final BasicClientCookie2 cookie = new BasicClientCookie2("name", "value");
        Assertions.assertEquals("name", cookie.getName());
        Assertions.assertEquals("value", cookie.getValue());
        try {
            new BasicClientCookie2(null, null);
            Assertions.fail("IllegalArgumentException should have been thrown");
        } catch (final IllegalArgumentException ex) {
            //expected
        }
    }

    @Test
    void testCloning() throws Exception {
        final BasicClientCookie2 orig = new BasicClientCookie2("name", "value");
        orig.setDomain("domain");
        orig.setPath("/");
        orig.setAttribute("attrib", "stuff");
        orig.setPorts(new int[] {80, 8080});
        final BasicClientCookie2 clone = (BasicClientCookie2) orig.clone();
        Assertions.assertEquals(orig.getName(), clone.getName());
        Assertions.assertEquals(orig.getValue(), clone.getValue());
        Assertions.assertEquals(orig.getDomain(), clone.getDomain());
        Assertions.assertEquals(orig.getPath(), clone.getPath());
        Assertions.assertEquals(orig.getAttribute("attrib"), clone.getAttribute("attrib"));
        Assertions.assertEquals(orig.getPorts().length, clone.getPorts().length);
        Assertions.assertEquals(orig.getPorts()[0], clone.getPorts()[0]);
        Assertions.assertEquals(orig.getPorts()[1], clone.getPorts()[1]);
    }

    @Test
    void testHTTPCLIENT_1031() throws Exception {
        final BasicClientCookie2 orig = new BasicClientCookie2("name", "value");
        orig.setDomain("domain");
        orig.setPath("/");
        orig.setAttribute("attrib", "stuff");
        final BasicClientCookie2 clone = (BasicClientCookie2) orig.clone();
        Assertions.assertEquals(orig.getName(), clone.getName());
        Assertions.assertEquals(orig.getValue(), clone.getValue());
        Assertions.assertEquals(orig.getDomain(), clone.getDomain());
        Assertions.assertEquals(orig.getPath(), clone.getPath());
        Assertions.assertEquals(orig.getAttribute("attrib"), clone.getAttribute("attrib"));
        Assertions.assertNull(clone.getPorts());
    }

    @Test
    void testSerialization() throws Exception {
        final BasicClientCookie2 orig = new BasicClientCookie2("name", "value");
        orig.setDomain("domain");
        orig.setPath("/");
        orig.setAttribute("attrib", "stuff");
        orig.setPorts(new int[] {80, 8080});
        final ByteArrayOutputStream outbuffer = new ByteArrayOutputStream();
        final ObjectOutputStream outStream = new ObjectOutputStream(outbuffer);
        outStream.writeObject(orig);
        outStream.close();
        final byte[] raw = outbuffer.toByteArray();
        final ByteArrayInputStream inBuffer = new ByteArrayInputStream(raw);
        final ObjectInputStream inStream = new ObjectInputStream(inBuffer);
        final BasicClientCookie2 clone = (BasicClientCookie2) inStream.readObject();
        Assertions.assertEquals(orig.getName(), clone.getName());
        Assertions.assertEquals(orig.getValue(), clone.getValue());
        Assertions.assertEquals(orig.getDomain(), clone.getDomain());
        Assertions.assertEquals(orig.getPath(), clone.getPath());
        Assertions.assertEquals(orig.getAttribute("attrib"), clone.getAttribute("attrib"));
        final int[] expected = orig.getPorts();
        final int[] clones = clone.getPorts();
        Assertions.assertNotNull(expected);
        Assertions.assertNotNull(clones);
        Assertions.assertEquals(expected.length, clones.length);
        for (int i = 0; i < expected.length; i++) {
            Assertions.assertEquals(expected[i], clones[i]);
        }
    }

}
