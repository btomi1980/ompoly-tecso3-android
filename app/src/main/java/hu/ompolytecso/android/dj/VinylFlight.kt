package hu.ompolytecso.android.dj

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect

/** A lemez utja a sorbol a tanyerra (a sor elemenek boritojabol bujik elo, mint a PC-n). */
class VinylArrive(val record: Int, val from: Rect, val cover: String?, val at: Long = System.currentTimeMillis())

/** A lemez utja a tanyerrol a lemezelnyelo resbe (meret valtozatlan). */
class VinylDepart(val record: Int, val from: Rect, val angle: Float, val at: Long = System.currentTimeMillis())

/** A feluleti horgonypontok helye (gyokerkoordinatakban), hogy a motor tudja, honnan hova repul a lemez. */
object VinylAnchors {
    val covers = HashMap<String, Rect>()
    val decks = HashMap<Char, Rect>()
    /** A lemezelnyelo res helye (a sor aljanak kozepen). */
    var slot: Rect? = null
    /** Allo nezetben a res fuggoleges, a ket lejatszo kozott (robotkar viszi bele, elere forditva). */
    var slotVertical = false
    /** A res LED-je: vilagit, amig a res behuz egy lemezt. */
    var slotLed by mutableStateOf(false)
}
