package hu.ompolytecso.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.ompolytecso.android.data.ErrorReports
import hu.ompolytecso.android.i18n.tr
import kotlinx.coroutines.launch

/** A megnyitott hibajelentes (elonezet + megjegyzes + kuldes). */
object ReportHost {
    var open by mutableStateOf<ErrorReports.Report?>(null)
}

/** Automatikus ajanlat a kepernyo aljan: "Elkuldod a fejlesztonek?" */
@Composable
fun ReportOfferCard(modifier: Modifier = Modifier) {
    val offer by ErrorReports.offer.collectAsState()
    val r = offer ?: return
    if (ReportHost.open != null) return
    Column(
        modifier
            .widthIn(max = 460.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(OmpolyColors.PanelSolid)
            .border(1.dp, OmpolyColors.Warning.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .padding(12.dp)
    ) {
        Text(tr("Hibajelentés"), color = OmpolyColors.Warning, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp)
        Spacer(Modifier.height(4.dp))
        Text(r.title, color = OmpolyColors.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(tr("Elküldöd a fejlesztőnek? Segít a javításban."), color = OmpolyColors.Muted, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PillButton(tr("Jelentés küldése"), filled = true) { ReportHost.open = r }
            PillButton(tr("Most nem")) { ErrorReports.snooze(r) }
        }
        Text(tr("Ma erre a hibára már nem kérdezünk rá"), color = OmpolyColors.Muted, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Teljes kepernyos reteg (a Dialog alatt a rendszersav eltakarna a gombokat). */
@Composable
fun ReportDialog(report: ErrorReports.Report, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showDetails by remember { mutableStateOf(false) }
    BackHandler(onBack = onClose)
    val preview = remember(report) {
        buildString {
            appendLine("${tr("Programverzió")}: ${ErrorReports.version()}")
            appendLine("${tr("Telepítési szám")}: ${ErrorReports.installId()}")
            ErrorReports.system().forEach { (k, v) -> if (v.toString().isNotEmpty()) appendLine("$k: $v") }
            report.details.forEach { (k, v) -> appendLine("$k: $v") }
            appendLine()
            report.log.forEach { appendLine(it) }
        }
    }
    Box(
        Modifier.fillMaxSize().background(Color(0xCC000000)).clickable(enabled = false) {}
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.ime)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier
                .padding(14.dp)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(OmpolyColors.PanelSolid)
                .border(1.dp, OmpolyColors.Warning.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                .verticalScroll(rememberScrollState())
                .padding(14.dp)
        ) {
            Text(
                if (report.manual) tr("Hiba jelentése") else tr("Hibajelentés"),
                color = OmpolyColors.Warning, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp
            )
            Spacer(Modifier.height(6.dp))
            if (!report.manual) Text(report.title, color = OmpolyColors.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(
                if (report.manual) tr("Írd le pár szóban, mi történt. A jelentéshez a program csatolja az alábbi adatokat és a naplót.")
                else tr("Ezt küldjük el a fejlesztőnek. Nézd át, és ha szeretnéd, írd le, mit csináltál éppen."),
                color = OmpolyColors.Muted, fontSize = 12.sp
            )
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier.fillMaxWidth().heightIn(min = 90.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x33000000))
                    .border(1.dp, OmpolyColors.LineStrong, RoundedCornerShape(12.dp))
                    .padding(10.dp)
            ) {
                if (note.isEmpty()) Text(
                    if (report.manual) tr("Mi a hiba? Mit csináltál, amikor jelentkezett?")
                    else tr("Ha szeretnéd, írd le pár szóban, mit csináltál éppen (nem kötelező)"),
                    color = OmpolyColors.Muted.copy(alpha = 0.7f), fontSize = 13.sp
                )
                BasicTextField(
                    value = note, onValueChange = { note = it.take(2000); error = null },
                    textStyle = TextStyle(color = OmpolyColors.Text, fontSize = 13.sp),
                    cursorBrush = SolidColor(OmpolyColors.Accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                (if (showDetails) "▾ " else "▸ ") + tr("Részletek és napló"),
                color = OmpolyColors.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable { showDetails = !showDetails }.padding(vertical = 4.dp)
            )
            if (showDetails) Text(
                preview, color = OmpolyColors.Muted, fontSize = 9.sp, lineHeight = 11.sp, fontFamily = FontFamily.Monospace,
                modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp)
                    .clip(RoundedCornerShape(8.dp)).background(Color(0x33000000))
                    .verticalScroll(rememberScrollState()).padding(8.dp)
            ) else Text(tr("Megnézheted, mit küldünk, mielőtt elmegy"), color = OmpolyColors.Muted, fontSize = 10.sp)
            error?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = OmpolyColors.Danger, fontSize = 12.sp)
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(if (sending) tr("Küldés…") else tr("Küldés"), filled = true) {
                    if (sending) return@PillButton
                    if (report.manual && note.isBlank()) { error = tr("Írd le pár szóban a hibát."); return@PillButton }
                    sending = true
                    scope.launch {
                        val ok = ErrorReports.send(report, note)
                        sending = false
                        if (ok) { Notice.show(tr("Köszönöm, a jelentés megérkezett.")); onClose() }
                        else error = tr("Nem sikerült elküldeni. Ellenőrizd az internetkapcsolatot, és próbáld újra.")
                    }
                }
                PillButton(tr("Mégse"), onClick = onClose)
            }
        }
    }
}
