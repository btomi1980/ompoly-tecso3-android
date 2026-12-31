package hu.ompolytecso.android.data

import hu.ompolytecso.android.i18n.tr

/** Ismert, nem programhiba jellegu ok a felhasznalo nyelven (korhataros, privat stb.), kulonben null. */
fun knownReason(e: Throwable): String? {
    var t: Throwable? = e
    while (t != null) {
        when (t.javaClass.simpleName) {
            "AgeRestrictedContentException", "AgeRestrictedException" ->
                return tr("Ez a videó korhatáros, bejelentkezés nélkül nem játszható le.")
            "LoginFailedException" ->
                return tr("A YouTube a bejelentkezéssel sem adta ki: a fiók nincs nagykorúnak igazolva, vagy a bejelentkezés lejárt. Jelentkezz be újra a Beállításokban.")
            "GeographicRestrictionException" -> return tr("Ez a videó ebben az országban nem érhető el.")
            "PrivateContentException" -> return tr("Ez a videó privát.")
            "PaidContentException", "YoutubeMusicPremiumContentException" -> return tr("Ez a videó csak előfizetéssel nézhető.")
            "SignInConfirmNotBotException", "ReCaptchaException" -> return tr("A YouTube most ellenőrzést kér (robot-szűrő). Próbáld újra kicsit később.")
            "ContentNotAvailableException" -> return tr("Ez a videó nem érhető el.")
        }
        t = t.cause
    }
    return null
}

/** Bejelentkezes (vagy ujra-bejelentkezes) kell: errol a kartya szol, kulon uzenet nem kell. */
fun needsLogin(e: Throwable?): Boolean = generateSequence(e) { it.cause }.any {
    it.javaClass.simpleName in setOf("AgeRestrictedContentException", "AgeRestrictedException", "LoginFailedException")
}
