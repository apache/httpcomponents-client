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

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.HttpException;
import org.apache.hc.core5.http.nio.AsyncDataConsumer;
import org.apache.hc.core5.util.Args;
import org.apache.hc.core5.http.nio.CapacityChannel;

/**
 * Streaming {@link AsyncDataConsumer} that inflates {@code Content-Encoding:
 * gzip}.  It parses the GZIP header on the fly, passes the deflated body
 * through a {@link java.util.zip.Inflater} and verifies CRC + length trailer.
 *
 * <p>The implementation is fully non-blocking and honours back-pressure.</p>
 *
 * @since 5.6
 */
public final class InflatingGzipDataConsumer implements AsyncDataConsumer {

    private static final int OUT = 8 * 1024;

    /* RFC 1952 section 2.3.1: FLG bits */
    private static final int FHCRC = 0x02;
    private static final int FEXTRA = 0x04;
    private static final int FNAME = 0x08;
    private static final int FCOMMENT = 0x10;

    /* RFC 1952 section 2.3: member framing */
    private static final int HEADER = 0;
    private static final int EXTRA_LEN = 1;
    private static final int EXTRA = 2;
    private static final int NAME = 3;
    private static final int COMMENT = 4;
    private static final int HEADER_CRC = 5;
    private static final int BODY = 6;
    private static final int TRAILER = 7;

    private final AsyncDataConsumer downstream;
    private final Inflater inflater = new Inflater(true); // raw DEFLATE
    private final CRC32 crc = new CRC32();

    private final byte[] out = new byte[OUT];
    /** Holds the 10 byte fixed header, the 2 byte XLEN field and the 8 byte trailer. */
    private final byte[] fixed = new byte[10];

    private final AtomicBoolean closed = new AtomicBoolean(false);

    private int state = HEADER;
    private int flg;
    private int collected;
    private int skipping;

    public InflatingGzipDataConsumer(final AsyncDataConsumer downstream) {
        this.downstream = Args.notNull(downstream, "Downstream data consumer");
    }

    @Override
    public void updateCapacity(final CapacityChannel c) throws IOException {
        downstream.updateCapacity(new InflatingCapacityChannel(c));
    }

    @Override
    public void consume(final ByteBuffer src) throws IOException {
        if (closed.get()) {
            return;
        }
        while (src.hasRemaining()) {
            switch (state) {
                case HEADER:
                    if (!collect(src, 10)) {
                        return;
                    }
                    if (fixed[0] != 0x1f || fixed[1] != (byte) 0x8b || fixed[2] != 8) {
                        throw new IOException("Malformed GZIP header");
                    }
                    flg = fixed[3] & 0xff;
                    nextHeaderField();
                    break;
                case EXTRA_LEN:
                    if (!collect(src, 2)) {
                        return;
                    }
                    skipping = (fixed[0] & 0xff) | ((fixed[1] & 0xff) << 8);
                    state = EXTRA;
                    break;
                case EXTRA:
                    if (!skip(src)) {
                        return;
                    }
                    nextHeaderField();
                    break;
                case NAME:
                case COMMENT:
                    if (!skipZeroTerminated(src)) {
                        return;
                    }
                    nextHeaderField();
                    break;
                case HEADER_CRC:
                    if (!skip(src)) {
                        return;
                    }
                    nextHeaderField();
                    break;
                case BODY:
                    inflate(src);
                    break;
                case TRAILER:
                    if (!collect(src, 8)) {
                        return;
                    }
                    verifyTrailer();
                    // A GZIP stream may hold more than one member
                    inflater.reset();
                    crc.reset();
                    collected = 0;
                    state = HEADER;
                    break;
                default:
                    throw new IllegalStateException("Unexpected GZIP decoder state: " + state);
            }
        }
    }

    /**
     * Selects the next optional header field in the order mandated by RFC 1952 section 2.3,
     * or the deflated body once all the fields the FLG byte announced have been consumed.
     */
    private void nextHeaderField() {
        if ((flg & FEXTRA) != 0) {
            flg &= ~FEXTRA;
            collected = 0;
            state = EXTRA_LEN;
        } else if ((flg & FNAME) != 0) {
            flg &= ~FNAME;
            state = NAME;
        } else if ((flg & FCOMMENT) != 0) {
            flg &= ~FCOMMENT;
            state = COMMENT;
        } else if ((flg & FHCRC) != 0) {
            flg &= ~FHCRC;
            skipping = 2;
            state = HEADER_CRC;
        } else {
            state = BODY;
        }
    }

    private void inflate(final ByteBuffer src) throws IOException {
        final byte[] in = new byte[src.remaining()];
        src.get(in);
        inflater.setInput(in);
        try {
            int n;
            while ((n = inflater.inflate(out)) > 0) {
                crc.update(out, 0, n);
                downstream.consume(ByteBuffer.wrap(out, 0, n));
            }
        } catch (final DataFormatException ex) {
            throw new IOException("Corrupt GZIP stream", ex);
        }
        if (inflater.finished()) {
            // Hand back whatever follows the final DEFLATE block: it is the member trailer
            src.position(src.position() - inflater.getRemaining());
            collected = 0;
            state = TRAILER;
        }
    }

    private void verifyTrailer() throws IOException {
        if (readUInt32(fixed, 0) != crc.getValue()) {
            throw new IOException("Corrupt GZIP stream: CRC32 mismatch");
        }
        if (readUInt32(fixed, 4) != (inflater.getBytesWritten() & 0xffffffffL)) {
            throw new IOException("Corrupt GZIP stream: inflated size mismatch");
        }
    }

    /**
     * Collects {@code n} bytes into {@link #fixed}. Returns {@code false} when more input
     * is needed to complete the field.
     */
    private boolean collect(final ByteBuffer src, final int n) {
        while (collected < n && src.hasRemaining()) {
            fixed[collected++] = src.get();
        }
        return collected == n;
    }

    /**
     * Discards up to {@link #skipping} bytes. Returns {@code false} when more input is needed.
     */
    private boolean skip(final ByteBuffer src) {
        final int n = Math.min(skipping, src.remaining());
        src.position(src.position() + n);
        skipping -= n;
        return skipping == 0;
    }

    /**
     * Discards a zero terminated header field without retaining it. Returns {@code false}
     * when the terminator has not been seen yet.
     */
    private static boolean skipZeroTerminated(final ByteBuffer src) {
        while (src.hasRemaining()) {
            if (src.get() == 0) {
                return true;
            }
        }
        return false;
    }

    private static long readUInt32(final byte[] b, final int off) {
        return (b[off] & 0xffL)
                | ((b[off + 1] & 0xffL) << 8)
                | ((b[off + 2] & 0xffL) << 16)
                | ((b[off + 3] & 0xffL) << 24);
    }

    @Override
    public void streamEnd(final List<? extends Header> trailers)
            throws HttpException, IOException {
        if (closed.compareAndSet(false, true)) {
            final boolean incomplete = state != HEADER || collected != 0;
            inflater.end();
            if (incomplete) {
                throw new IOException("Truncated GZIP stream");
            }
            downstream.streamEnd(trailers);
        }
    }

    @Override
    public void releaseResources() {
        inflater.end();
        downstream.releaseResources();
    }
}
