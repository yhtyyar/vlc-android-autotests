package org.videolan.vlc.kaspresso.utils

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import java.util.Locale
import org.videolan.resources.AppContextProvider

/**
 * The language of VLC for the time of a test.
 *
 * VLC reads "Set locale" once, when its process starts (`AppSetupDelegate` calls [AppContextProvider.setLocale] with
 * the stored value), and a test cannot restart the process it lives in. [switchTo] makes the same call, so a screen
 * opened after it is the screen a user sees after the restart. The start of the process itself is not covered.
 */
class AppLanguage(private val app: Context) {

    private val systemLocales: LocaleList = app.resources.configuration.locales

    /** [tag] is a value of the setting: "ru", "en-GB". */
    fun switchTo(tag: String) {
        // VLC wraps the context it already has; without this the second language would be put on top of the first.
        restore()
        AppContextProvider.setLocale(tag)
    }

    /** An empty locale alone changes nothing: VLC writes the language into the configuration of the application. */
    fun restore() {
        AppContextProvider.setLocale("")
        app.resources.configuration.setLocales(systemLocales)
        LocaleList.setDefault(systemLocales)
        AppContextProvider.init(app)
    }
}

/**
 * The resources of VLC in the language [tag], whatever language the app is in. The expected text comes from here:
 * `withText(R.string.x)` asks the view for its own resources and agrees with any language.
 */
fun Context.inLanguage(tag: String): Context = createConfigurationContext(
    Configuration(resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
)
