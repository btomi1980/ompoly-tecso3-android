package hu.ompolytecso.android.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.ompolytecso.android.i18n.tr

/** Fekvo elrendezes a Beallitasokbol. */
const val LANDSCAPE_TWO_COLUMNS = 0
const val LANDSCAPE_ONE_COLUMN = 1

/**
 * A fokepernyo torzse a felso sav alatt: lejatszo + panel (kereso / letoltesek / beallitasok).
 * Allo modban egymas alatt; fekvo modban a beallitas szerint ket oszlopban, vagy egy oszlopban,
 * ahol a lejatszo felgorgetheto, a fejlece (X) pedig mindig latszik.
 *
 * [player] a lejatszo-kartya: (fejlec latszik?, video-modifier) -> kartya. Tesztben hamis video.
 */
@Composable
internal fun ColumnScope.MainBody(
    landscape: Boolean,
    layout: Int,
    hasPlayer: Boolean,
    playerHeader: @Composable (Modifier) -> Unit,
    player: @Composable (showHeader: Boolean, area: PlayerArea) -> Unit,
    panel: @Composable ColumnScope.() -> Unit
) {
    val panelBox: @Composable (Modifier) -> Unit = { m ->
        Column(m.fillMaxWidth().glassPanel().padding(12.dp).testTag("mainPanel")) { panel() }
    }
    when {
        !hasPlayer -> panelBox(Modifier.weight(1f))
        !landscape -> {
            player(true, PlayerArea.Portrait)
            Spacer(Modifier.height(10.dp))
            panelBox(Modifier.weight(1f))
        }
        layout == LANDSCAPE_TWO_COLUMNS -> Row(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.weight(1f).fillMaxHeight().testTag("playerColumn")) {
                player(true, PlayerArea.Fit)
            }
            Spacer(Modifier.width(10.dp))
            panelBox(Modifier.weight(1f).fillMaxHeight())
        }
        else -> {
            // Egy oszlop: a fejlec rogzitett, alatta gorgetheto a video, majd a teljes magassagu panel.
            playerHeader(Modifier)
            Spacer(Modifier.height(6.dp))
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val full = maxHeight
                val outer = rememberScrollState()
                // Elore gorgetesnel eloszor a lejatszo csuszik fel, csak utana a lista.
                val conn = remember(outer) {
                    object : NestedScrollConnection {
                        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                            if (available.y >= 0f) return Offset.Zero
                            val used = outer.dispatchRawDelta(-available.y)
                            return Offset(0f, -used)
                        }
                    }
                }
                Column(Modifier.fillMaxSize().nestedScroll(conn).verticalScroll(outer)) {
                    player(false, PlayerArea.Capped(full * 0.62f))
                    Spacer(Modifier.height(10.dp))
                    panelBox(Modifier.height(full))
                }
            }
        }
    }
}

/** Hol es mekkora helyen rajzolodik a video. */
sealed class PlayerArea {
    /** Allo mod: teljes szelesseg, 16:9. */
    data object Portrait : PlayerArea()
    /** Ket oszlop: kitolti a rendelkezesre allo helyet, de aranyosan. */
    data object Fit : PlayerArea()
    /** Egy oszlop fekve: legfeljebb ekkora magas. */
    data class Capped(val maxHeight: androidx.compose.ui.unit.Dp) : PlayerArea()
}

/** A lejatszo fejlece: felirat + bezaro X. */
@Composable
internal fun PlayerHeaderRow(onClose: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth()) {
        Text(
            tr("LOMBKORONA LEJÁTSZÓ"),
            modifier = Modifier.align(Alignment.Center),
            color = OmpolyColors.Accent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold,
            letterSpacing = 2.sp
        )
        Icon(
            Icons.Filled.Close, tr("Bezárás"), tint = OmpolyColors.Muted,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .size(26.dp)
                .clip(CircleShape)
                .clickable(onClick = onClose)
                .padding(2.dp)
                .testTag("playerClose")
        )
    }
}

/** A fejlec kulon kartyan (egy oszlopos fekvo mod). */
@Composable
internal fun PlayerHeaderCard(onClose: () -> Unit, modifier: Modifier = Modifier) {
    PlayerHeaderRow(onClose, modifier.glassPanel().padding(horizontal = 10.dp, vertical = 6.dp))
}

/**
 * A lejatszo-kartya: (fejlec) + video + cim. [video] kapja a pontos meretu modifiert.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PlayerCard(
    title: String,
    isVideo: Boolean,
    showHeader: Boolean,
    area: PlayerArea,
    onClose: () -> Unit,
    video: @Composable (Modifier) -> Unit
) {
    val outer = if (area == PlayerArea.Fit) Modifier.fillMaxWidth().fillMaxHeight() else Modifier.fillMaxWidth()
    Column(outer.glassPanel().padding(10.dp)) {
        if (showHeader) {
            PlayerHeaderRow(onClose)
            Spacer(Modifier.height(8.dp))
        }
        val shape = Modifier.clip(RoundedCornerShape(14.dp)).background(Color.Black)
        when {
            !isVideo -> {
                val box = if (area == PlayerArea.Fit) Modifier.weight(1f, fill = false) else Modifier
                Box(box.fillMaxWidth().heightIn(max = 150.dp)) {
                    video(Modifier.fillMaxWidth().height(150.dp).then(shape))
                }
            }
            area == PlayerArea.Portrait -> video(Modifier.fillMaxWidth().aspectRatio(16f / 9f).then(shape))
            area == PlayerArea.Fit -> Box(
                Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center
            ) {
                video(Modifier.aspectRatio(16f / 9f, matchHeightConstraintsFirst = true).then(shape).testTag("playerVideo"))
            }
            area is PlayerArea.Capped -> Box(
                Modifier.fillMaxWidth().heightIn(max = area.maxHeight), contentAlignment = Alignment.Center
            ) {
                video(Modifier.aspectRatio(16f / 9f, matchHeightConstraintsFirst = true).then(shape).testTag("playerVideo"))
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title, color = OmpolyColors.Text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, modifier = Modifier.weight(1f).basicMarquee()
            )
        }
    }
}
