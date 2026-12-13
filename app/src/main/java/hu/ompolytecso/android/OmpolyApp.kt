package hu.ompolytecso.android

import android.app.Application
import hu.ompolytecso.android.data.OkHttpDownloader
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization

class OmpolyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // A kinyero egyszeri inditasa, magyar talalati nyelvvel
        NewPipe.init(
            OkHttpDownloader.instance,
            Localization("hu", "HU"),
            ContentCountry("HU")
        )
    }
}
