/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.game.support.touch_controller

import top.fifthlight.touchcontroller.proxy.client.MessageTransport
import java.nio.ByteBuffer

private const val LARGE_MESSAGE = 6
private const val HEADER = 6
private const val MAX_PIECE = Byte.MAX_VALUE.toInt()

/**
 * NEBOKRAI: TouchController (0.3.2 and its proxy-client up to 0.0.9) sends long texts in pieces of up to 240 bytes
 * but reads their length as a signed byte, so a piece of 128 bytes or more crashes the side that receives it:
 * about 50 Cyrillic letters typed in the chat. This splits such pieces into ones of at most 127 bytes, both ways.
 *
 * A piece is: type (int), length (byte), whether it is the last one (byte), the bytes themselves.
 */
class ShortPieceTransport(private val transport: MessageTransport) : MessageTransport {
    /** Where the rest of a long piece from the game waits; only the receiving thread uses it. */
    private val pending = ArrayDeque<ByteArray>()

    override fun send(buffer: ByteBuffer) {
        split(buffer)?.forEach { transport.send(ByteBuffer.wrap(it)) } ?: transport.send(buffer)
    }

    override fun receive(buffer: ByteBuffer): Boolean {
        if (pending.isEmpty()) {
            if (!transport.receive(buffer)) return false
            // the caller flips the buffer itself, so look at a flipped copy
            val pieces = split(buffer.duplicate().apply { flip() }) ?: return true
            pending.addAll(pieces)
            buffer.clear()
        }
        buffer.put(pending.removeFirst())
        return true
    }

    override fun close() = transport.close()

    /** The short pieces, or null when the message is fine as it is. Doesn't move the buffer's position. */
    private fun split(buffer: ByteBuffer): List<ByteArray>? {
        val start = buffer.position()
        if (buffer.remaining() < HEADER || buffer.getInt(start) != LARGE_MESSAGE) return null
        val length = buffer.get(start + 4).toInt() and 0xFF
        if (length <= MAX_PIECE) return null
        val end = buffer.get(start + 5)
        // a piece that is cut short is passed on with what it has, the receiver refuses the message
        val payload = ByteArray(minOf(length, buffer.remaining() - HEADER))
        buffer.duplicate().apply { position(start + HEADER) }.get(payload)
        val starts = (0..maxOf(0, payload.size - 1) step MAX_PIECE).toList()
        return starts.map { from ->
            val size = minOf(MAX_PIECE, payload.size - from)
            ByteBuffer.allocate(HEADER + size)
                .putInt(LARGE_MESSAGE)
                .put(size.toByte())
                .put(if (from == starts.last()) end else 0)
                .put(payload, from, size)
                .array()
        }
    }
}
