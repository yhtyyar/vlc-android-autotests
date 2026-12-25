# CI: the same suite in three pipelines

The suite is described for GitHub Actions, GitLab CI and Jenkins. **Only the GitHub workflows have ever run**; the other
two are written from them ([what that means](#not-verified-by-a-run)). The stages are the same; what differs is how each
system hands out a JDK, an Android SDK and an emulator. Everything that can be a script is a script in `scripts/`, so a
rule is written once and all three call it:

| script | what it owns |
|---|---|
| `scripts/lint_tests.sh` | the static rules: no `sleep`, no raw `onView` or `UiDevice` in a test, no text of the interface as a literal |
| `scripts/test_catalog.py` | the list of test cases in the README and in [TEST_CASES.md](TEST_CASES.md), generated from the tests |
| `scripts/migration_check.py` | every Espresso test of VLC has a row in [MIGRATION.md](MIGRATION.md) |
| `scripts/l10n_check.py` | the translations of VLC against a baseline ([LOCALIZATION.md](LOCALIZATION.md)) |
| `scripts/apply.sh` | the pinned upstream checkout, the build patch, the tests, the media fixtures |
| `scripts/ci_setup_android.sh` | commandline tools, Gradle 9.3.1 and the OS packages on a bare container |
| `scripts/boot_emulator.sh` | the AVD, the boot wait, the animation settings |
| `scripts/ci_emulator_tests.sh` | the run itself, the time limits, logcat and the artifacts |
| `scripts/ci_emulator_tv_tests.sh` | the same for the Android TV suite ([ANDROID_TV.md](ANDROID_TV.md)) |
| `scripts/run_report.py` | the run report: results, time, resources, logcat events ([REPORT.md](REPORT.md)) |
| `scripts/build_pages.sh` | the Allure reports of the phone and TV runs as one site, GitHub only |

## What runs where

| Stage | GitHub Actions | GitLab CI | Jenkins |
|---|---|---|---|
| Unit tests of the scripts (`scripts/tests`) | `ci.yml` | job `lint:tests` | stage *Static checks* |
| Static rules, test catalog | `ci.yml` | job `lint:tests` (`python:3.12-slim-bookworm`, seconds) | stage *Static checks* |
| Migration table, translations (both need the sources of VLC) | `ci.yml` | job `compile:android-test` | stage *Apply tests onto pinned upstream* |
| Tests onto the pinned upstream | `ci.yml` and `emulator.yml` | every job that builds | stage *Apply tests onto pinned upstream* |
| Compile androidTest | `ci.yml` | job `compile:android-test` | stage *Compile androidTest* |
| debug APK + androidTest APK | `emulator.yml`, before the emulator starts | job `package:apks`, APKs as artifacts | stage *Build debug and androidTest APKs* + `archiveArtifacts` |
| Phone regression on an emulator | `emulator.yml` on `ubuntu-24.04`, three parallel jobs | job `emulator:regression`, three parallel jobs, runner tag `android-emulator` | stage *Kaspresso suite on emulator*, one after another on the node labelled `android-emulator` |
| Another set or single classes | the same workflow, one job | job `emulator:selection` | the same stage |
| Android TV suite | `emulator-tv.yml`, manual | — | — |
| Mutation run (`docs/MUTATION.md`) | `workflow_dispatch` input `mutant` | job `emulator:mutation`, always manual, `allow_failure` | parameter `MUTANT`, build marked UNSTABLE |
| Test results | job summary (`run_report.py`); the Allure report of a full run of `main` goes to the `gh-pages` branch | `artifacts:reports:junit` → Tests tab and the MR widget | `junit` step → trend and per-test history |
| Artifacts (JUnit XML, Gradle HTML report, logcat, screenshots, video) | `upload-artifact`, 14 days | `artifacts:paths`, 14 days | `archiveArtifacts`, last 10 builds |

## Where they really differ

| | GitHub Actions | GitLab CI | Jenkins |
|---|---|---|---|
| JDK 17 | `actions/setup-java` | image `eclipse-temurin:17-jdk` | tool `jdk-17` |
| Android SDK | `android-actions/setup-android` | `scripts/ci_setup_android.sh` | provisioned on the node (the same script can do it) |
| Gradle 9.3.1 (upstream ships no wrapper) | `gradle/actions/setup-gradle` | `scripts/ci_setup_android.sh` | tool `gradle-9.3.1` |
| Emulator | `reactivecircus/android-emulator-runner`, AVD snapshot cached | `scripts/boot_emulator.sh` in a container that can open `/dev/kvm` | `scripts/boot_emulator.sh` on the node |
| Gradle cache | the setup-gradle action | `cache:` keys under `$CI_PROJECT_DIR` (GitLab caches nothing outside it) | the node's `~/.gradle`, kept clean by `disableConcurrentBuilds()` |
| Upstream checkout | fresh clone every run | fresh clone every job (the checkout plus Gradle's build directory is gigabytes, so it is not cached) | the workspace survives, so the clone is reused |
| Isolation between runs | a new VM every time | a new container every job | the same workspace: the pipeline resets `upstream/` before `apply.sh`, otherwise a mutation build would leave the broken app behind for the next one |
| Heavy run triggered by | push to `main` touching tests/scripts/patches, plus manual | schedule, *Run pipeline*, or a manual button (never on a plain push) | nightly `cron('H 2 * * *')`, or the `RUN_EMULATOR` parameter |
| Parameters | `workflow_dispatch` inputs (`suite`, `test_class`, `mutant`) | pipeline `variables` with descriptions + `rules` | `parameters` (`API_LEVEL`, `SUITE`, `TEST_CLASS`, `MUTANT`, `RUN_EMULATOR`) |
| Where the Markdown summary goes | the job summary page | `ci-artifacts/summary.md` in the artifacts | `ci-artifacts/summary.md` in the artifacts |

`scripts/ci_emulator_tests.sh` writes GitHub's `::group::` and `::error::` annotations. GitLab and Jenkins
print them as ordinary lines; nothing breaks, the log is just a little noisier there.

## Which tests run

`scripts/ci_emulator_tests.sh` reads environment variables, so the pipelines only have to pass them on.

| `SUITE` | what runs | limit |
|---|---|---|
| `regression` (default, and every push to `main`) | every phone test but the perf set | 45 min per part, 120 min in one go |
| `smoke` | the tests with `@Smoke` | 20 min |
| `perf` | the tests with `@Perf`, then five cold starts measured with `am start -W` | 40 min |
| `upstream` | the Espresso tests of VLC itself, the baseline of [MIGRATION.md](MIGRATION.md) | 60 min |

Any other value stops the script with an error. The sets are the runner's own filters (`package`, `notPackage`,
`annotation`, `notAnnotation`). The TV tests are a subpackage of the phone ones, so `notPackage` keeps them out; they have
their own script and workflow. AndroidJUnitRunner drops an annotation filter whose class it cannot load and runs
everything instead, so the script first looks for both annotations in `kaspresso/`.

`PART` splits the regression, because one emulator needs over an hour for all of it: `browser` and `lists-and-settings`
name their packages, `core` is everything that is not in those two, so a new package of tests cannot be left out.

`TEST_CLASS` is for debugging one failure cheaply: a comma list of fully qualified classes (or `class#method`),
passed as the runner's `class` argument. It replaces the suite filter; the time limit stays that of `SUITE`. On GitHub
keep the list under about 340 characters: it is part of the name of the concurrency group, and a longer name stops the
workflow before the first step.

`ADB_SERVER=true` starts Kaspresso's `adbserver-desktop.jar` (checked against a known hash) and a small live stream on
the host. The tests that lose the network, take a phone call or play a stream need them and are skipped without. All
three pipelines set it.

| | how to set them |
|---|---|
| GitHub Actions | *Run workflow* on `emulator.yml`: `suite`, `test_class`, `mutant` |
| GitLab CI | *Run pipeline*: variables `SUITE`, `TEST_CLASS`, `MUTANT` |
| Jenkins | *Build with Parameters*: `SUITE`, `TEST_CLASS`, `MUTANT` |
| by hand | `SUITE=smoke scripts/ci_emulator_tests.sh` |

A run fails when the suite fails, and also when the suite is green but the app process crashed or had an ANR, or
no test ran ([REPORT.md](REPORT.md)).

## Timeouts and retries

A retry is only where a failure says nothing about the product: nowhere near a test.

| | limit | retried |
|---|---|---|
| static check | 5 min | no |
| compile / package | 30–40 min | no |
| the suite itself (`connectedDebugAndroidTest`) | the table above, in `ci_emulator_tests.sh`; the job allows 75 min on GitHub, 90 on GitLab, 150 on Jenkins | **no**: a red or hanging test is the result the run exists for, a hang is killed and reported as one |
| fetching the pinned upstream | — | Jenkins: `retry(2)`, the only network step of the build |
| emulator boot | `BOOT_TIMEOUT`, 600 s | Jenkins: `retry(2)` around `boot_emulator.sh` |
| the runner dying | — | GitLab: `retry.when: [runner_system_failure, stuck_or_timeout_failure]` only |

## What a runner or node needs

* **GitLab**: docker executor; for the `emulator:*` jobs a runner tagged `android-emulator` whose container can
  open `/dev/kvm` (`privileged = true`, or `devices = ["/dev/kvm"]` in `config.toml`) on a host with
  hardware virtualisation. `boot_emulator.sh` stops in the first seconds when `/dev/kvm` is missing: an
  x86_64 image without KVM does not fail the suite, it drags it into the time limit half an hour later.
* **Jenkins**: a Linux node labelled `android-emulator` with `ANDROID_SDK_ROOT`, ffmpeg, python3, git and a
  writable `/dev/kvm` (nested virtualisation on a virtual node), plus the tools `jdk-17` and `gradle-9.3.1`
  in Global Tool Configuration. Plugins: Pipeline, Gradle, JUnit, Timestamper.
* Both: about 10 GB of free disk for the upstream checkout, the SDK and the Gradle caches.

## Not verified by a run

The badges in the README cover GitHub Actions only.

* **The GitLab pipeline and the Jenkinsfile have never been executed.** There is no GitLab runner and no Jenkins for this
  project. They call the scripts that the GitHub workflows run, and the steps around them are written from those
  workflows, not copied from a working installation.
* Checked instead: `.gitlab-ci.yml` parses as YAML (PyYAML, with GitLab's `!reference` tag tolerated), `bash -n` on the
  scripts. GitLab's own linter has not seen the file, and Jenkins' declarative linter has not seen the Jenkinsfile.
* A first run will confirm or correct: the build number of the command-line tools in `ci_setup_android.sh`, the names of
  the OS packages on the chosen base image, the APK glob `upstream/application/app/build/outputs/apk/**/*.apk`, the
  Jenkins tool names, and whether the whole regression fits into 120 minutes on one Jenkins node.
* What the suite itself does not cover is in the [README](../README.md#ci).
