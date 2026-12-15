package hu.ompolytecso.android.quiet

import hu.ompolytecso.android.i18n.tr

import android.app.AutomaticZenRule
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings as SysSettings
import android.service.notification.Condition
import android.service.notification.ZenPolicy
import hu.ompolytecso.android.data.Settings
import hu.ompolytecso.android.ui.MainActivity

/**
 * Zene alatt nemitja a tobbi alkalmazas ertesitesi hangjait (Android "Ne zavarjanak" szabaly).
 * Csak lejatszas kozben aktiv; a hivasok es uzenetek a Beallitasok szerint atjohetnek,
 * az ebreszto es a zene (media) mindig szol. Az ertesitesek latszanak, csak nem pittyegnek.
 */
object QuietMode {
    private val CONDITION: Uri = Uri.parse("ompoly://zene-szol")
    private const val PREF_RULE = "quietRuleId"

    fun hasAccess(ctx: Context): Boolean =
        ctx.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted

    /** A "Ne zavarjanak hozzaferes" rendszeroldal megnyitasa. */
    fun requestAccess(ctx: Context) {
        ctx.startActivity(
            Intent(SysSettings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private fun policy(): ZenPolicy {
        val s = Settings.current
        return ZenPolicy.Builder()
            .allowCalls(s.quietCalls)
            .allowRepeatCallers(s.quietCalls != ZenPolicy.PEOPLE_TYPE_NONE)
            .allowMessages(s.quietMessages)
            .allowAlarms(true)
            .allowMedia(true)          // a sajat zenenk ne nemuljon el
            .allowSystem(false)
            .allowReminders(false)
            .allowEvents(false)
            .showAllVisualEffects()    // az ertesites latszik, csak nem szol
            .build()
    }

    /** Letrehozza vagy frissiti a szabalyt; null, ha nincs engedely. */
    private fun ensureRule(ctx: Context): String? {
        if (!hasAccess(ctx)) return null
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val prefs = ctx.getSharedPreferences("ompoly_quiet", Context.MODE_PRIVATE)
        val rule = AutomaticZenRule(
            tr("Ompoly-Tecső 3 – zene szól"),
            null,
            ComponentName(ctx, MainActivity::class.java),
            CONDITION,
            policy(),
            NotificationManager.INTERRUPTION_FILTER_PRIORITY,
            true
        )
        val existing = prefs.getString(PREF_RULE, null)
        return runCatching {
            if (existing != null && nm.getAutomaticZenRule(existing) != null) {
                nm.updateAutomaticZenRule(existing, rule)
                existing
            } else {
                nm.addAutomaticZenRule(rule).also { prefs.edit().putString(PREF_RULE, it).apply() }
            }
        }.getOrNull()
    }

    /** Lejatszas indulasakor true, megallaskor false. */
    fun set(ctx: Context, playing: Boolean) {
        val wanted = playing && Settings.current.quietDuringPlayback
        if (!hasAccess(ctx)) return
        val id = ensureRule(ctx) ?: return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        runCatching {
            nm.setAutomaticZenRuleState(
                id,
                Condition(CONDITION, tr("Zene szól"), if (wanted) Condition.STATE_TRUE else Condition.STATE_FALSE)
            )
        }
    }
}
