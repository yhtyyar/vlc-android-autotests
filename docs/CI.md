# CI: the same suite in three pipelines

The suite runs on GitHub Actions, GitLab CI and Jenkins. The stages are the same everywhere; what differs
is how each system hands out a JDK, an Android SDK and an emulator. Everything that can be a script is a
script in `scripts/`, so a rule is written once and all three call it:

| script | what it owns |
|---|---|
| `scripts/lint_tests.sh` | the static rules: no `sleep`, no raw `onView` |
| `scripts/apply.sh` | the pinned upstream checkout, the build patch, the tests, the media fixtures |
| `scripts/ci_setup_android.sh` | commandline tools, Gradle 9.3.1 and the OS packages on a bare container |
| `scripts/boot_emulator.sh` | the AVD, the boot wait, the animation settings |
| `scripts/ci_emulator_tests.sh` | the run itself, the time limits, logcat and the artifacts |
| `scripts/run_report.py` | the run report: results, time, resources, logcat events ([REPORT.md](REPORT.md)) |

## What runs where

| Stage | GitHub Actions | GitLab CI | Jenkins |
|---|---|---|---|
| Unit tests of the scripts (`scripts/tests`) | `ci.yml` | job `lint:tests` | stage *Static checks* |
| No sleeps, no raw `onView` | `ci.yml`, step *No sleeps and no raw Espresso* | job `lint:tests` (`python:3.12-slim-bookworm`, seconds) | stage *Static checks* |
| Tests onto the pinned upstream | `ci.yml` and `emulator.yml` | every job that builds | stage *Apply tests onto pinned upstream* |
| Compile androidTest | `ci.yml` | job `compile:android-test` | stage *Compile androidTest* |
| debug APK + androidTest APK | `emulator.yml`, before the emulator starts | job `package:apks`, APKs as artifacts | stage *Build debug and androidTest APKs* + `archiveArtifacts` |
| Suite on an emulator | `emulator.yml` on `ubuntu-24.04` | job `emulator:suite`, runner tag `android-emulator` | stage *Kaspresso suite on emulator*, node label `android-emulator` |
| Mutation run (`docs/MUTATION.md`) | `workflow_dispatch` input `mutant` | job `emulator:mutation`, always manual, `allow_failure` | parameter `MUTANT`, build marked UNSTABLE |
| Test results | job summary (`run_report.py`) | `artifacts:reports:junit` → Tests tab and the MR widget | `junit` step → trend and per-test history |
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
| Parameters | `workflow_dispatch` inputs | pipeline `variables` with descriptions + `rules` | `parameters` (`API_LEVEL`, `SUITE`, `TEST_CLASS`, `MUTANT`, `RUN_EMULATOR`) |
| Where the Markdown summary goes | the job summary page | `ci-artifacts/summary.md` in the artifacts | `ci-artifacts/summary.md` in the artifacts |

`scripts/ci_emulator_tests.sh` writes GitHub's `::group::` and `::error::` annotations. GitLab and Jenkins
print them as ordinary lines; nothing breaks, the log is just a little noisier there.

## Which tests run

The phone script reads two environment variables, so the three pipelines only have to pass them on.

| `SUITE` | runner arguments | limit |
|---|---|---|
| `regression` (default, and every push to `main`) | `package=org.videolan.vlc.kaspresso`, `notPackage=….tests.tv` | 45 min |
| `smoke` | the same plus `annotation=org.videolan.vlc.kaspresso.suites.Smoke` | 20 min |

Any other value stops the script with an error. The TV tests are a subpackage of the same package, so without
`notPackage` the phone run would execute them too; they have their own script and workflow. `smoke` also stops
when no `annotation class Smoke` exists in `kaspresso/`: AndroidJUnitRunner drops an annotation filter whose class
it cannot load and runs everything instead.

`TEST_CLASS` is for debugging one failure cheaply: a comma list of fully qualified classes (or `class#method`),
passed as the runner's `class` argument. It replaces the suite filter; the time limit stays that of `SUITE`.

