package org.videolan.vlc.kaspresso.suites

/**
 * Marks the tests that measure what VLC costs instead of checking what it does. They keep the app in one state for
 * minutes, so they are neither smoke nor regression: `SUITE=perf` in scripts/ci_emulator_tests.sh runs them and nothing
 * else (runner argument `annotation`), every other suite leaves them out (`notAnnotation`).
 */
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
annotation class Perf
