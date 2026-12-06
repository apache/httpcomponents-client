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

package org.apache.hc.client5.http.socket;

import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.nio.channels.Selector;
import java.nio.channels.SocketChannel;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class TestJep380SocketChannelAdapter {

    @Test
    void closesBothSelectorsWhenTheSocketCloses() throws Exception {
        assertClosesBothSelectors(false);
    }

    @Test
    void closesBothSelectorsWhenAStreamCloses() throws Exception {
        assertClosesBothSelectors(true);
    }

    private void assertClosesBothSelectors(final boolean closeStream) throws Exception {
        try (SocketChannel channel = SocketChannel.open();
             Jep380SocketChannelAdapter socket = new Jep380SocketChannelAdapter(channel)) {
            channel.configureBlocking(false);
            final InputStream input = socket.getInputStream();
            final OutputStream output = socket.getOutputStream();
            Assertions.assertSame(input, socket.getInputStream());
            Assertions.assertSame(output, socket.getOutputStream());

            try (Selector inputSelector = getSelector(input); Selector outputSelector = getSelector(output)) {
                if (closeStream) {
                    output.close();
                } else {
                    socket.close();
                }

                Assertions.assertFalse(inputSelector.isOpen());
                Assertions.assertFalse(outputSelector.isOpen());
                Assertions.assertFalse(channel.isOpen());
            }
        }
    }

    private Selector getSelector(final Object stream) throws ReflectiveOperationException {
        final Field field = stream.getClass().getDeclaredField("sel");
        field.setAccessible(true);
        return (Selector) field.get(stream);
    }
}
