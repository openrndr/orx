# orx-kotlin-parser

Parse .kt (Kotlin) files and process the nodes found in their source code.

The module contains a Kotlin parser generated with [ANTLR](https://www.antlr.org/) from the
grammar of the [Kotlin language specification](https://github.com/Kotlin/kotlin-spec/),
plus a few helpers for pulling pieces of source code out of a file.
[orx-olive](https://github.com/openrndr/orx/tree/master/orx-jvm/orx-olive) uses it to find
the body of the `oliveProgram { }` block in a source file, so it can reload it as a script.

The parser only looks at syntax. It does not compile the code, resolve types or tell you
what a name refers to.

## Extracting a program

`extractProgram` returns the three parts needed to turn a program into a script:

```kotlin
val source = File("src/main/kotlin/MyProgram.kt").readText()
val programSource = extractProgram(source, programIdentifier = "program")

println(programSource.packageName)   // the package header as written, or null if there is none
println(programSource.imports)       // the import list as written
println(programSource.programLambda) // the code between the braces of `program { ... }`
```

`programIdentifier` is the name of the function whose trailing lambda should be extracted;
it defaults to `"program"`. When the name appears more than once, the first lambda is used.
All three parts are returned as they appear in the file, with comments and formatting kept.

## Writing your own extractor

The generated classes `KotlinLexer`, `KotlinParser` and `KotlinParserBaseListener` are in
the default package, so they are imported without a package name. To find something in a
file, extend `KotlinParserBaseListener`, override the `enter...` function of the grammar rule
you are interested in, and walk the parse tree with it:

```kotlin
class AnnotationsExtractor : KotlinParserBaseListener() {
    val result = mutableListOf<String>()

    override fun enterAnnotation(ctx: KotlinParser.AnnotationContext?) {
        ctx?.let { result.add(it.verbatimText()) }
    }
}

val parser = KotlinParser(CommonTokenStream(KotlinLexer(CharStreams.fromString(source))))
val root = parser.kotlinFile()

val extractor = AnnotationsExtractor()
ParseTreeWalker.DEFAULT.walk(extractor, root)
println(extractor.result)
```

The rule names are those of the grammar in [KotlinParser.g4](src/main/antlr/KotlinParser.g4).

Helpers:

 - `ParserRuleContext.verbatimText(marginLeft, marginRight)` returns the source code of a
   node exactly as written, including whitespace and comments. ANTLR's own `text` property
   drops them. The margins trim characters from the start and end, for example the braces
   of a lambda.
 - `PackageExtractor`, `ImportsExtractor` and `LambdaExtractor` are the listeners used by
   `extractProgram`. Each stores what it found in `result`.
 - `TreeUtils.toPrettyTree(root, parser.ruleNames.toList())` returns the parse tree as an
   indented string. Print it to discover which rules a piece of code is made of.

## Demo

[DemoParse01](src/demo/kotlin/DemoParse01.kt) reads its own source file and prints the
package, imports and annotations found in it.
