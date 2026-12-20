package org.nebokrai.launcher

import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.coroutine.Task
import com.movtery.zalithlauncher.coroutine.TaskStage
import com.movtery.zalithlauncher.coroutine.TitledTask
import com.movtery.zalithlauncher.ui.androidText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.nebokrai.launcher.game.GameSetup
import org.nebokrai.launcher.pack.ActiveFiles

class ProgressTrackingTest {
    @Test
    fun speedIsAverageOverWindow() {
        val m = SpeedMeter(windowMs = 3000, minGapMs = 0)
        m.record(0, 0)
        m.record(1000, 1_000_000)
        m.record(2000, 3_000_000)
        assertEquals(1_500_000, m.bytesPerSecond(2000))
    }

    @Test
    fun oldSamplesLeaveTheWindow() {
        val m = SpeedMeter(windowMs = 3000, minGapMs = 0)
        m.record(0, 0)
        m.record(1000, 10_000_000) // a burst
        m.record(4000, 10_000_000)
        m.record(5000, 11_000_000)
        // window [2000, 5000] holds the samples at 4000 and 5000 only
        assertEquals(1_000_000L * 1000 / 1000, m.bytesPerSecond(5000))
    }

    @Test
    fun speedDecaysToZeroWhenNothingArrives() {
        val m = SpeedMeter(windowMs = 3000, minGapMs = 0)
        m.record(0, 0)
        m.record(1000, 2_000_000)
        assertTrue(m.bytesPerSecond(2500) < 2_000_000)
        assertEquals(0, m.bytesPerSecond(10_000))
    }

    @Test
    fun speedNeverNegativeAndSingleSampleIsZero() {
        val m = SpeedMeter(windowMs = 3000, minGapMs = 0)
        assertEquals(0, m.bytesPerSecond(0))
        m.record(0, 5000)
        assertEquals(0, m.bytesPerSecond(500))
        m.record(1000, 1000) // a retry took bytes back
        assertEquals(0, m.bytesPerSecond(1000))
    }

    @Test
    fun denseSamplesAreCoalesced() {
        val m = SpeedMeter(windowMs = 3000, minGapMs = 100)
        for (i in 0..1000) m.record(i.toLong(), i * 1000L) // 1 MB/s, 1 sample per ms
        assertEquals(1_000_000, m.bytesPerSecond(1000))
    }

    @Test
    fun stallAppearsOnlyAfterThresholdAndResetsOnChange() {
        val t = StallTimer(10_000)
        t.reset(0)
        t.touch(0, "a")
        assertNull(t.stalledSeconds(10_000))
        assertEquals(11, t.stalledSeconds(11_200))
        t.touch(12_000, "a") // same signature: no reset
        assertEquals(13, t.stalledSeconds(13_000))
        t.touch(13_000, "b") // progress
        assertNull(t.stalledSeconds(14_000))
        assertEquals(10, t.stalledSeconds(23_500)) // 13_000 -> 23_500 is 10.5 s quiet
    }

    @Test
    fun activeFilesReportNewestAndBasename() {
        val a = ActiveFiles()
        assertNull(a.current())
        a.start("mods/a.jar")
        a.start("config/deep/b.toml")
        assertEquals("b.toml", a.current())
        a.finish("config/deep/b.toml")
        assertEquals("a.jar", a.current())
        a.finish("mods/a.jar")
        assertNull(a.current())
    }

    private fun task(stage: TaskStage, progress: Float, msg: String? = null): Task {
        val t = Task.runTask(task = {})
        t.updateStage(stage)
        t.updateProgress(progress)
        t.updateMessage(msg?.let { androidText(it) })
        return t
    }

    @Test
    fun installSnapshotPicksRunningTaskAndFlagsProcessors() {
        val done = TitledTask(androidText(R.string.download_game_install_vanilla, "1.21.1"), null, task(TaskStage.COMPLETED, 1f))
        val running = TitledTask(androidText(R.string.download_game_install_base_install, "NeoForge"), null, task(TaskStage.RUNNING, 0.5f, "step"))
        val wait = TitledTask(androidText(R.string.download_install_clear_temp), null, task(TaskStage.PREPARING, -1f))
        val s = GameSetup.snapshot(listOf(done, running, wait))
        val d = s.details!!
        assertEquals(2, d.step)
        assertEquals(3, d.steps)
        assertTrue(d.processing)
        assertEquals(0.5f, d.taskFraction)
        assertEquals(androidText("step"), d.message)
        assertEquals(0.5, s.fraction!!.toDouble(), 0.001)
    }

    @Test
    fun installSnapshotDownloadTaskIsNotProcessing() {
        val dl = TitledTask(androidText(R.string.download_game_install_game_files_progress), null, task(TaskStage.RUNNING, -1f))
        dl.task.updateSpeed(2_500_000)
        val s = GameSetup.snapshot(listOf(dl))
        assertFalse(s.details!!.processing)
        assertNull(s.details!!.taskFraction)
        assertEquals(2_500_000L, s.details!!.speedBps)
        assertNotNull(s.signature)
    }

    @Test
    fun installSnapshotSignatureChangesWithMessage() {
        val t = task(TaskStage.RUNNING, 0.1f, "a")
        val list = listOf(TitledTask(androidText("x"), null, t))
        val s1 = GameSetup.snapshot(list).signature
        assertEquals(s1, GameSetup.snapshot(list).signature)
        t.updateMessage(androidText("b"))
        assertTrue(s1 != GameSetup.snapshot(list).signature)
    }
}
