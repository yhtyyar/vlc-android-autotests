// Jenkins pipeline for the Kaspresso suite: the same stages as .github/workflows/ci.yml,
// .github/workflows/emulator.yml and .gitlab-ci.yml. Side-by-side comparison: docs/CI.md.
//
// The logic is not in this file. It is in scripts/lint_tests.sh, scripts/apply.sh,
// scripts/boot_emulator.sh and scripts/ci_emulator_tests.sh, so a rule changed there changes every CI.
//
// The node labelled "android-emulator" has to provide:
//   * JDK 17 and Gradle 9.3.1 as tools named "jdk-17" and "gradle-9.3.1" in Global Tool Configuration
//     (upstream VLC for Android commits no Gradle wrapper, so the version comes from outside);
//   * ANDROID_SDK_ROOT pointing at an Android SDK, plus ffmpeg, python3 and git;
//   * a writable /dev/kvm. The x86_64 image has no usable software fallback: without KVM the suite does
//     not fail, it crawls into its 45-minute limit. On a virtual node that means nested virtualisation.
// A node with nothing Android on it can be provisioned by scripts/ci_setup_android.sh, the same script
// the GitLab runner uses.
//
// Plugins: Pipeline (declarative), Gradle (for the tool), JUnit, Timestamper.
// Parameters reach the scripts as environment variables and are never pasted into a shell line.

