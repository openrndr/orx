import kotlinx.coroutines.Job
import org.openrndr.ProgramImplementation
import org.openrndr.extra.timer.repeat
import org.openrndr.extra.timer.timeOut
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * Runs the timers without a window, so the same tests run on the JVM, JS and wasm. The program's clock is set by
 * hand and its coroutines are run once per simulated frame.
 */
class TestTimer {
    private var time = 0.0
    private val program = ProgramImplementation().apply { clock = { time } }

    /** Moves the program clock to [seconds] and runs the coroutines that are waiting for the frame. */
    private fun frameAt(seconds: Double) {
        time = seconds
        program.updateFrameSecondsFromClock()
        program.dispatcher.execute()
    }

    @Test
    fun repeatRunsOnceEveryInterval() {
        var runs = 0
        program.repeat(1.0) { runs++ }

        frameAt(0.0)
        assertEquals(1, runs, "the first run comes right away")
        frameAt(0.5)
        assertEquals(1, runs)
        frameAt(1.0)
        assertEquals(2, runs)
        frameAt(1.5)
        assertEquals(2, runs)
        frameAt(2.5)
        assertEquals(3, runs)
    }

    @Test
    fun repeatHonorsCountAndInitialDelay() {
        var runs = 0
        val job = program.repeat(0.5, count = 3, initialDelayInSeconds = 1.0) { runs++ }

        frameAt(0.0)
        frameAt(0.9)
        assertEquals(0, runs)
        frameAt(1.0)
        assertEquals(1, runs)
        frameAt(1.5)
        assertEquals(2, runs)
        frameAt(2.0)
        assertEquals(3, runs)
        frameAt(5.0)
        assertEquals(3, runs)
        assertTrue(job.isCompleted)
    }

    @Test
    fun repeatCountsFromTheCall() {
        frameAt(5.0)
        var runs = 0
        program.repeat(1.0, initialDelayInSeconds = 1.0) { runs++ }

        frameAt(5.5)
        assertEquals(0, runs)
        frameAt(6.0)
        assertEquals(1, runs)
        frameAt(7.0)
        assertEquals(2, runs)
    }

    @Test
    fun repeatMakesUpMissedRunsInOneFrame() {
        var runs = 0
        program.repeat(0.25) { runs++ }

        frameAt(0.0)
        assertEquals(1, runs)
        frameAt(1.0)
        assertEquals(5, runs, "the runs due at 0.25, 0.5, 0.75 and 1.0 all happen in this frame")
    }

    @Test
    fun timeOutRunsOnceAfterTheDelay() {
        var runs = 0
        program.timeOut(1.0) { runs++ }

        frameAt(0.0)
        frameAt(0.99)
        assertEquals(0, runs)
        frameAt(1.0)
        assertEquals(1, runs)
        frameAt(3.0)
        assertEquals(1, runs)
    }

    @Test
    fun cancelStopsRepeat() {
        var runs = 0
        val job = program.repeat(0.25) { runs++ }

        frameAt(0.0)
        job.cancel()
        frameAt(1.0)
        assertEquals(1, runs)
        assertTrue(job.isCancelled)
    }

    @Test
    fun cancelCallsOffTimeOut() {
        var runs = 0
        val job = program.timeOut(1.0) { runs++ }

        frameAt(0.0)
        job.cancel()
        frameAt(2.0)
        assertEquals(0, runs)
    }

    @Test
    fun cancelFromTheActionStopsMakeUpRuns() {
        var runs = 0
        lateinit var job: Job
        job = program.repeat(0.25) {
            runs++
            if (runs == 2) job.cancel()
        }

        frameAt(0.0)
        frameAt(2.0)
        assertEquals(2, runs)
    }

    @Test
    fun repeatRejectsIntervalsThatAreNotPositive() {
        assertFailsWith<IllegalArgumentException> { program.repeat(0.0) {} }
        assertFailsWith<IllegalArgumentException> { program.repeat(-1.0) {} }
        assertFailsWith<IllegalArgumentException> { program.repeat(Double.NaN) {} }
    }
}
