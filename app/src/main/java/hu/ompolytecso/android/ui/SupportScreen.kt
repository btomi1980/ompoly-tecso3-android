package hu.ompolytecso.android.ui

import hu.ompolytecso.android.i18n.tr

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hu.ompolytecso.android.R
import hu.ompolytecso.android.data.OkHttpDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * Tamogatas - a PC-s tamogatasi ablak (dj-iris-lock.js) atvetele: ket hozzajarulas, e-mail cim,
 * negy osszeg; a fizetooldal (Stripe) a bongeszoben nyilik meg, ugyanazon a tamogatasi szerveren at.
 */
private const val SUPPORT_API = "https://as5402t-k1.myasustor.com:4443/ompoly-tecso3"
private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")
private val PACKAGES = listOf("lunch" to "15 €", "movie" to "25 €", "chameleon" to "50 €", "oilman" to "100 €")

@Composable
fun SupportScreen(onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var consent by remember { mutableStateOf(false) }
    var terms by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Pair<String, Boolean>?>(null) }   // uzenet, hiba-e
    val both = consent && terms
    val mail = email.trim().lowercase()
    val valid = both && EMAIL.matches(mail)
    val hint = result?.first ?: when {
        !both -> tr("Előbb pipáld be mindkét négyzetet, majd add meg az e-mail címed.")
        !valid && email.isNotBlank() -> tr("Ez az e-mail cím nem tűnik érvényesnek.")
        !valid -> tr("Add meg az e-mail címed – ehhez kötjük a licencet.")
        else -> tr("Koppints egy összegre – a fizetőoldal a böngésződben nyílik meg, ott még egyszer látod az e-mail címed.")
    }
    val hintError = result?.second == true || (both && email.isNotBlank() && !valid)

    fun openUrl(url: String) = runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }

    fun checkout(pkg: String) {
        if (!valid || busy) return
        busy = true
        result = tr("A fizetőoldal előkészítése…") to false
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    val body = JSONObject()
                        .put("package", pkg).put("email", mail).put("product", "iris")
                        .put("waive_withdrawal", true).put("accept_terms", true)
                        .toString().toRequestBody("application/json".toMediaType())
                    val req = Request.Builder().url("$SUPPORT_API/api/v1/checkout").post(body).build()
                    OkHttpDownloader.instance.client.newCall(req).execute().use { resp ->
                        val data = runCatching { JSONObject(resp.body?.string() ?: "") }.getOrNull()
                        val url = data?.optString("url").orEmpty()
                        if (!resp.isSuccessful || data?.optBoolean("ok") != true || url.isEmpty()) {
                            Result.failure<String>(Exception(data?.optString("error")?.takeIf { it.isNotBlank() }
                                ?: tr("A támogatási szerver hibát adott ({0}).", resp.code)))
                        } else {
                            val u = Uri.parse(url)
                            // csak a Stripe sajat fizetooldala nyilhat meg
                            if (u.scheme != "https" || u.host != "checkout.stripe.com") Result.failure(Exception(tr("A szerver érvénytelen fizetési címet adott.")))
                            else Result.success(url)
                        }
                    }
                }.getOrElse { Result.failure(Exception(tr("A támogatási szerver nem érhető el. Ellenőrizd az internetkapcsolatot."))) }
            }
            busy = false
            r.onSuccess { url ->
                openUrl(url)
                result = tr("A fizetőoldal megnyílt a böngésződben. Köszönöm a támogatást! Sikeres fizetés után ott megkapod a licenckulcsot is – ezt a PC-s programban tudod aktiválni.") to false
            }.onFailure { e -> result = (e.message ?: tr("A fizetőoldal nem nyitható meg.")) to true }
        }
    }

    Box(Modifier.fillMaxSize().background(Color(0xF2050B08)).clickable(enabled = false) {}) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                Modifier.widthIn(max = 520.dp).fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(OmpolyColors.PanelSolid)
                    .border(BorderStroke(1.dp, OmpolyColors.Accent.copy(alpha = 0.45f)), RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // fejlec: Stripe + Donate
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Image(painterResource(R.drawable.support_stripe_mark), null, Modifier.size(30.dp))
                    Image(painterResource(R.drawable.support_stripe_word), "Stripe", Modifier.height(24.dp))
                    Spacer(Modifier.weight(1f))
                    Image(painterResource(R.drawable.support_donate), "Donate", Modifier.height(34.dp))
                }
                Text(tr("Ompoly-Tecső 3 támogatása"), color = OmpolyColors.Text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text(
                    tr("Az Ompoly-Tecső 3 Android-változata teljesen ingyenes – nincs benne semmi, amit fel kellene oldani. Ha tetszik a program, és szeretnéd támogatni a fejlesztését, itt megteheted. A befolyó összeg a gyermekeim egyetemi tanulmányaira megy. Köszönöm!"),
                    color = OmpolyColors.Muted, fontSize = 13.sp, lineHeight = 18.sp
                )
                Text(
                    tr("Ajándék: a támogatás után kapott licenckulcs a számítógépes (PC-s) Ompoly-Tecső 3-ban feloldja a támogatói extrákat (Írisz, lemezjátszók, lemezek, tálca, műszerek), ha a programot letöltöd PC-re."),
                    color = OmpolyColors.Warning, fontSize = 12.sp, lineHeight = 17.sp
                )
                Text(tr("Ha tetszik a program és szeretnéd támogatni, három lépés az egész."), color = OmpolyColors.Text, fontSize = 14.sp)

                ConsentRow(consent, { consent = it; result = null }) {
                    Column {
                        Text(tr("Kérem, hogy a PC-s licenc a fizetés után azonnal elkészüljön."), color = OmpolyColors.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(
                            tr("Digitális tartalomnál a 14 napos elállási jog csak akkor szűnik meg, ha ehhez kifejezetten hozzájárulsz – a feloldás ugyanis rögtön megtörténik, így utólag nem lehet „visszaadni”. Ha bármi gond van, írj, és megoldjuk."),
                            color = OmpolyColors.Muted, fontSize = 11.sp, lineHeight = 15.sp
                        )
                    }
                }
                ConsentRow(terms, { terms = it; result = null }) {
                    val link = SpanStyle(color = OmpolyColors.Accent, textDecoration = TextDecoration.Underline)
                    Column {
                        Text(buildAnnotatedString {
                            append(tr("Elolvastam és elfogadom az "))
                            withStyle(link) { append(tr("ÁSZF")) }
                            append(tr("-et, az "))
                            withStyle(link) { append(tr("Adatkezelési tájékoztató")) }
                            append(tr("t tudomásul vettem."))
                        }, color = OmpolyColors.Text, fontSize = 13.sp, lineHeight = 18.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 4.dp)) {
                            Text(tr("ÁSZF megnyitása"), color = OmpolyColors.Accent, fontSize = 12.sp,
                                modifier = Modifier.clickable { openUrl("$SUPPORT_API/aszf?lang=${hu.ompolytecso.android.i18n.I18n.lang}") })
                            Text(tr("Adatkezelési tájékoztató"), color = OmpolyColors.Accent, fontSize = 12.sp,
                                modifier = Modifier.clickable { openUrl("$SUPPORT_API/adatkezeles?lang=${hu.ompolytecso.android.i18n.I18n.lang}") })
                        }
                    }
                }

                OutlinedTextField(
                    value = email, onValueChange = { email = it; result = null }, enabled = both, singleLine = true,
                    label = { Text(tr("E-mail cím – ehhez kötjük a licencet")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = OmpolyColors.Text, unfocusedTextColor = OmpolyColors.Text,
                        focusedBorderColor = OmpolyColors.Accent, unfocusedBorderColor = OmpolyColors.LineStrong,
                        focusedLabelColor = OmpolyColors.Accent, unfocusedLabelColor = OmpolyColors.Muted,
                        cursorColor = OmpolyColors.Accent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(tr("Válassz összeget:"), color = OmpolyColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((key, amount) in PACKAGES) {
                        val on = valid && !busy
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                .background(OmpolyColors.Panel2)
                                .border(BorderStroke(1.dp, if (on) OmpolyColors.Warning.copy(alpha = 0.7f) else OmpolyColors.Line), RoundedCornerShape(12.dp))
                                .clickable(enabled = on) { checkout(key) }
                                .alpha(if (on) 1f else 0.45f)
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Image(painterResource(R.drawable.support_moneybag), null, Modifier.size(44.dp))
                            Text(amount, color = OmpolyColors.Warning, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Text(hint, color = if (hintError) OmpolyColors.Danger else OmpolyColors.Muted, fontSize = 12.sp, lineHeight = 16.sp)

                Text(
                    tr("A fizetés biztonságosan, a Stripe rendszerén keresztül történik (banki szintű titkosítás, PCI-DSS). A kártyaadataidat a program nem látja."),
                    color = OmpolyColors.Muted, fontSize = 11.sp, lineHeight = 15.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    PillButton(tr("Bezárás"), color = OmpolyColors.Text, onClick = onClose)
                }
            }
        }
    }
}

@Composable
private fun ConsentRow(checked: Boolean, onChange: (Boolean) -> Unit, content: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) }) {
        Checkbox(
            checked, onCheckedChange = onChange,
            colors = CheckboxDefaults.colors(checkedColor = OmpolyColors.Accent, uncheckedColor = OmpolyColors.Muted, checkmarkColor = Color.Black)
        )
        Box(Modifier.weight(1f).padding(top = 12.dp)) { content() }
    }
}
