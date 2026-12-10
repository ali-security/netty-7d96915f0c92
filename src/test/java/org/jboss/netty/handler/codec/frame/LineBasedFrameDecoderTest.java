/*
 * Copyright 2012 The Netty Project
 *
 * The Netty Project licenses this file to you under the Apache License,
 * version 2.0 (the "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at:
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations
 * under the License.
 */
package org.jboss.netty.handler.codec.frame;

import org.jboss.netty.buffer.ChannelBuffer;
import org.jboss.netty.handler.codec.embedder.CodecEmbedderException;
import org.jboss.netty.handler.codec.embedder.DecoderEmbedder;
import org.jboss.netty.util.CharsetUtil;
import org.junit.Test;

import static org.hamcrest.CoreMatchers.*;
import static org.jboss.netty.buffer.ChannelBuffers.*;
import static org.junit.Assert.*;

public class LineBasedFrameDecoderTest {
    @Test
    public void testDecodeWithStrip() throws Exception {
        DecoderEmbedder<ChannelBuffer> embedder = new DecoderEmbedder<ChannelBuffer>(
                new LineBasedFrameDecoder(8192, true, false));

        assertTrue(embedder.offer(copiedBuffer("first\r\nsecond\nthird", CharsetUtil.US_ASCII)));
        assertTrue(embedder.finish());
        assertEquals("first", embedder.poll().toString(CharsetUtil.US_ASCII));
        assertEquals("second", embedder.poll().toString(CharsetUtil.US_ASCII));
        assertNull(embedder.poll());

    }

    @Test
    public void testDecodeWithoutStrip() throws Exception {
        DecoderEmbedder<ChannelBuffer> embedder = new DecoderEmbedder<ChannelBuffer>(
                new LineBasedFrameDecoder(8192, false, false));

        assertTrue(embedder.offer(copiedBuffer("first\r\nsecond\nthird", CharsetUtil.US_ASCII)));
        assertTrue(embedder.finish());
        assertEquals("first\r\n", embedder.poll().toString(CharsetUtil.US_ASCII));
        assertEquals("second\n", embedder.poll().toString(CharsetUtil.US_ASCII));
        assertNull(embedder.poll());

    }

    @Test
    public void testTooLongLine1() throws Exception {
        DecoderEmbedder<ChannelBuffer> embedder = new DecoderEmbedder<ChannelBuffer>(
                new LineBasedFrameDecoder(16, false, false));

        try {
            embedder.offer(copiedBuffer("12345678901234567890\r\nfirst\nsecond", CharsetUtil.US_ASCII));
            fail();
        } catch (CodecEmbedderException e) {
            assertThat(e.getCause(), is(instanceOf(TooLongFrameException.class)));
        }

        embedder.offer(wrappedBuffer(new byte[1])); // A workaround that triggers decode() once again.

        assertThat(embedder.size(), is(1));
        assertTrue(embedder.finish());

        assertThat(embedder.size(), is(1));
        assertThat(embedder.poll().toString(CharsetUtil.US_ASCII), is("first\n"));
    }

    @Test
    public void testTooLongLine2() throws Exception {
        DecoderEmbedder<ChannelBuffer> embedder = new DecoderEmbedder<ChannelBuffer>(
                new LineBasedFrameDecoder(16, false, false));

        assertFalse(embedder.offer(copiedBuffer("12345678901234567", CharsetUtil.US_ASCII)));
        try {
            embedder.offer(copiedBuffer("890\r\nfirst\r\n", CharsetUtil.US_ASCII));
            fail();
        } catch (CodecEmbedderException e) {
            assertThat(e.getCause(), is(instanceOf(TooLongFrameException.class)));
        }

        embedder.offer(wrappedBuffer(new byte[1])); // A workaround that triggers decode() once again.

        assertThat(embedder.size(), is(1));
        assertTrue(embedder.finish());

        assertThat(embedder.size(), is(1));
        assertEquals("first\r\n", embedder.poll().toString(CharsetUtil.US_ASCII));
    }

