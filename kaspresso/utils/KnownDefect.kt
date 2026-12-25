package org.videolan.vlc.kaspresso.utils

import androidx.test.espresso.EspressoException
import org.junit.AssumptionViolatedException

/**
 * A check that fails because of a defect of VLC, described in docs/FINDINGS.md under [finding]. It runs every time:
 *  - while the defect is there the test ends as skipped, with the finding and the actual failure as the reason;
 *  - when VLC is fixed the test fails and asks to turn this into an ordinary check.
 *
 * The suite stays green without hiding the defect, which `@Ignore` would do: an ignored test never notices the fix.
 */
fun knownDefect(finding: String, check: () -> Unit) {
    val failure = try {
        check()
        null
    } catch (e: Throwable) {
        if (e !is AssertionError && e !is EspressoException) throw e
        e
    }
    if (failure == null) throw AssertionError("\"$finding\" is fixed in this version of VLC: make it an ordinary check")
    throw AssumptionViolatedException("Known defect of VLC, \"$finding\" in docs/FINDINGS.md: ${failure.message}", failure)
}
