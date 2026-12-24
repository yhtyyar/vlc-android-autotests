package org.videolan.vlc.kaspresso

import android.app.Activity
import android.os.Build
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.IdlingPolicies
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.rule.GrantPermissionRule
import androidx.test.runner.AndroidJUnit4
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiSelector
import com.kaspersky.kaspresso.testcases.api.testcase.TestCase
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.videolan.resources.util.startMedialibrary
import org.videolan.tools.KEY_SHOW_UPDATE
import org.videolan.tools.KEY_SHOW_WHATS_NEW
import org.videolan.tools.Settings
import org.videolan.tools.putSingle
import org.videolan.vlc.gui.MainActivity
import org.videolan.vlc.kaspresso.utils.AppSettingsSnapshot
import org.videolan.vlc.kaspresso.utils.MainLooperWatchdog
import org.videolan.vlc.kaspresso.utils.TestMetrics
import org.videolan.vlc.util.TestCoroutineContextProvider

/**
 * Базовый класс для всех Kaspresso UI-тестов VLC Android.
 *
 * Философия:
 *  - Каждый тест начинается ЧЕЛОВЕЧЕСКИ: приложение может быть запущено через UI Automator
 *    (имитация того, как запускает приложение обычный пользователь)
 *  - Перед каждым тестом устройство настраивается:
 *      * Анимации выключены (в demoMode: яркость, show_touches, pointer_location, анимации 1.0)
 *      * Экран не гаснет (таймаут отключён)
 *  - После каждого теста устройство возвращается в исходное состояние
 *  - Медиабиблиотека запускается и ждёт завершения сканирования
 *  - Onboarding пропускается если он появился
 */
@RunWith(AndroidJUnit4::class)
abstract class KaspressoUITest : TestCase(KaspressoConfig.builder) {