pipeline {
    agent { label 'android-emulator' }

    parameters {
        choice(
            name: 'API_LEVEL',
            choices: ['30', '31', '33', '34'],
            description: 'API level of the emulator image (google_apis, x86_64). The suite is verified on 30; a higher level is an experiment, not a gate.'
        )
        choice(
            name: 'SUITE',
            choices: ['regression', 'smoke', 'perf', 'upstream'],
            description: 'regression: every phone test (what the nightly build runs). smoke: the tests annotated with @Smoke. perf: what VLC costs (@Perf). upstream: the Espresso tests of VLC itself.'
        )
        string(
            name: 'TEST_CLASS',
            defaultValue: '',
            description: 'Debugging: run only these classes (fully qualified, comma separated). Overrides SUITE.'
        )
        string(
            name: 'MUTANT',
            defaultValue: '',
            description: 'Mutation run: a patch name from patches/mutants, e.g. noop-controls. The app under test is built with controls that do nothing, so the suite has to go red (docs/MUTATION.md) and the build is marked UNSTABLE instead of FAILED. Empty = normal run.'
        )
        booleanParam(
            name: 'RUN_EMULATOR',
            defaultValue: false,
            description: 'Run the suite on an emulator (over an hour for the whole regression, on top of the build). The nightly timer switches it on by itself, so a commit build only compiles and packages.'
        )
    }

    options {
        timeout(time: 4, unit: 'HOURS')
        timestamps()
        buildDiscarder(logRotator(numToKeepStr: '30', artifactNumToKeepStr: '10'))
        // One workspace, one Gradle cache, one emulator per node: two builds at once would fight over all three.
        disableConcurrentBuilds()
    }

    triggers {
        // Nightly full run; the emulator stage below switches itself on for a timer build.
        cron('H 2 * * *')
    }

    tools {
        jdk 'jdk-17'
        gradle 'gradle-9.3.1'
    }

    environment {
        ANDROID_HOME = "${env.ANDROID_SDK_ROOT}"
        PATH = "${env.ANDROID_SDK_ROOT}/cmdline-tools/latest/bin:${env.ANDROID_SDK_ROOT}/platform-tools:${env.ANDROID_SDK_ROOT}/emulator:${env.PATH}"
        API_LEVEL = "${params.API_LEVEL}"
        MUTANT = "${params.MUTANT}"
        SUITE = "${params.SUITE}"
        TEST_CLASS = "${params.TEST_CLASS}"
        // The tests that need the host: a phone call, a lost network, a live stream (scripts/ci_emulator_tests.sh).
        ADB_SERVER = 'true'
        EMULATOR_OPTIONS = '-no-window -gpu swiftshader_indirect -no-boot-anim -camera-back none -camera-front none'
        // The Gradle cache is the node's ~/.gradle; disableConcurrentBuilds above keeps two builds out of it.
        GRADLE_OPTS = '-Dorg.gradle.daemon=false'
        // scripts/ci_emulator_tests.sh appends its Markdown table to $GITHUB_STEP_SUMMARY, which is a page
        // on GitHub and nothing here. Pointing it at a file keeps the table among the artifacts.
        GITHUB_STEP_SUMMARY = "${env.WORKSPACE}/ci-artifacts/summary.md"
    }

    stages {
        stage('Preflight') {
            steps {
                sh '''
                    [ -d "${ANDROID_SDK_ROOT:-}" ] || { echo "ANDROID_SDK_ROOT is not set on this node, see the header of the Jenkinsfile"; exit 1; }
                    for tool in gradle ffmpeg python3 git; do
                        command -v "$tool" >/dev/null || { echo "$tool is missing on this node"; exit 1; }
                    done
                    gradle --version | sed -n "1,6p"
                '''
            }
        }

        stage('Static checks') {
            steps {
                sh 'scripts/lint_tests.sh'
                sh 'python3 -m unittest discover -s scripts/tests'
                sh 'python3 scripts/test_catalog.py --check'
            }
        }

        stage('Apply tests onto pinned upstream') {
            steps {
                // The workspace is reused between builds, and scripts/apply.sh only ever applies patches,
                // never reverts them: a mutation build would otherwise leave the broken app in ./upstream
                // for the next normal build. Resetting the pinned checkout first makes a build independent
                // of the one before it, while keeping the clone (a fresh one costs minutes).
                sh '''
                    if [ -d upstream/.git ]; then
                        git -C upstream checkout -q -- .
                    fi
                '''
                // The only network step of the build: worth one retry, the rest of the pipeline is not.
                retry(2) {
                    sh 'scripts/apply.sh'
                }
                // Every Espresso test of VLC is accounted for, and the translations have no finding that is not in the baseline.
                sh 'python3 scripts/migration_check.py upstream/application/app/src/androidTest/java/org/videolan/vlc/gui'
                sh 'python3 scripts/l10n_check.py upstream/application/resources/src/main/res upstream/medialibrary/res --baseline scripts/l10n_baseline.json --strict'
                sh 'echo "sdk.dir=$ANDROID_SDK_ROOT" > upstream/local.properties'
            }
        }

        stage('Compile androidTest') {
            options { timeout(time: 30, unit: 'MINUTES') }
            steps {
                sh 'gradle -p upstream :application:app:compileDebugAndroidTestKotlin --console=plain'
            }
        }

        stage('Build debug and androidTest APKs') {
            options { timeout(time: 40, unit: 'MINUTES') }
            steps {
                // The debug build type takes prebuilt libvlc and medialibrary from Maven
                // (org.videolan.android:*-all), so there is no native build here.
                sh 'gradle -p upstream :application:app:assembleDebug :application:app:assembleDebugAndroidTest --console=plain'
            }
            post {
                success {
                    archiveArtifacts artifacts: 'upstream/application/app/build/outputs/apk/**/*.apk',
                                     fingerprint: true, allowEmptyArchive: false
                }
            }
        }

        stage('Kaspresso suite on emulator') {
            when {
                anyOf {
                    expression { params.RUN_EMULATOR }
                    triggeredBy 'TimerTrigger'
                }
            }
            // One node, one emulator: the whole regression in one go, where GitHub and GitLab run three parts side by side.
            options { timeout(time: 150, unit: 'MINUTES') }
            steps {
                // Booting is the part that flakes, not the suite: an emulator that does not come up is
                // worth one more try, a red test never is.
                retry(2) {
                    sh 'scripts/boot_emulator.sh --stop || true'
                    sh 'scripts/boot_emulator.sh'
                }
                script {
                    def rc = sh(script: 'scripts/ci_emulator_tests.sh', returnStatus: true)
                    if (rc != 0) {
                        if (params.MUTANT?.trim()) {
                            // docs/MUTATION.md: with the controls broken, failures are the point of the run.
                            // UNSTABLE, not FAILED, so the JUnit results stay the thing to read.
                            unstable("mutation run '${params.MUTANT}': the suite failed, which is the expected result")
                        } else {
                            error("the Kaspresso suite failed (exit code ${rc})")
                        }
                    }
                }
            }
            post {
                always {
                    junit testResults: 'ci-artifacts/*/junit/**/*.xml', allowEmptyResults: true, keepLongStdio: true
                    // logcat, the per-test screenshots and video pulled from the device, the Markdown summary,
                    // Gradle's HTML report and the emulator's own log. Rendering the HTML report on the build
                    // page would need the HTML Publisher plugin, which this pipeline does not assume.
                    archiveArtifacts artifacts: 'ci-artifacts/**, emulator.log', allowEmptyArchive: true
                }
            }
        }
    }

    post {
        cleanup {
            sh 'scripts/boot_emulator.sh --stop || true'
        }
    }
}
