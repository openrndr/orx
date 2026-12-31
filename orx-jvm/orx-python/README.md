# orx-python

Utilities for invoking Python interpreters and managing Python virtual environments.

Useful when a program depends on a tool that only exists as a Python package: the program
can create its own virtual environment, install the package into it and call it, without
asking the user to set anything up beyond installing Python.
[orx-axidraw](https://github.com/openrndr/orx/tree/master/orx-jvm/orx-axidraw) uses it to
install and run the AxiDraw command line tools.

Python is not bundled. Python 3 must be installed and available on the `PATH`.

## Usage

```kotlin
// the Python found on the PATH: `python3`, or `python.exe` on Windows
val python = systemPython()
println(python.version()) // for example "Python 3.12.3", or null if it could not be run

// create a virtual environment in the given folder, unless it already exists
val venv = python.createVirtualEnv("my-venv")

// install a package into it, then run it
venv.interpreter.invokePython(listOf("-m", "pip", "install", "numpy"))
val result = venv.interpreter.invokePython(
    listOf("-c", "import numpy; print(numpy.linspace(0.0, 1.0, 5))")
)

if (result.errorCode == 0) {
    println(result.output)
} else {
    println(result.error)
}
```

## API

 - `systemPython()` returns a `PythonInterpreter` for the Python on the `PATH`.
 - `PythonInterpreter(executable)` wraps any Python executable, given its name or path.
 - `PythonInterpreter.invokePython(arguments)` runs the interpreter with the given command
   line arguments and returns an `ExecutionResult` holding the `errorCode` (the exit code of
   the process), `output` (stdout) and `error` (stderr).
 - `PythonInterpreter.version()` returns the output of `python --version`, or `null` when
   that fails.
 - `PythonInterpreter.createVirtualEnv(path, reinstall = false)` runs `python -m venv path`
   if the folder does not exist yet, or always when `reinstall` is true, and returns a
   `VirtualEnvironment`.
 - `VirtualEnvironment.interpreter` is the `PythonInterpreter` inside the virtual
   environment. Packages installed through it stay inside the environment.
 - `VirtualEnvironment.remove()` deletes the folder of the virtual environment.

## Things to know

 - `invokePython` blocks until the Python process exits. Call it from a thread or a
   coroutine when the script takes long and the program has to keep drawing.
 - While the process runs, each line it prints is echoed to the console, prefixed with
   `stdout:` or `stderr:`.
 - A script that fails does not throw: check `errorCode`. An exception is thrown only when
   the interpreter cannot be started at all, which usually means Python is not installed.
<!-- __demos__ -->
## Demos