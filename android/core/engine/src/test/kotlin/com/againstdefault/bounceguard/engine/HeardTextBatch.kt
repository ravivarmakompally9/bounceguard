package com.againstdefault.bounceguard.engine

import org.junit.Test
import java.io.File

/** Not a check: cleans a file of heard lines with the app's own HeardText (for Money Brain training data).
 *  Runs only when HEARD_IN is set: HEARD_IN=in.txt HEARD_OUT=out.txt ./gradlew :core:engine:test --tests '*HeardTextBatch*' */
class HeardTextBatch {
    @Test fun clean() {
        val input = System.getenv("HEARD_IN") ?: return
        File(System.getenv("HEARD_OUT")).writeText(File(input).readLines().joinToString("\n") { HeardText.clean(it) } + "\n")
    }
}
