package org.nebokrai.launcher

import com.movtery.zalithlauncher.game.support.touch_controller.ShortPieceTransport
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import top.fifthlight.touchcontroller.proxy.client.LauncherProxyMessageClient
import top.fifthlight.touchcontroller.proxy.client.MessageTransport
import top.fifthlight.touchcontroller.proxy.message.InputStatusMessage
import top.fifthlight.touchcontroller.proxy.message.ProxyMessage
import top.fifthlight.touchcontroller.proxy.message.VibrateMessage
import top.fifthlight.touchcontroller.proxy.message.input.TextInputState
import top.fifthlight.touchcontroller.proxy.message.input.TextRange
import java.nio.ByteBuffer
import java.util.concurrent.CompletableFuture
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class ShortPieceTransportTest {
    /** One end of a socket that keeps the packets apart, as the real one does. */
    private class End(val from: LinkedBlockingQueue<ByteArray>, val to: LinkedBlockingQueue<ByteArray>) : MessageTransport {
        val sizes = LinkedBlockingQueue<Int>()
        override fun send(buffer: ByteBuffer) {
            val bytes = ByteArray(buffer.remaining()).also { buffer.get(it) }
            sizes.add(bytes.size)
            to.add(bytes)
        }
        override fun receive(buffer: ByteBuffer): Boolean {
            val bytes = from.take()
            if (bytes.isEmpty()) return false
            buffer.put(bytes)
            return true
        }
        override fun close() { to.add(ByteArray(0)) }
    }

    private fun status(length: Int) = InputStatusMessage(
        TextInputState("ї".repeat(length), TextRange(length, 0), TextRange(length, 0), true)
    )

    private fun LauncherProxyMessageClient.next(): ProxyMessage? =
        CompletableFuture.supplyAsync { receive() }.get(5, TimeUnit.SECONDS)

    /** The library on both ends; the launcher always has the fix. */
    private fun exchange(gameFixed: Boolean) {
        val up = LinkedBlockingQueue<ByteArray>()
        val down = LinkedBlockingQueue<ByteArray>()
        val socket = End(down, up)
        val gameSocket = End(up, down)
        val launcher = LauncherProxyMessageClient(ShortPieceTransport(socket))
        val game = LauncherProxyMessageClient(if (gameFixed) ShortPieceTransport(gameSocket) else gameSocket)
        launcher.run()
        game.run()
        for (length in listOf(0, 1, 50, 51, 52, 110, 111, 112, 256, 1000)) {
            launcher.send(status(length))
            assertEquals("to the game: $length", status(length), game.next())
            game.send(status(length))
            assertEquals("to the launcher: $length", status(length), launcher.next())
        }
        game.send(VibrateMessage(VibrateMessage.Kind.BLOCK_BROKEN))
        assertTrue(launcher.next() is VibrateMessage)
        assertTrue(socket.sizes.all { it <= 6 + 127 })
        launcher.close()
        game.close()
    }

    @Test
    fun longTextReachesAnOldGameAndComesBack() = exchange(gameFixed = false)

    @Test
    fun longTextWithBothSidesFixed() = exchange(gameFixed = true)

    @Test
    fun otherPacketsStayAsTheyAre() {
        val out = LinkedBlockingQueue<ByteArray>()
        val transport = ShortPieceTransport(End(LinkedBlockingQueue(), out))
        for (packet in listOf(byteArrayOf(1), byteArrayOf(0, 0, 0, 6, 2, 1, 5, 5), ByteArray(200) { 9 })) {
            transport.send(ByteBuffer.wrap(packet))
            assertArrayEquals(packet, out.poll())
        }
    }
}
