package org.videolan.vlc.kaspresso.suites

/**
 * Marks the short set that answers one question: is this build worth testing at all?
 *
 * One path per area (launch, navigation, video, audio, browser, settings), a few minutes in total. Everything in the
 * package is the regression set, so there is no second annotation to forget: a new test is regression by default and
 * becomes smoke only on purpose.
 *
 * Selected by the runner argument `annotation=org.videolan.vlc.kaspresso.suites.Smoke` (`SUITE=smoke` in
 * scripts/ci_emulator_tests.sh), hence the runtime retention.
 */
@Retention(AnnotationRetention.RUNTIME)
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
annotation class Smoke
