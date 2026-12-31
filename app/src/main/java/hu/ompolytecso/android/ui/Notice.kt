package hu.ompolytecso.android.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Rovid, egymas ala sorakozo ertesitesek (a rendszer-Toast helyett): az uj az aljan jelenik meg,
 * a korabbiakat feljebb tolja. A rovid visszajelzes kb. 1 mp, a hosszabb (elolvasando) 4-5 mp utan tunik el.
 */
object Notice {
    class Item(val id: Long, val text: String)
    val items = mutableStateListOf<Item>()
    private var seq = 0L
    fun show(text: String) { items.add(Item(seq++, text)) }
}

@Composable
fun NoticeHost(modifier: Modifier = Modifier) {
    Column(
        modifier.animateContentSize(tween(180)),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        for (it in Notice.items.toList()) key(it.id) { NoticeChip(it) }
    }
}

@Composable
private fun NoticeChip(item: Notice.Item) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(item.id) {
        a.animateTo(1f, tween(140))
        kotlinx.coroutines.delay(noticeMillis(item.text))
        a.animateTo(0f, tween(210))
        Notice.items.remove(item)
    }
    Text(
        item.text,
        color = OmpolyColors.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        maxLines = 4, overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .graphicsLayer { alpha = a.value; translationY = (1f - a.value) * 18f }
            .widthIn(max = 320.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(OmpolyColors.PanelSolid)
            .border(1.dp, OmpolyColors.Accent.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .padding(horizontal = 16.dp, vertical = 9.dp)
    )
}

/** Meddig latszik az uzenet: rovid visszajelzes 0,65 mp, 30 karakter felett 4-5 mp. */
internal fun noticeMillis(text: String): Long =
    if (text.length <= 30) 650L else (4000L + (text.length - 30) * 15L).coerceAtMost(5000L)
