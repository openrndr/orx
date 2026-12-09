# orx-crash-handler

Extension for reporting unhandled exceptions.

`CrashHandler` catches exceptions nobody else handled, reports them (for example to a Slack
channel) and then exits the program. It is meant for programs that run unattended, such as installations, where a supervisor
(a shell loop, systemd, a launch agent) restarts the program after it exits. Instead of a
silently frozen or closed window, somebody gets notified with the stack trace.

## Usage

```kotlin
fun main() = application {
    program {
        extend(CrashHandler()) {
            name = "lobby-installation"
            vncHost = "192.168.1.20"
            slack {
                authToken = System.getenv("SLACK_AUTH_TOKEN")
                channelId = System.getenv("SLACK_CHANNEL_ID")
            }
        }
        extend {
            // an exception thrown here is reported
        }
    }
}
```

 - `name` identifies the program in the reports. It defaults to the name of the program.
 - `vncHost` is optional. When set, reports include a link to `vnc://<vncHost>`.
 - `reporters` is the list of reporters called on a crash. `slack { }` adds one to it.

## What happens on a crash

`CrashHandler` installs itself as the default uncaught exception handler of the JVM, so it
sees exceptions from any thread. When one arrives it:

 1. logs the exception
 2. calls every reporter; a reporter that fails is logged and does not stop the others
 3. writes the current time to a file called `<program name>.crash` in the working directory
 4. waits 60 seconds if the previous crash was less than 60 seconds ago
 5. exits the JVM with exit code 1

The pause in step 4 keeps a program that crashes at startup from being restarted in a tight
loop and flooding the reporters.

## Reporting to Slack

`SlackReporter` posts a message to a channel saying there is a problem with the program,
with a "VNC into ..." button when `vncHost` is set, and then posts the stack trace as a reply
in the thread of that message.

It needs:

 - `authToken`: the token of a Slack app that is allowed to post messages (`chat:write`) and
   has been added to the channel
 - `channelId`: the ID of the channel to post to

Keep the token out of the source code, for instance by reading it from an environment
variable as in the example above.

## Custom reporters

To report somewhere else, extend `Reporter` and add an instance to `reporters`:

```kotlin
class FileReporter(handler: CrashHandler) : Reporter(handler) {
    override fun reportCrash(throwable: Throwable) {
        File("${handler.name}-crash.log").appendText(throwable.stackTraceToString())
    }
}

extend(CrashHandler()) {
    reporters.add(FileReporter(this))
}
```

`reportCrash` runs while the program is going down, so keep it short and blocking: the JVM
exits as soon as all reporters have returned.

## Demo

[DemoCrashHandler01](src/demo/kotlin/DemoCrashHandler01.kt) throws an exception on the first
frame and reports it to Slack.
