package hu.ompolytecso.android.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.ompolytecso.android.data.NoInternet
import hu.ompolytecso.android.i18n.tr

/** Egyertelmu, bezarasig kint marado uzenet, ha nincs internet. */
@Composable
fun NoInternetCard(modifier: Modifier = Modifier) {
    val at by NoInternet.shownAt.collectAsState()
    val time = at ?: return
    Column(
        modifier
            .widthIn(max = 460.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(OmpolyColors.PanelSolid)
            .border(1.5.dp, OmpolyColors.Danger, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Text(
            tr("Nincs internetkapcsolat") + " · " + time,
            color = OmpolyColors.Danger, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold
        )
        Spacer(Modifier.height(4.dp))
        Text(
            tr("Az app nem éri el az internetet. Ellenőrizd a Wi-Fi-t vagy a mobilnetet, aztán próbáld újra."),
            color = OmpolyColors.Text, fontSize = 13.sp
        )
        Spacer(Modifier.height(10.dp))
        PillButton(tr("Bezárás")) { NoInternet.hide() }
    }
}
