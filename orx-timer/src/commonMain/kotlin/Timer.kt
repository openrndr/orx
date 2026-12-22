package org.openrndr.extra.timer

import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.yield
import org.openrndr.Program
import org.openrndr.launch

/**
 * Runs [action] once, [delayInSeconds] after this call.
 *
 * The delay is measured with the program clock, see [repeat].
 *
 * @return the [Job] that waits for the delay; cancel it to call off [action]
 */
fun Program.timeOut(delayInSeconds: Double, action: () -> Unit): Job = repeat(1.0, 1, delayInSeconds, action)

/**
 * Runs [action] every [intervalInSeconds] seconds.
 *
 * Time is read from the program's [seconds][Program.seconds], so the timer follows a replaced clock, like the frame
 * clock that `ScreenRecorder` installs while it records. The timer is checked once per frame, before the frame is
 * drawn, and [action] runs on the program's thread. Run `n` is due at `initialDelayInSeconds + n * intervalInSeconds`
 * after this call. When a frame takes longer than the interval, the runs that fell due during it are made up back to
 * back in the next frame.
 *
 * @param intervalInSeconds the time between two runs, must be greater than 0
 * @param count the number of runs, null to repeat until the returned [Job] is cancelled
 * @param initialDelayInSeconds the time until the first run
 * @return the [Job] that runs [action]; cancel it to stop the timer
 */
fun Program.repeat(
    intervalInSeconds: Double,
    count: Int? = null,
    initialDelayInSeconds: Double = 0.0,
    action: () -> Unit
): Job {
    require(intervalInSeconds > 0.0) { "intervalInSeconds must be greater than 0, got $intervalInSeconds" }
    val start = seconds + initialDelayInSeconds
    var repetitions = 0

    return launch {
        while (isActive && (count == null || repetitions < count)) {
            val launchTime = start + repetitions * intervalInSeconds
            while (seconds < launchTime) {
                yield()
            }
            action()
            repetitions++
        }
    }
}
