package org.videolan.vlc.kaspresso

import android.os.Build
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.IdlingPolicies
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.runner.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiSelector
import androidx.test.uiautomator.Until
import com.kaspersky.kaspresso.testcases.api.testcase.TestCase
import android.os.SystemClock
import android.util.Log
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
import org.videolan.vlc.kaspresso.utils.MainLooperWatchdog
import org.videolan.vlc.util.TestCoroutineContextProvider
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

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

        private const val TAG = "KaspressoUITest"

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

    /**
     * Outermost rule: the watchdog covers the whole test, including @After and the activity rule's teardown,
     * where a run once stood still for 29 minutes with nothing in the logs.
     */
    @get:Rule(order = -1)
    val hangWatchdog = object : ExternalResource() {
        override fun before() {
            watchdog = MainLooperWatchdog(javaClass.simpleName).also { it.start() }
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
        override fun before() {
            Settings.getInstance(context).putSingle(KEY_SHOW_UPDATE, false)
            Settings.getInstance(context).putSingle(KEY_SHOW_WHATS_NEW, false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
                    .executeShellCommand("appops set --uid $VLC_PACKAGE MANAGE_EXTERNAL_STORAGE allow")
            }
        }
    }

    /** Activity Rule — для совместимости с экранами. */
    @get:Rule(order = 2)
    open val activityRule = ActivityScenarioRule(MainActivity::class.java)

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
    }

    @After
    fun baseTearDown() {
        // Hypothesis (docs/FINDINGS.md): ActivityScenarioRule.after() starts with Instrumentation.waitForIdleSync(),
        // and the watchdog dump of run 50681716548 shows the instrumentation thread standing in it for 29 minutes.
        // After a player session the visible activity may keep redrawing on the software-rendered emulator, so the
        // main looper never goes idle; a hidden activity does not draw, so the app is left before the rule closes it.
        // The redraw itself was not isolated.
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).pressHome()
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
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
            .executeShellCommand("settings put system screen_off_timeout 1800000")
    }

    /** ======== App Launch Methods ======== */

    /**
     * Запускает приложение VLC через UI Automator — как это делает обычный пользователь:
     *  1. Свайп вверх (доступ к приложениям)
     *  2. Поиск иконки VLC
     *  3. Клик по иконке
     *  4. Ожидание загрузки главного экрана
     *
     * Этот метод НЕ использует step()/flakySafely() — он предназначен для вызова
     * внутри блока run { step(...) { launchAppFromHomeScreen() } }
     */
    protected fun launchAppFromHomeScreen() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

        // ШАГ 1: Вернуться на домашний экран
        device.pressHome()
        device.waitForIdle(3000)
        // Скриншот делается в вызывающем step() через device.screenshots.take()

        // ШАГ 2: Открыть список приложений (свайп вверх)
        val screenHeight = device.displayHeight
        val screenWidth = device.displayWidth
        device.swipe(screenWidth / 2, screenHeight - 100, screenWidth / 2, screenHeight / 3, 20)
        device.waitForIdle(3000)

        // ШАГ 3: Найти и кликнуть по иконке VLC
        val vlcIcon = device.findObject(UiSelector().text(VLC_APP_NAME))
        if (vlcIcon != null && vlcIcon.exists()) {
            vlcIcon.click()
        } else {
            val appIcon = device.findObject(
                UiSelector().descriptionContains("VLC")
                    .className("android.widget.TextView")
            )
            if (appIcon != null && appIcon.exists()) {
                appIcon.click()
            } else {
                device.executeShellCommand(
                    "am start -n $VLC_PACKAGE/org.videolan.vlc.gui.MainActivity"
                )
            }
        }
        device.waitForIdle(3000)

        // ШАГ 4: Ожидание загрузки главного экрана VLC (до появления вкладки Video, не по таймеру)
        device.wait(Until.hasObject(By.res(Pattern.compile(".*navigation_bar_item_large_label_view")).text("Video")), 15_000)

        // ШАГ 5: Проверка что табы навигации видны
        val videoTab = device.findObject(
            UiSelector()
                .text("Video")
                .className("android.widget.TextView")
                .resourceIdMatches(".*navigation_bar_item_large_label_view")
        )
        if (videoTab == null || !videoTab.exists()) {
            throw AssertionError("Главный экран VLC не загрузился вовремя")
        }
        device.waitForIdle(2000)
    }

    /**
     * Альтернативный запуск: если приложение уже открыто, просто проверяем
     * что мы на главном экране. Если нет — запускаем через launchAppFromHomeScreen().
     */
    protected fun ensureAppIsOpen() {
        val started = SystemClock.elapsedRealtime()
        try {
            openAppAndDismissDialogs()
        } finally {
            Log.i(TAG, "ensureAppIsOpen took ${SystemClock.elapsedRealtime() - started} ms")
        }
    }

    private fun openAppAndDismissDialogs() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val videoTab = device.findObject(
            UiSelector().text("Video").className("android.widget.TextView")
        )
        if (videoTab == null || !videoTab.exists()) {
            launchAppFromHomeScreen()
        } else {
            videoTab.click()
            device.waitForIdle(2000)
        }
        // Every test starts with this call, and on some runs VLC's own storage-detection
        // shows a modal "New external storage detected" dialog right as the grid becomes
        // interactive. Espresso doesn't know about that separate dialog window, so a click
        // aimed at a grid item underneath silently lands on/is absorbed by the dialog
        // instead — reproduced for real: the grid stayed untouched and no player ever
        // opened. Dismiss it here so every test starts from a clean, dialog-free screen.
        dismissTransientDialogsIfPresent()
    }

    /** ======== Helper Methods ======== */

    /**
     * Пропускает onboarding wizard если он появился.
     */
    private fun skipOnboardingIfPresent() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val skip = device.findObject(UiSelector().text("SKIP").className("android.widget.Button"))
        if (skip != null && skip.exists() && skip.isEnabled) {
            skip.click()
            device.waitForIdle(3000)
        }
    }

    /**
     * Закрывает переходные диалоги, которые могут появиться ПОСЛЕ настоящего запуска через
     * иконку лаунчера — Welcome-визард onboarding'а и debug-диалог "Auto update" (nightly).
     * Нужен отдельно от [skipOnboardingIfPresent]/baseSetUp: тот вызывается один раз в
     * @Before, сразу после запуска MainActivity через ActivityScenarioRule, который запускает
     * Activity напрямую через Instrumentation и никогда не показывает ни один из этих
     * диалогов. Если тест сам эмулирует "человеческий" запуск через иконку в лаунчере
     * (см. [launchAppFromHomeScreen]), эти диалоги встречаются именно на ЭТОМ запуске — уже
     * после того как @Before отработал, поэтому их нужно проверять повторно.
     */
    protected fun dismissTransientDialogsIfPresent(maxAttempts: Int = 5) {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        val dialogButton = By.clazz("android.widget.Button").text(Pattern.compile("SKIP|NO")).enabled(true)
        repeat(maxAttempts) {
            // A dialog can appear a moment after the screen is ready: wait for one briefly, none in time means none.
            val button = device.wait(Until.findObject(dialogButton), 1_500) ?: return
            button.click()
            device.waitForIdle(1500)
        }
    }

    /**
     * Шаблонный метод. Дочерние классы могут переопределить для
     * собственной подготовительной логики ПОСЛЕ настройки устройства.
     */
    protected open fun beforeTest() {}
}
