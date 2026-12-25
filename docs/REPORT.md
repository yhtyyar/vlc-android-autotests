# The run report

`scripts/run_report.py` reads the artifacts of one run and answers three questions: what passed, where the time
went, and what the app did while the tests were green. CI runs it after the suite; by hand:

```bash
python3 scripts/run_report.py ci-artifacts
python3 scripts/run_report.py ci-artifacts --compare earlier/report/run-report.json --threshold 20
```

The Markdown goes to stdout (the job summary on GitHub) and to `ci-artifacts/report/run-report.md`; the same data
is in `run-report.json`. `python3 -m unittest discover -s scripts/tests` tests the parser.

## Where the data comes from

| Data | Source |
|---|---|
| results, test times, failure text | JUnit XML written by Gradle |
| TC ids | `@Description("TC-…")` in `kaspresso/**/*.kt` |
| suite, API level, product | `device.txt`, written by the CI script |
| suite step time | `started` / `finished` marks written by the CI script around the Gradle task |
| resources per test | `TestMetrics: {json}` lines the tests write to logcat |
| resources per state, memory over cycles | `PerfSample: {json}` lines of the perf suite |
| cold start | `cold-start.txt`, the output of `am start -S -W` |
| crashes, ANRs, errors, frames, GC | `logcat.txt` |

A missing source gives `—` or a sentence saying so, never a zero.

## Time

* **Sum of test times**: the `time` of every JUnit test case. It includes each test's rules, setup and teardown.
* **Instrumentation run**: from `run started` to `run finished` in logcat. The difference to the sum is time the
  runner spent between tests.
* **Suite step**: the whole `connectedDebugAndroidTest` task, so it also has Gradle's up-to-date checks and the APK
  install. It is the closest number to "what did the run cost", without the emulator boot and the build.
* **Setup / steps** (five slowest): `setup_ms` against the rest of `wall_ms`, only with `TestMetrics`.

## Resources per test

| Column | Meaning |
|---|---|
| CPU | process CPU time / wall time of the test; above 100% means more than one core was busy |
| PSS before / after / delta | proportional set size of the app process: its memory, shared pages split between the sharers |
| Java / native heap | heap in use at the end of the test |
| Threads, FDs | threads and open file descriptors of the process |
| GCs, GC ms | collections during the test and the time they took |
| Frames, Slow | frames drawn and the share of janky ones |
| Frame p50 / p90 / p99 | frame duration percentiles |

The values are measured by the tests; the report only computes CPU %, the delta and the share of slow frames. A
field a test did not write is shown as `—`.

**From the first test to the last** compares PSS, threads and descriptors after the first and the last test. All
tests run in one process, so growth can be a leak or a cache that fills once. One run cannot tell them apart.

## The perf suite

`SUITE=perf` (GitHub: workflow **Emulator**, input `suite`) runs the tests marked `@Perf` and nothing else; smoke and
regression leave them out. The report then has a section "What the app costs".

* **Cold start**: `am start -S -W` five times from the host, after the tests, `TotalTime`. A start that Android does not
  call `COLD` is left out and counted. The library then holds the media the tests have left there.
* **States** (TC-026.1 … TC-026.4): the app is left alone at rest for three windows of 20 s, or plays for three windows of
  60 s. Each window gives the CPU time of the process over the time passed, memory at its end and the frames drawn. After
  each window the test checks that the app is still in that state.
* **Memory left behind** (TC-026.5): a video is opened and closed twice to fill the caches, then ten more times; memory is
  read after a garbage collection. The slope of the line through the ten values is the growth per video. It is the only
  number with a limit (4 MB), because growth means the same on every device; the mutant `leak-per-video` shows that the
  limit works.

The table has the median and the range. The tests run inside the process of the app, so their own memory and processor
time are included, and the emulator draws in software: these are numbers for comparing, not the cost on a phone.

## Logcat

Events are split into those of the app process (`org.videolan.vlc.debug`, which also hosts the tests) and those of
every other process. Each is attributed to the test that was running, from the `TestRunner: started:` and
`finished:` lines. That is the moment it was logged: an object leaked by one test and found by the garbage
collector later is listed under the later test.

* **Java crash, native crash, ANR.** `--fail-on crash,anr` turns a green run red when the app process had one.
  The CI script uses `--fail-on crash,anr,empty` (`empty`: no test ran), except in a mutation run.
  The check also fails when there is no logcat of the app to look at.
* **Exceptions** at level E or W that come with a stack, grouped by class and the first `org.videolan` frame.
  Stacks logged by the test framework while it retries are skipped: a failure that counts is in JUnit.
* **StrictMode, leaked windows and connections, libvlc errors** (tags `VLC`, `VLC-std`, level E).
* **Main thread**: `Skipped N frames` from Choreographer and `Davey!` (a frame over 700 ms).
* **GC**: ART logs only some collections (the slow ones among them), so the count is a lower bound.

`scripts/log_allowlist.json` holds what has been looked at and is harmless: a regular expression over
`category: signature | first message` and the reason. Everything else is listed as **new**. The list hides
nothing: known events are counted and shown with their reason. It does not affect `--fail-on`.

## Comparing two runs

`--compare` warns about a passed test whose time or PSS grew by more than `--threshold` percent. It never fails
the run, and no baseline is stored in the repository: download the artifact of an earlier run and point to its
`run-report.json`. Emulator times vary between runs of the same commit (the two runs of `c9bb3f7` summed to 22.4
and 20.4 minutes), so a single warning is a reason to look, not a regression.

## A real example

Run [51568048081](https://github.com/yhtyyar/vlc-android-autotests/actions/runs/51568048081) (API 30 emulator,
commit `c9bb3f7`), report built from its artifact. The run predates `TestMetrics` and the step marks, so it has no
resource table and no suite step time.

```
passed 21, failed 0, skipped 0
Sum of test times: 1345 s (22.4 min)
Instrumentation run: 1346 s

| Category                     | App: new | App: known | Other processes |
| Java crash / native / ANR    |        0 |          0 |               0 |
| Exception with a stack (E/W) |        2 |          1 |             238 |
| StrictMode violation         |        0 |          0 |              10 |
| libvlc error line            |        7 |       2308 |               0 |

new: 2x java.lang.AssertionError: VLCObject (MediaList, Media) finalized but not natively released
GC lines: 23, 8.7 s in total; Java heap in use after GC: first 5.9 MB, last 41.0 MB
```

The two assertions are libvlc objects that reached the finalizer without `release()`. They were logged during
TC-008; which code created them is not known from the log. Most of the known libvlc lines are one thing: 712 probes of
ordinary folders as DVD discs, three lines each.

## What the report does not prove

* **Not a phone.** The CI emulator draws in software (`swiftshader_indirect`) on a shared host. CPU, frame and
  time numbers are comparable between runs on that emulator at best, and say nothing about a device.
* **Not a leak detector.** See above: one run, one process.
* **Not a profiler.** Per-test numbers include the test framework, which runs inside the app process: screenshots,
  view dumps and retries cost CPU and memory too.
* **Silence is limited.** Only the listed patterns are looked for, and logcat can drop lines under load.