    companion object {
        /** Пакет приложения VLC */
        const val VLC_PACKAGE = "org.videolan.vlc.debug"

        /** Имя приложения в лаунчере */
        const val VLC_APP_NAME = "VLC"

        /** See [baseSetUp]: long enough for a click to settle, short enough not to stall on a busy screen. */
        private const val UI_AUTOMATOR_IDLE_TIMEOUT_MS = 1_000L

        private fun buildPermissionList(): Array<String> {
            val permissions = mutableListOf("android.permission.READ_EXTERNAL_STORAGE")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permissions.add("android.permission.READ_MEDIA_VIDEO")
                permissions.add("android.permission.READ_MEDIA_AUDIO")
                permissions.add("android.permission.POST_NOTIFICATIONS")
            }
            return permissions.toTypedArray()
        }
    }

    /** ======== JUnit Rules ======== */

    /** Outermost rule: the cost of a test includes its preconditions and its teardown. */
    @get:Rule(order = -2)
    val metrics = TestMetrics()

    /**
     * Outside everything but the metrics: the watchdog covers the whole test, including @After and the activity
     * rule's teardown, where a run once stood still for 29 minutes with nothing in the logs.
     */
    @get:Rule(order = -1)
    val hangWatchdog = object : ExternalResource() {
        override fun before() {
            watchdog = MainLooperWatchdog(this@KaspressoUITest.javaClass.simpleName).also { it.start() }
        }

        override fun after() {
            watchdog?.stop()
        }
    }

    /** Разрешения — внешний rule */
    @get:Rule(order = 0)
    val storagePermissionGrant: GrantPermissionRule =
        GrantPermissionRule.grant(*buildPermissionList())

    /**
     * Состояние приложения до запуска Activity:
     *  - диалог обновления nightly build и шторка "What's new" отключены — на чистой
     *    установке шторка "What's new in VLC 3.7" перекрывает главный экран при запуске
     *    из лаунчера (найдено на CI-эмуляторе, AppLaunchTest);
     *  - на Android 11+ VLC работает с доступом ко всем файлам (MANAGE_EXTERNAL_STORAGE),
     *    его просит онбординг. Без него медиатека не видит файлы, скопированные тестом
     *    через shell (scoped storage), и тесты воспроизведения пропускаются. Выдаём через
     *    appops от shell — так же, как пользователь включает это в настройках.
     */
    @get:Rule(order = 1)
    val appPreconditions = object : ExternalResource() {
        private lateinit var settings: AppSettingsSnapshot

        override fun before() {
            Settings.getInstance(context).putSingle(KEY_SHOW_UPDATE, false)
            Settings.getInstance(context).putSingle(KEY_SHOW_WHATS_NEW, false)
            settings = AppSettingsSnapshot.take(context)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                device.uiDevice.executeShellCommand("appops set --uid $VLC_PACKAGE MANAGE_EXTERNAL_STORAGE allow")
            }
        }

        /** The activity is closed by now (its rule is the inner one), so nothing on screen reacts to the restore. */
        override fun after() = settings.restore(context)
    }

    /** The screen a test starts from. Override it to open another activity directly. */
    @get:Rule(order = 2)
    open val activityRule: ActivityScenarioRule<out Activity> = ActivityScenarioRule(MainActivity::class.java)

    /** ======== Common properties ======== */

    protected val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    private var watchdog: MainLooperWatchdog? = null

    private val wakeLock: PowerManager.WakeLock by lazy {
        val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as PowerManager
        pm.newWakeLock(
            PowerManager.SCREEN_DIM_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
            "vlc:kaspresso:keepScreenOn"
        ).apply { setReferenceCounted(false) }
    }

    /** ======== Lifecycle ======== */

    @Before
    fun baseSetUp() {
        // Таймауты для ожидания — щедрые, т.к. мы не гонимся за скоростью
        IdlingPolicies.setMasterPolicyTimeout(3, TimeUnit.MINUTES)
        IdlingPolicies.setIdlingResourceTimeout(3, TimeUnit.MINUTES)
        // UiAutomator waits up to 10 s for an idle accessibility stream before every find and click. After a
        // player session VLC keeps sending events, so each call ran into the full 10 s (run 50688121654: ~99 s
        // inside ensureAppIsOpen of every audio test after the first). Espresso does the real synchronisation.
        Configurator.getInstance().waitForIdleTimeout = UI_AUTOMATOR_IDLE_TIMEOUT_MS

        // WakeLock чтобы экран не гас
        @Suppress("DEPRECATION")
        if (!wakeLock.isHeld) {
            wakeLock.acquire(15 * 60 * 1000L)
        }

        // Запускаем медиабиблиотеку (фоновое сканирование медиа)
        context.startMedialibrary(coroutineContextProvider = TestCoroutineContextProvider())

        // Экран не гаснет
        keepScreenOn()

        // Пропускаем onboarding если он есть
        skipOnboardingIfPresent()

        // Хук для дочерних классов
        beforeTest()
        metrics.testBodyStarts()
    }

    @After
    fun baseTearDown() {
        // Hypothesis (docs/FINDINGS.md): ActivityScenarioRule.after() starts with Instrumentation.waitForIdleSync(),
        // and the watchdog dump of run 50681716548 shows the instrumentation thread standing in it for 29 minutes.
        // After a player session the visible activity may keep redrawing on the software-rendered emulator, so the
        // main looper never goes idle; a hidden activity does not draw, so the app is left before the rule closes it.
        // The redraw itself was not isolated.
        device.uiDevice.pressHome()
        @Suppress("DEPRECATION")
        if (wakeLock.isHeld) {
            wakeLock.release()
        }
    }

    /** ======== Device Setup / Visualization ======== */

    /**
     * Keeps the screen on. Animation scales, long-press timeout and the optional demo overlays are set
     * (and restored) by [org.videolan.vlc.kaspresso.utils.DemoMode] from [KaspressoConfig] around each test.
     */
    private fun keepScreenOn() {
        device.uiDevice.executeShellCommand("settings put system screen_off_timeout 1800000")
    }

    /** ======== Helper Methods ======== */

    /**
     * Пропускает onboarding wizard если он появился.
     */
    private fun skipOnboardingIfPresent() {
        val skip = device.uiDevice.findObject(UiSelector().text("SKIP").className("android.widget.Button"))
        if (skip != null && skip.exists() && skip.isEnabled) {
            skip.click()
            device.uiDevice.waitForIdle(3000)
        }
    }

    /**
     * Шаблонный метод. Дочерние классы могут переопределить для
     * собственной подготовительной логики ПОСЛЕ настройки устройства.
     */
    protected open fun beforeTest() {}
}
