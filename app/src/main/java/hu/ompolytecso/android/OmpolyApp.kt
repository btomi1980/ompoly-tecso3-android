package hu.ompolytecso.android

import android.app.Application
import hu.ompolytecso.android.data.OkHttpDownloader
import hu.ompolytecso.android.data.Settings
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization

class OmpolyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Osszeomlasnal a hiba helyet elmentjuk; a kovetkezo indulaskor a program kiirja
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                java.io.File(filesDir, "crash.txt").writeText(
                    "Verzió: ${BuildConfig.VERSION_NAME}\nSzál: ${t.name}\n\n" + android.util.Log.getStackTraceString(e)
                )
            }
            previous?.uncaughtException(t, e)
        }
        Settings.init(this)
        hu.ompolytecso.android.data.ErrorReports.init(this)
        hu.ompolytecso.android.data.NoInternet.init(this)
        hu.ompolytecso.android.data.YouTubeAuth.init(this)
        hu.ompolytecso.android.i18n.I18n.init(this)
        hu.ompolytecso.android.data.PlasmaSettings.init(this)
        // Ha az app elozoleg varatlanul allt le zene kozben, a nemitast feloldjuk
        hu.ompolytecso.android.quiet.QuietMode.set(this, false)
        // eXpert miXer motor (ket deck)
        hu.ompolytecso.android.dj.DjEngine.init(this)
        // A kinyero egyszeri inditasa, magyar talalati nyelvvel
        NewPipe.init(
            OkHttpDownloader.instance,
            Localization("hu", "HU"),
            ContentCountry("HU")
        )
        // yt-dlp tartalek: napi automatikus frissites utemezese (a Python csak elso hasznalatkor bomlik ki)
        hu.ompolytecso.android.data.YtDlp.init(this)
    }
}
