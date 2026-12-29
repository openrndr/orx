# orx-osc

Use Open Sound Control to send and receive messages
from other OSC enabled programs in the same or a different computer.

OSC is a simple network protocol that many audio, video and lighting programs understand. Use it to
control your program from a phone, to play sounds in SuperCollider, Pure Data or Max, or to let
several computers work together. orx-osc is a wrapper around
[JavaOSC](https://github.com/hoijui/JavaOSC).

## Usage

```kotlin
import org.openrndr.application
import org.openrndr.extra.osc.OSC

fun main() = application {
    program {
        val osc = OSC(portIn = 9000, portOut = 9001)
        var radius = 100.0

        osc.listen("/radius") { address, message ->
            radius = (message[0] as Float).toDouble()
        }
        mouse.buttonDown.listen {
            osc.send("/click", it.position.x, it.position.y)
        }
        extend {
            drawer.circle(drawer.bounds.center, radius)
        }
    }
}
```

A message has an address that starts with a slash, and a list of values.

## Addresses and ports

`portIn` is the port you listen on, and `portOut` the port you send to. In the other program it's
the other way around.

Messages go to your own computer unless you pass an address:

```kotlin
val osc = OSC(InetAddress.getByName("192.168.1.20"), portIn = 9000, portOut = 9001)
```

Incoming messages are accepted from any computer that can reach yours.

Without arguments, `OSC()` uses 57110 for both ports, the default port of the SuperCollider server.
Pick a different `portIn` if that server runs on the same computer. The incoming port is taken as soon
as you create an `OSC` object, even if you only send, and only one program can have it. A
`BindException: Address already in use` means that something else got it first.

## Receiving

The values arrive as a `List<Any>`, so cast them to what the sender uses. That's `Float` for most
programs and phone apps, but you may also get an `Int`, `Double`, `String` or `Boolean`. If you aren't
sure, print them:

```kotlin
osc.listen("/some/address") { address, message ->
    println("$address ${message.map { "$it (${it::class.simpleName})" }}")
}
```

Get the casts right. An exception in your listener, such as a failed cast, ends the thread that
receives messages, and from then on nothing comes in. When a sender mixes types,
`(message[0] as Number).toDouble()` accepts all the numeric ones.

An address can have wildcards. `/fader/*` receives `/fader/1` and `/fader/2`, but not `/fader/1/x`.
The `address` argument tells you which one it was.

Listeners run on a thread of their own, so don't draw in them. Set a variable and use it in `extend`,
like `radius` above.

`osc.removeListener("/radius")` stops listening. It takes the same address you gave to `listen`, and
only knows about the last listener you added for it.

### Binding a property

If all you want is to copy a number into a `Double` property, `bind` is shorter. It's only available
inside the `OSC` object, so wrap it in a `with`:

```kotlin
val settings = object {
    var radius = 100.0
    var opacity = 1.0
}
with(osc) {
    "/radius" bind settings::radius
    "/opacity" bind settings::opacity
}
```

It takes the first value of a message if it's a `Float` or `Double`. 
Other types like `Int` or `String` are ignored.

## Sending

`send` takes an address and any number of values. Mind the types here too. `1`, `1.0` and `1.0f` are
three different things in OSC, and quite a few programs only understand the last one, so try
`toFloat()` when a value doesn't seem to arrive.

```kotlin
osc.send("/maxmsp/filter", 500, "hz")
osc.send("/volume", 0.5f)
```

OSC doesn't confirm that messages arrive. You may see "Could not connect to OUT port" in the log when
no program on the receiving side has the port open, but no error doesn't mean it worked.

## Further reading

The OPENRNDR guide has a [section on OSC](https://guide.openrndr.org/ORX/OSC/). To drive a program from
a timeline or from hardware, have a look at [orx-chataigne](../orx-chataigne/), which builds on this
module.
