package org.videolan.vlc.kaspresso.utils

import com.kaspersky.kaspresso.testcases.core.testcontext.TestContext

/**
 * Runs [check] for every item as a step of its own and fails once, at the end, with everything that went wrong.
 *
 * For lists of equal things (the toggles of a settings screen) a plain loop would stop at the first bad one and hide
 * the rest, and a test per item would pay for an activity start each time. A failed item still gets its own red
 * step, screenshot and view hierarchy dump: the exception passes through [TestContext.step] before it is collected.
 */
fun <T> TestContext<*>.stepForEach(items: Iterable<T>, describe: (T) -> String, check: (T) -> Unit) {
    val failures = mutableListOf<Pair<String, Throwable>>()
    items.forEach { item ->
        val name = describe(item)
        try {
            step(name) { check(item) }
        } catch (failure: Throwable) {
            failures += name to failure
        }
    }
    if (failures.isEmpty()) return
    val summary = failures.joinToString("\n") { (name, failure) -> "- $name: ${failure.message?.lineSequence()?.first()}" }
    throw AssertionError("${failures.size} of ${items.count()} failed:\n$summary", failures.first().second)
}
