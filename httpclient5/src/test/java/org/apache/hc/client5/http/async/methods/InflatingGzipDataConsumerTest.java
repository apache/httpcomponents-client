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

package org.apache.hc.client5.http.async.methods;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.zip.CRC32;
import java.util.zip.Deflater;

import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.nio.AsyncDataConsumer;
import org.apache.hc.core5.http.nio.CapacityChannel;
import org.junit.jupiter.api.Test;

class InflatingGzipDataConsumerTest {

    private static final int FHCRC = 0x02;
    private static final int FEXTRA = 0x04;
    private static final int FNAME = 0x08;
    private static final int FCOMMENT = 0x10;

    private static final byte[] CONTENT = "the real message body".getBytes(StandardCharsets.UTF_8);

    private static final class Collector implements AsyncDataConsumer {

        private final ByteArrayOutputStream buf = new ByteArrayOutputStream();

        @Override
        public void updateCapacity(final CapacityChannel c) {
        }

        @Override
        public void consume(final ByteBuffer src) {
            final byte[] tmp = new byte[src.remaining()];
            src.get(tmp);
            buf.write(tmp, 0, tmp.length);
        }

        @Override
        public void streamEnd(final List<? extends Header> trailers) {
        }

        @Override
        public void releaseResources() {
        }

        String content() {
            return new String(buf.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static byte[] deflateRaw(final byte[] content) {
        final Deflater deflater = new Deflater(Deflater.DEFAULT_COMPRESSION, true);
        try {
            deflater.setInput(content);
            deflater.finish();
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            final byte[] buf = new byte[1024];
            while (!deflater.finished()) {
                out.write(buf, 0, deflater.deflate(buf));
            }
            return out.toByteArray();
        } finally {
            deflater.end();
        }
    }

    /**
     * Builds a GZIP member as described by RFC 1952 section 2.3, with the optional
     * header fields selected by {@code flg}.
     */
    private static byte[] gzipMember(final int flg, final byte[] extra, final byte[] content) {
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0x1f);
        out.write(0x8b);
        out.write(8);
        out.write(flg);
        for (int i = 0; i < 4; i++) {
            out.write(0); // MTIME
        }
        out.write(0); // XFL
        out.write(0xff); // OS
        if ((flg & FEXTRA) != 0) {
            out.write(extra.length & 0xff);
            out.write((extra.length >> 8) & 0xff);
            out.write(extra, 0, extra.length);
        }
        if ((flg & FNAME) != 0) {
            out.write('f');
            out.write(0);
        }
        if ((flg & FCOMMENT) != 0) {
            out.write('c');
            out.write(0);
        }
        if ((flg & FHCRC) != 0) {
            final CRC32 headerCrc = new CRC32();
            final byte[] soFar = out.toByteArray();
            headerCrc.update(soFar, 0, soFar.length);
            final int value = (int) (headerCrc.getValue() & 0xffff);
            out.write(value & 0xff);
            out.write((value >> 8) & 0xff);
        }
        final byte[] deflated = deflateRaw(content);
        out.write(deflated, 0, deflated.length);
        final CRC32 crc = new CRC32();
        crc.update(content);
        writeUInt32(out, crc.getValue());
        writeUInt32(out, content.length);
        return out.toByteArray();
    }

    private static void writeUInt32(final ByteArrayOutputStream out, final long value) {
        out.write((int) (value & 0xff));
        out.write((int) ((value >> 8) & 0xff));
        out.write((int) ((value >> 16) & 0xff));
        out.write((int) ((value >> 24) & 0xff));
    }

    private static String inflate(final byte[] member) throws Exception {
        final Collector collector = new Collector();
        final InflatingGzipDataConsumer consumer = new InflatingGzipDataConsumer(collector);
        consumer.consume(ByteBuffer.wrap(member));
        consumer.streamEnd(Collections.<Header>emptyList());
        return collector.content();
    }

    @Test
    void extraFieldIsNotInflatedAsContent() throws Exception {
        // The extra field carries a complete DEFLATE stream of its own
        final byte[] smuggled = deflateRaw("smuggled".getBytes(StandardCharsets.UTF_8));
        assertEquals("the real message body", inflate(gzipMember(FEXTRA, smuggled, CONTENT)));
    }

    @Test
    void allOptionalHeaderFieldsAreSkipped() throws Exception {
        final byte[] extra = "extra".getBytes(StandardCharsets.US_ASCII);
        assertEquals("the real message body",
                inflate(gzipMember(FEXTRA | FNAME | FCOMMENT | FHCRC, extra, CONTENT)));
    }

    @Test
    void headerSplitAcrossBuffersIsSkipped() throws Exception {
        final byte[] member = gzipMember(FEXTRA | FNAME | FCOMMENT | FHCRC,
                "extra".getBytes(StandardCharsets.US_ASCII), CONTENT);
        final Collector collector = new Collector();
        final InflatingGzipDataConsumer consumer = new InflatingGzipDataConsumer(collector);
        for (int i = 0; i < member.length; i++) {
            consumer.consume(ByteBuffer.wrap(member, i, 1).slice());
        }
        consumer.streamEnd(Collections.<Header>emptyList());
        assertEquals("the real message body", collector.content());
    }

    @Test
    void truncatedMemberIsRejected() {
        final byte[] member = gzipMember(0, null, CONTENT);
        final byte[] truncated = Arrays.copyOf(member, member.length - 8);
        assertThrows(IOException.class, () -> inflate(truncated));
    }

    @Test
    void corruptTrailerIsRejected() {
        final byte[] member = gzipMember(0, null, CONTENT);
        member[member.length - 8] ^= 0xff; // CRC32
        assertThrows(IOException.class, () -> inflate(member));
    }
}
