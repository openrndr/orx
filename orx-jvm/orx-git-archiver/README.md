# orx-git-archiver

Commit your code to Git each time you save a screenshot.

Then you can find an old screenshot that you like, 
and its name tells you which version of the code made it.

## Usage

```kotlin
import org.openrndr.application
import org.openrndr.extensions.Screenshots
import org.openrndr.extra.gitarchiver.GitArchiver

fun main() = application {
    program {
        extend(GitArchiver())
        extend(Screenshots())
        extend {
            drawer.circle(drawer.bounds.center, 200.0)
        }
    }
}
```

Press the space bar to take a screenshot. First all uncommitted changes are committed, with a message like
"auto commit from MyProgram". Then the screenshot is saved under its usual name with the short commit hash at
the end. To go back to the code of a screenshot whose name ends in `-3f2a91c.png`, run `git checkout 3f2a91c`.

If your code didn't change since the last commit, GitArchiver doesn't create a new one, 
The screenshot gets the hash of the last commit.

Your project has to be a Git repository with at least one commit.

## What gets committed

Everything that `git add .` picks up in the folder the program runs in, new files included. That's normally
the root of your project. Before you start, check that your `.gitignore` covers whatever you don't want in the
history. The one in
[openrndr-template](https://github.com/openrndr/openrndr-template/blob/master/.gitignore) 
ignores `screenshots/` and `video/`.

The commits go to the current branch.

GitArchiver runs the git command. If that isn't installed it falls back to 
a built-in version, which only works if the program runs in the root of the repository.

## Recording videos

`ScreenRecorder` picks its file name when the program starts, so for videos the commit has to
happen at that point too. Set `commitOnRun`, and add `GitArchiver` before the recorder, otherwise the hash
won't be in the name:

```kotlin
extend(GitArchiver()) {
    commitOnRun = true
}
extend(ScreenRecorder())
```

With `commitOnRun`, GitArchiver still commits your changes when you take a screenshot. To commit only when the program starts, 
set commitOnRequestAssets = false as well.

## Using the hash yourself

Extensions that save files can ask the program for a name and a set of properties through
`program.assetMetadata()`. GitArchiver adds the hash to both. The name is in `assetBaseName`, and the hash by
itself is in `assetProperties["git-commit-hash"]`. This saves an SVG next to each screenshot, with the same
hash:

```kotlin
produceAssets.listen {
    File("${it.assetMetadata.assetBaseName}.svg").writeText(composition.toSVG())
}
```

## See also

[orx-git-archiver-gradle](../orx-git-archiver-gradle/) turns the screenshots and the code behind them into a
Markdown page.

<!-- __demos__ -->
## Demos