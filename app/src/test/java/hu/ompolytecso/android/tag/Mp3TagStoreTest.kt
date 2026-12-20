package hu.ompolytecso.android.tag

import org.junit.Assert.assertEquals
import org.junit.Test

/** A tag-szerkeszto javaslatai (cim / eloado) a letoltott MP3 cimkejebol. */
class Mp3TagStoreTest {
    @Test
    fun topicCsatorna() {
        // Letolteskor eloadonak a csatornanev kerul: a " - Topic" nem resze
        assertEquals("Azok A Boldog, Szép Napok" to "Beatrice",
            Mp3TagStore.suggest("Azok A Boldog, Szép Napok", "Beatrice - Topic", "Beatrice - Topic"))
    }

    @Test
    fun eloadoCimSzetbontasa() {
        assertEquals("Azok a boldog szép napok" to "Beatrice",
            Mp3TagStore.suggest("Beatrice - Azok a boldog szép napok (Official Video)", "magyarmetal", "magyarmetal"))
    }

    @Test
    fun vevo() {
        assertEquals("Valami" to "Valaki", Mp3TagStore.suggest("Valami [HD]", "ValakiVEVO", "ValakiVEVO"))
    }
}
