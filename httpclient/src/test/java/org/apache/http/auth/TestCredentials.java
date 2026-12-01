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

package org.apache.http.auth;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class TestCredentials {

    @Test
    void testUsernamePasswordCredentialsBasics() {
        final UsernamePasswordCredentials creds1 = new UsernamePasswordCredentials(
                "name", "pwd");
        Assertions.assertEquals("name", creds1.getUserName());
        Assertions.assertEquals(new BasicUserPrincipal("name"),
                creds1.getUserPrincipal());
        Assertions.assertEquals("pwd", creds1.getPassword());
        Assertions.assertEquals("[principal: name]", creds1.toString());
        final UsernamePasswordCredentials creds2 = new UsernamePasswordCredentials(
                "name:pwd");
        Assertions.assertEquals("name", creds2.getUserName());
        Assertions.assertEquals(new BasicUserPrincipal("name"),
                creds2.getUserPrincipal());
        Assertions.assertEquals("pwd", creds2.getPassword());
        Assertions.assertEquals("[principal: name]", creds2.toString());
        final UsernamePasswordCredentials creds3 = new UsernamePasswordCredentials(
            "name");
        Assertions.assertEquals("name", creds3.getUserName());
        Assertions.assertEquals(new BasicUserPrincipal("name"),
                creds3.getUserPrincipal());
        Assertions.assertEquals(null, creds3.getPassword());
        Assertions.assertEquals("[principal: name]", creds3.toString());
    }

    @Test
    void testNTCredentialsBasics() {
        final NTCredentials creds1 = new NTCredentials(
                "name", "pwd", "localhost", "domain");
        Assertions.assertEquals("name", creds1.getUserName());
        Assertions.assertEquals(new NTUserPrincipal("DOMAIN", "name"),
                creds1.getUserPrincipal());
        Assertions.assertEquals("pwd", creds1.getPassword());
        Assertions.assertEquals("[principal: DOMAIN\\name][workstation: LOCALHOST]",
                creds1.toString());
        final NTCredentials creds2 = new NTCredentials(
                "name", null, null, null);
        Assertions.assertEquals("name", creds2.getUserName());
        Assertions.assertEquals(new NTUserPrincipal(null, "name"),
                creds2.getUserPrincipal());
        Assertions.assertEquals(null, creds2.getPassword());
        Assertions.assertEquals("[principal: name][workstation: null]",
                creds2.toString());
        final NTCredentials creds3 = new NTCredentials(
                "domain/name:pwd");
        Assertions.assertEquals("name", creds3.getUserName());
        Assertions.assertEquals(new NTUserPrincipal("DOMAIN", "name"),
                creds3.getUserPrincipal());
        Assertions.assertEquals("pwd", creds3.getPassword());
        Assertions.assertEquals("[principal: DOMAIN\\name][workstation: null]",
                creds3.toString());
        final NTCredentials creds4 = new NTCredentials(
            "domain/name");
        Assertions.assertEquals("name", creds4.getUserName());
        Assertions.assertEquals(new NTUserPrincipal("DOMAIN", "name"),
                creds4.getUserPrincipal());
        Assertions.assertEquals(null, creds4.getPassword());
        Assertions.assertEquals("[principal: DOMAIN\\name][workstation: null]",
                creds4.toString());
        final NTCredentials creds5 = new NTCredentials(
            "name");
        Assertions.assertEquals("name", creds5.getUserName());
        Assertions.assertEquals(new NTUserPrincipal(null, "name"),
                creds5.getUserPrincipal());
        Assertions.assertEquals(null, creds5.getPassword());
        Assertions.assertEquals("[principal: name][workstation: null]",
                creds5.toString());
    }

    @Test
    void testUsernamePasswordCredentialsHashCode() {
        final UsernamePasswordCredentials creds1 = new UsernamePasswordCredentials(
                "name", "pwd");
        final UsernamePasswordCredentials creds2 = new UsernamePasswordCredentials(
                "othername", "pwd");
        final UsernamePasswordCredentials creds3 = new UsernamePasswordCredentials(
                "name", "otherpwd");

        Assertions.assertTrue(creds1.hashCode() == creds1.hashCode());
        Assertions.assertTrue(creds1.hashCode() != creds2.hashCode());
        Assertions.assertTrue(creds1.hashCode() == creds3.hashCode());
    }

    @Test
    void testUsernamePasswordCredentialsEquals() {
        final UsernamePasswordCredentials creds1 = new UsernamePasswordCredentials(
                "name", "pwd");
        final UsernamePasswordCredentials creds2 = new UsernamePasswordCredentials(
                "othername", "pwd");
        final UsernamePasswordCredentials creds3 = new UsernamePasswordCredentials(
                "name", "otherpwd");

        Assertions.assertTrue(creds1.equals(creds1));
        Assertions.assertFalse(creds1.equals(creds2));
        Assertions.assertTrue(creds1.equals(creds3));
    }

    @Test
    void testNTCredentialsHashCode() {
        final NTCredentials creds1 = new NTCredentials(
                "name", "pwd", "somehost", "domain");
        final NTCredentials creds2 = new NTCredentials(
                "othername", "pwd", "somehost", "domain");
        final NTCredentials creds3 = new NTCredentials(
                "name", "otherpwd", "SomeHost", "Domain");
        final NTCredentials creds4 = new NTCredentials(
                "name", "pwd", "otherhost", "domain");
        final NTCredentials creds5 = new NTCredentials(
                "name", "pwd", null, "domain");
        final NTCredentials creds6 = new NTCredentials(
                "name", "pwd", "somehost", "ms");
        final NTCredentials creds7 = new NTCredentials(
                "name", "pwd", "somehost", null);
        final NTCredentials creds8 = new NTCredentials(
                "name", "pwd", null, "domain");
        final NTCredentials creds9 = new NTCredentials(
                "name", "pwd", "somehost", null);

        Assertions.assertTrue(creds1.hashCode() == creds1.hashCode());
        Assertions.assertTrue(creds1.hashCode() != creds2.hashCode());
        Assertions.assertTrue(creds1.hashCode() == creds3.hashCode());
        Assertions.assertFalse(creds1.hashCode() == creds4.hashCode());
        Assertions.assertFalse(creds1.hashCode() == creds5.hashCode());
        Assertions.assertFalse(creds1.hashCode() == creds6.hashCode());
        Assertions.assertFalse(creds1.hashCode() == creds7.hashCode());
        Assertions.assertTrue(creds8.hashCode() == creds5.hashCode());
        Assertions.assertTrue(creds9.hashCode() == creds7.hashCode());
    }

    @Test
    void testNTCredentialsEquals() {
        final NTCredentials creds1 = new NTCredentials(
                "name", "pwd", "somehost", "domain");
        final NTCredentials creds2 = new NTCredentials(
                "othername", "pwd", "somehost", "domain");
        final NTCredentials creds3 = new NTCredentials(
                "name", "otherpwd", "SomeHost", "Domain");
        final NTCredentials creds4 = new NTCredentials(
                "name", "pwd", "otherhost", "domain");
        final NTCredentials creds5 = new NTCredentials(
                "name", "pwd", null, "domain");
        final NTCredentials creds6 = new NTCredentials(
                "name", "pwd", "somehost", "ms");
        final NTCredentials creds7 = new NTCredentials(
                "name", "pwd", "somehost", null);
        final NTCredentials creds8 = new NTCredentials(
                "name", "pwd", null, "domain");
        final NTCredentials creds9 = new NTCredentials(
                "name", "pwd", "somehost", null);

        Assertions.assertTrue(creds1.equals(creds1));
        Assertions.assertFalse(creds1.equals(creds2));
        Assertions.assertTrue(creds1.equals(creds3));
        Assertions.assertFalse(creds1.equals(creds4));
        Assertions.assertFalse(creds1.equals(creds5));
        Assertions.assertFalse(creds1.equals(creds6));
        Assertions.assertFalse(creds1.equals(creds7));
        Assertions.assertTrue(creds8.equals(creds5));
        Assertions.assertTrue(creds9.equals(creds7));

    }

    @Test
    void testUsernamePasswordCredentialsSerialization() throws Exception {
        final UsernamePasswordCredentials orig = new UsernamePasswordCredentials("name", "pwd");
        final ByteArrayOutputStream outbuffer = new ByteArrayOutputStream();
        final ObjectOutputStream outStream = new ObjectOutputStream(outbuffer);
        outStream.writeObject(orig);
        outStream.close();
        final byte[] raw = outbuffer.toByteArray();
        final ByteArrayInputStream inBuffer = new ByteArrayInputStream(raw);
        final ObjectInputStream inStream = new ObjectInputStream(inBuffer);
        final UsernamePasswordCredentials clone = (UsernamePasswordCredentials) inStream.readObject();
        Assertions.assertEquals(orig, clone);
    }

    @Test
    void testNTCredentialsSerialization() throws Exception {
        final NTCredentials orig = new NTCredentials("name", "pwd", "somehost", "domain");
        final ByteArrayOutputStream outbuffer = new ByteArrayOutputStream();
        final ObjectOutputStream outStream = new ObjectOutputStream(outbuffer);
        outStream.writeObject(orig);
        outStream.close();
        final byte[] raw = outbuffer.toByteArray();
        final ByteArrayInputStream inBuffer = new ByteArrayInputStream(raw);
        final ObjectInputStream inStream = new ObjectInputStream(inBuffer);
        final NTCredentials clone = (NTCredentials) inStream.readObject();
        Assertions.assertEquals(orig, clone);
    }

}