    @Test
    public void testTooLongLineWithFailFast() throws Exception {
        DecoderEmbedder<ChannelBuffer> embedder = new DecoderEmbedder<ChannelBuffer>(
                new LineBasedFrameDecoder(16, false, true));

        try {
            embedder.offer(copiedBuffer("12345678901234567", CharsetUtil.US_ASCII));
            fail();
        } catch (CodecEmbedderException e) {
            assertThat(e.getCause(), is(instanceOf(TooLongFrameException.class)));
        }

        assertThat(embedder.offer(copiedBuffer("890", CharsetUtil.US_ASCII)), is(false));
        assertThat(embedder.offer(copiedBuffer("123\r\nfirst\r\n", CharsetUtil.US_ASCII)), is(true));
        assertThat(embedder.size(), is(1));
        assertTrue(embedder.finish());

        assertThat(embedder.size(), is(1));
        assertEquals("first\r\n", embedder.poll().toString(CharsetUtil.US_ASCII));
    }

    @Test
    public void testEmptyLine() throws Exception {
        DecoderEmbedder<ChannelBuffer> embedder = new DecoderEmbedder<ChannelBuffer>(
                new LineBasedFrameDecoder(8192, true, false));

        assertTrue(embedder.offer(copiedBuffer("\nabcna\r\n", CharsetUtil.US_ASCII)));
        assertEquals("", embedder.poll().toString(CharsetUtil.US_ASCII));
        assertEquals("abcna", embedder.poll().toString(CharsetUtil.US_ASCII));
        assertFalse(embedder.finish());
    }

    @Test
    public void testNotFailFast() throws Exception {
        DecoderEmbedder<ChannelBuffer> embedder = new DecoderEmbedder<ChannelBuffer>(
                new LineBasedFrameDecoder(2, false, false));
        assertFalse(embedder.offer(wrappedBuffer(new byte[] { 0, 1, 2 })));
        assertFalse(embedder.offer(wrappedBuffer(new byte[] { 3, 4 })));
        try {
            embedder.offer(wrappedBuffer(new byte[] { '\n' }));
            fail();
        } catch (CodecEmbedderException e) {
            assertThat(e.getCause(), is(instanceOf(TooLongFrameException.class)));
        }
        assertFalse(embedder.offer(wrappedBuffer(new byte[] { '5' })));
        assertTrue(embedder.offer(wrappedBuffer(new byte[] { '\n' })));
        assertEquals(wrappedBuffer(new byte[] { '5', '\n' }), embedder.poll());
        assertFalse(embedder.finish());
    }

    @Test
    public void testCrLfSplitAcrossReads() throws Exception {
        DecoderEmbedder<ChannelBuffer> embedder = new DecoderEmbedder<ChannelBuffer>(
                new LineBasedFrameDecoder(8192, true, false));
        assertFalse(embedder.offer(copiedBuffer("first\r", CharsetUtil.US_ASCII)));
        assertTrue(embedder.offer(copiedBuffer("\nsecond", CharsetUtil.US_ASCII)));
        assertEquals("first", embedder.poll().toString(CharsetUtil.US_ASCII));
        assertTrue(embedder.offer(copiedBuffer("\n", CharsetUtil.US_ASCII)));
        assertEquals("second", embedder.poll().toString(CharsetUtil.US_ASCII));
        assertNull(embedder.poll());
    }

    // CVE-2026-142444: Delimiters.lineDelimiter() is decoded by LineBasedFrameDecoder, which must not
    // rescan the whole cumulation for every trickled byte.
    @Test(timeout = 60000)
    public void testDripFeedWithoutDelimiterDoesNotScaleQuadratically() {
        dripFeed(5000);
        long small = dripFeed(25000);
        long large = dripFeed(200000);
        double ratio = (double) large / Math.max(1, small);
        // Linear scaling predicts ~8x for 8x more input; quadratic scaling predicts ~64x.
        assertTrue("runtime scaled by " + ratio + "x for 8x the input", ratio < 24);
    }

    private static long dripFeed(int byteCount) {
        DecoderEmbedder<ChannelBuffer> embedder = new DecoderEmbedder<ChannelBuffer>(
                new DelimiterBasedFrameDecoder(Integer.MAX_VALUE, Delimiters.lineDelimiter()));
        ChannelBuffer one = wrappedBuffer(new byte[] { 'a' });
        long start = System.nanoTime();
        for (int i = 0; i < byteCount; i ++) {
            embedder.offer(one.duplicate());
        }
        long elapsed = System.nanoTime() - start;
        assertTrue(embedder.offer(wrappedBuffer(new byte[] { '\n' })));
        assertEquals(byteCount, embedder.poll().readableBytes());
        return elapsed;
    }
}