| | how to set them |
|---|---|
| GitHub Actions | *Run workflow* on `emulator.yml`: `suite`, `test_class` |
| GitLab CI | *Run pipeline*: variables `SUITE`, `TEST_CLASS` |
| Jenkins | *Build with Parameters*: `SUITE`, `TEST_CLASS` |
| by hand | `SUITE=smoke scripts/ci_emulator_tests.sh` |

A run fails when the suite fails, and also when the suite is green but the app process crashed or had an ANR, or
no test ran ([REPORT.md](REPORT.md)).

## Timeouts and retries

A retry is only where a failure says nothing about the product: nowhere near a test.

| | limit | retried |
|---|---|---|
| static check | 5 min | no |
| compile / package | 30–40 min | no |
| the suite itself (`connectedDebugAndroidTest`) | 45 min (20 for `smoke`) in `ci_emulator_tests.sh`, the job allows 75–90 | **no**: a red or hanging test is the result the run exists for, a hang is killed and reported as one |
| fetching the pinned upstream | — | Jenkins: `retry(2)`, the only network step of the build |
| emulator boot | `BOOT_TIMEOUT`, 600 s | Jenkins: `retry(2)` around `boot_emulator.sh` |
| the runner dying | — | GitLab: `retry.when: [runner_system_failure, stuck_or_timeout_failure]` only |

## What a runner or node needs

* **GitLab**: docker executor; for `emulator:suite` a runner tagged `android-emulator` whose container can
  open `/dev/kvm` (`privileged = true`, or `devices = ["/dev/kvm"]` in `config.toml`) on a host with
  hardware virtualisation. `boot_emulator.sh` stops in the first seconds when `/dev/kvm` is missing: an
  x86_64 image without KVM does not fail the suite, it drags it into the time limit half an hour later.
* **Jenkins**: a Linux node labelled `android-emulator` with `ANDROID_SDK_ROOT`, ffmpeg, python3, git and a
  writable `/dev/kvm` (nested virtualisation on a virtual node), plus the tools `jdk-17` and `gradle-9.3.1`
  in Global Tool Configuration. Plugins: Pipeline, Gradle, JUnit, Timestamper.
* Both: about 10 GB of free disk for the upstream checkout, the SDK and the Gradle caches.

## Not verified by a run

Honest list, because the badges in the README only cover GitHub Actions:

* **The GitLab pipeline and the Jenkinsfile have never been executed.** There is no GitLab runner and no
  Jenkins controller for this project, and no Gradle, emulator or Jenkins run was made locally. They are
  written from the GitHub workflows that *are* verified, not copied from a working installation elsewhere.
* Checked instead: `.gitlab-ci.yml` parses as YAML (PyYAML, with GitLab's `!reference` tag tolerated);
  `bash -n` on the new scripts; `scripts/lint_tests.sh` run for real — clean on `kaspresso/`, and exit 1
  with both rules reported on a sample file holding a `Thread.sleep` and an `onView`. The Jenkinsfile was
  not put through Jenkins' declarative linter.
* `SUITE`, `TEST_CLASS`, the run report step and the unit-test step have not been through a CI run. Checked
  instead: the script with stub `adb` and `gradle` (arguments and exit codes), the report on the artifacts of two
  earlier GitHub runs, the unit tests locally, and how the runner combines its filters in the AndroidX sources.
* The `ci.yml` change (the inline grep became `scripts/lint_tests.sh`) has not been through a GitHub run
  either; the script it calls has been run by hand with the same inputs.
* Names that a first run will confirm or correct: the commandline-tools build number in
  `ci_setup_android.sh`, the emulator's OS package names on the chosen base image, the APK glob
  `upstream/application/app/build/outputs/apk/**/*.apk`, and the Jenkins tool names.
* Nothing in these pipelines changes what the suite itself does not cover — the list stays the one in the
  README: no check that video frames are decoded, no Allure results on API 30, no Android TV, no physical
  devices, one API level verified (30).
