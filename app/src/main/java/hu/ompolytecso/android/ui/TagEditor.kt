package hu.ompolytecso.android.ui

import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import hu.ompolytecso.android.data.SearchHit
import hu.ompolytecso.android.i18n.tr
import hu.ompolytecso.android.tag.Id3
import hu.ompolytecso.android.tag.Mp3Library
import hu.ompolytecso.android.tag.Mp3TagStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Melyik MP3 van megnyitva a szerkesztoben (a fokepernyo rajzolja, legfelso retegkent). */
class TagEditorRequest(val hit: SearchHit, val uri: Uri, val videoId: String)

object TagEditorHost {
    var request by mutableStateOf<TagEditorRequest?>(null)
}

/** Egy boritolap (Elol / Hatul / Lemez) szerkesztes kozbeni allapota. */
private class CoverSlot(val type: Int, val label: String, existing: Id3.Picture?) {
    val existing = existing
    var preview by mutableStateOf(existing?.data?.let { decodePreview(it) })
    var square by mutableStateOf(existing?.data?.let { Mp3TagStore.isSquare(it) } ?: false)
    var crop by mutableStateOf(true)
    var source: Mp3TagStore.CoverSource? = null
    var png = false
    var removed by mutableStateOf(false)
}

private fun decodePreview(data: ByteArray): ImageBitmap? = runCatching {
    val o = BitmapFactory.Options().apply { inSampleSize = 2 }
    BitmapFactory.decodeByteArray(data, 0, data.size, o)?.asImageBitmap()
}.getOrNull()

/** Kerdes a boritokep formatumarol (PNG: JPG vagy marad; mas: JPG vagy PNG). */
private class FormatQuestion(val label: String, val isPng: Boolean, val transparent: Boolean, val answer: (Boolean?) -> Unit)

/**
 * MP3 tag-szerkeszto (a PC-s szerkeszto mintajara): fajlnev, cim, eloado, album,
 * ev, sorszam, mufaj, borito (Elol / Hatul / Lemez). A Megjegyzes (a YouTube-link,
 * a "kulcs") szandekosan nem szerkesztheto.
 */
@Composable
fun TagEditorDialog(hit: SearchHit, uri: Uri, videoId: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    // Az aktualis fajl: atnevezes utan az Android uj hivatkozast adhat ugyanannak a fajlnak
    var fileUri by remember { mutableStateOf(uri) }
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf<Mp3TagStore.Loaded?>(null) }
    var status by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }

    var fileName by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    var album by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    var track by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("") }
    var genreOpen by remember { mutableStateOf(false) }
    var slots by remember { mutableStateOf<List<CoverSlot>>(emptyList()) }
    var slotIndex by remember { mutableIntStateOf(0) }
    var question by remember { mutableStateOf<FormatQuestion?>(null) }

    LaunchedEffect(uri) {
        runCatching { Mp3TagStore.read(ctx, uri, hit.uploader) }
            .recoverCatching { first ->
                // Ujrakereses a Zene mappaban a YouTube-kulcs alapjan, friss hivatkozassal
                val fresh = Mp3Library.refresh(ctx, setOf(videoId))[videoId]
                if (fresh == null || fresh == uri) throw first
                fileUri = fresh
                Mp3TagStore.read(ctx, fresh, hit.uploader)
            }
            .onSuccess { l ->
                loaded = l
                fileName = l.values.fileName; title = l.values.title; artist = l.values.artist
                album = l.values.album; year = l.values.year; track = l.values.track; genre = l.values.genre
                slots = listOf(
                    CoverSlot(Id3.FRONT, "Elöl", l.covers[Id3.FRONT]),
                    CoverSlot(Id3.BACK, "Hátul", l.covers[Id3.BACK]),
                    CoverSlot(Id3.DISC, "Lemez", l.covers[Id3.DISC])
                )
            }
            .onFailure { status = it.message ?: tr("Az MP3 tagjei nem olvashatók.") }
    }

    // Kep betoltese az aktualis lapra (kepvalaszto vagy vagolap)
    fun useCover(load: suspend () -> Mp3TagStore.CoverSource) {
        status = ""
        scope.launch {
            val src = runCatching { load() }.getOrElse { status = it.message ?: tr("A kép nem használható."); return@launch }
            val slot = slots.getOrNull(slotIndex) ?: return@launch
            val isJpeg = src.isJpeg
            val png: Boolean = if (isJpeg) false else {
                val label = Mp3TagStore.formatLabel(src.mime)
                val transparent = withContext(Dispatchers.Default) { Mp3TagStore.hasTransparency(src.bitmap) }
                val answer = kotlinx.coroutines.CompletableDeferred<Boolean?>()
                question = FormatQuestion(label, src.mime == "image/png", transparent) { answer.complete(it) }
                answer.await() ?: return@launch
            }
            slot.source = src
            slot.png = png
            slot.removed = false
            slot.square = src.isSquare
            slot.crop = true
            slot.preview = src.bitmap.asImageBitmap()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { picked ->
        if (picked != null) useCover { Mp3TagStore.loadCover(ctx, picked) }
    }

    fun pasteCover() {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip
        val item = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)
        val clipUri = item?.uri
        val type = clipUri?.let { ctx.contentResolver.getType(it) } ?: clip?.description?.takeIf { it.mimeTypeCount > 0 }?.getMimeType(0)
        if (clipUri == null || type?.startsWith("image/") != true) {
            status = tr("A vágólapon nincs kép.")
            return
        }
        useCover { Mp3TagStore.loadCover(ctx, clipUri) }
    }

    fun buildCovers(): Map<Int, Mp3TagStore.CoverChange> {
        val out = HashMap<Int, Mp3TagStore.CoverChange>()
        for (s in slots) {
            val src = s.source
            when {
                src != null -> {
                    val (mime, data) = Mp3TagStore.encode(src, s.png, s.crop && !s.square)
                    out[s.type] = Mp3TagStore.CoverChange.Set(mime, data)
                }
                s.removed && s.existing != null -> out[s.type] = Mp3TagStore.CoverChange.Remove
                // a meglevo (pl. YouTube) elolap negyzetesre vagasa
                s.type == Id3.FRONT && s.existing != null && !s.square && s.crop && !s.removed -> {
                    val ex = s.existing
                    val (mime, data) = Mp3TagStore.encode(Mp3TagStore.fromBytes(ex.data, ex.mime), ex.mime == "image/png", true)
                    out[s.type] = Mp3TagStore.CoverChange.Set(mime, data)
                }
            }
        }
        return out
    }

    var retry: (() -> Unit)? by remember { mutableStateOf(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        if (r.resultCode == android.app.Activity.RESULT_OK) retry?.invoke() else saving = false
    }

    fun save() {
        if (fileName.isBlank()) { status = tr("A fájlnév nem lehet üres."); return }
        saving = true
        status = ""
        scope.launch {
            val values = Mp3TagStore.Values(fileName, title, artist, album, year, track, genre)
            val covers = withContext(Dispatchers.Default) { runCatching { buildCovers() } }.getOrElse {
                status = it.message ?: tr("A borítókép átalakítása nem sikerült."); saving = false; return@launch
            }
            runCatching { Mp3TagStore.write(ctx, fileUri, values, covers, videoId) }
                .onSuccess {
                    Notice.show(tr("MP3 tagek elmentve."))
                    runCatching { Mp3Library.refresh(ctx, setOf(videoId)) }
                    onClose()
                }
                .onFailure { e ->
                    if (e is Mp3TagStore.NeedsPermission) {
                        retry = { save() }
                        permission.launch(IntentSenderRequest.Builder(e.intentSender).build())
                    } else {
                        status = e.message ?: tr("A tagek mentése nem sikerült.")
                        saving = false
                    }
                }
        }
    }

    // Teljes kepernyos reteg a fokepernyon (nem kulon Dialog-ablak: abban a navigacios
    // sav merete nem erkezik meg, es a sav eltakarta a gombokat). A rendszersavokat es a
    // billentyuzetet kikeruli; a Vissza gomb bezarja.
    BackHandler(onBack = onClose)
    run {
        Box(
            Modifier.fillMaxSize().background(OmpolyColors.Background)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.ime))
        ) {
            if (loaded == null) {
                Box(Modifier.fillMaxSize(), Alignment.Center) {
                    if (status.isEmpty()) CircularProgressIndicator(color = OmpolyColors.Accent)
                    else Text(status, color = OmpolyColors.Warning, fontSize = 13.sp, modifier = Modifier.padding(24.dp))
                }
            } else Column(Modifier.fillMaxSize()) {
                // Fejlec
                Row(Modifier.fillMaxWidth().padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("MP3 tagek"), color = OmpolyColors.Text, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                    Text(
                        "✕", color = OmpolyColors.Muted, fontSize = 18.sp,
                        modifier = Modifier.clip(CircleShape).clickable(onClick = onClose).padding(8.dp)
                    )
                }
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CoverSection(
                        slots, slotIndex,
                        onStep = { d -> slotIndex = (slotIndex + d + slots.size) % slots.size; status = "" },
                        onPick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        onPaste = { pasteCover() },
                        onRemove = {
                            slots.getOrNull(slotIndex)?.let { s ->
                                s.source = null; s.removed = true; s.preview = null; s.square = false
                            }
                        }
                    )
                    if (status.isNotEmpty()) Text(status, color = OmpolyColors.Warning, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())

                    FieldLabel(tr("Fájlnév"))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        EditorField(fileName, { v -> fileName = v.replace(Regex("[\\\\/:*?\"<>|]"), "") }, Modifier.weight(1f))
                        Text(".mp3", color = OmpolyColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp))
                    }
                    // Kulon sorban, hogy a fajlnevnek tobb hely maradjon
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        SmallButton(tr("Előadó - Cím")) {
                            val n = listOf(artist.trim(), title.trim()).filter { it.isNotEmpty() }.joinToString(" - ")
                            if (n.isNotEmpty()) fileName = Mp3TagStore.sanitizeFileName(n)
                        }
                    }
                    FieldLabel(tr("Cím")); EditorField(title, { title = it })
                    FieldLabel(tr("Előadó")); EditorField(artist, { artist = it })
                    FieldLabel(tr("Album")); EditorField(album, { album = it })
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(0.8f)) {
                            FieldLabel(tr("Év"))
                            EditorField(year, { year = it.filter(Char::isDigit).take(4) }, keyboard = KeyboardType.Number)
                        }
                        Column(Modifier.weight(0.9f)) {
                            FieldLabel(tr("Sorszám"))
                            EditorField(track, { track = it.filter { c -> c.isDigit() || c == '/' }.take(7) }, keyboard = KeyboardType.Number)
                        }
                        Column(Modifier.weight(1.6f)) {
                            FieldLabel(tr("Műfaj"))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                EditorField(genre, { genre = it; genreOpen = true }, Modifier.weight(1f))
                                Text(
                                    if (genreOpen) "▲" else "▼", color = if (genreOpen) OmpolyColors.Accent else OmpolyColors.Muted, fontSize = 12.sp,
                                    modifier = Modifier.clickable { genreOpen = !genreOpen }.padding(8.dp)
                                )
                            }
                        }
                    }
                    if (genreOpen) GenreList(loaded!!.genres, genre) { genre = it; genreOpen = false }
                    Spacer(Modifier.height(8.dp))
                }
                // Gombok
                Row(Modifier.fillMaxWidth().padding(16.dp, 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BigButton(tr("Kihagyás"), OmpolyColors.Panel2, OmpolyColors.Text, Modifier.weight(1f), enabled = !saving, onClick = onClose)
                    BigButton(
                        if (saving) "…" else tr("Mentés"), OmpolyColors.Accent, Color(0xFF101407), Modifier.weight(1f),
                        enabled = !saving, onClick = { save() }
                    )
                }
            }
            question?.let { q -> FormatDialog(q) { question = null; q.answer(it) } }
        }
    }
}

@Composable
private fun CoverSection(
    slots: List<CoverSlot>, index: Int, onStep: (Int) -> Unit,
    onPick: () -> Unit, onPaste: () -> Unit, onRemove: () -> Unit
) {
    val slot = slots.getOrNull(index) ?: return
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        // Lapozo: ‹ Elol › + pottyok (melyik lapon van kep)
        Row(verticalAlignment = Alignment.CenterVertically) {
            PagerArrow("‹", tr("Előző kép")) { onStep(-1) }
            Column(Modifier.width(120.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(tr(slot.label), color = OmpolyColors.Text, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(top = 3.dp)) {
                    slots.forEachIndexed { i, s ->
                        val has = s.preview != null
                        Box(
                            Modifier.size(7.dp).clip(CircleShape)
                                .background(if (has) (if (i == index) OmpolyColors.Accent else OmpolyColors.Muted) else Color.Transparent)
                                .border(1.dp, if (i == index) OmpolyColors.Accent else OmpolyColors.Muted, CircleShape)
                        )
                    }
                }
            }
            PagerArrow("›", tr("Következő kép")) { onStep(1) }
        }
        Spacer(Modifier.height(8.dp))
        val showCrop = slot.preview != null && !slot.square && (slot.source != null || slot.type == Id3.FRONT)
        Box(
            Modifier.size(180.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFF0B0E13))
                .border(1.dp, OmpolyColors.Line, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            val img = slot.preview
            if (img != null) {
                Image(
                    img, contentDescription = tr("Borító"), modifier = Modifier.fillMaxSize(),
                    contentScale = if (showCrop && slot.crop) ContentScale.Crop else ContentScale.Fit
                )
            } else {
                Text(tr("Nincs kép") + " – " + tr(slot.label), color = OmpolyColors.Muted, fontSize = 12.sp, textAlign = TextAlign.Center)
            }
        }
        if (showCrop) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = slot.crop, onCheckedChange = { slot.crop = it },
                    colors = CheckboxDefaults.colors(checkedColor = OmpolyColors.Accent, checkmarkColor = Color(0xFF101407), uncheckedColor = OmpolyColors.Muted)
                )
                Text(tr("Négyzetes borító"), color = OmpolyColors.Muted, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallButton(tr("Csere…"), onClick = onPick)
            SmallButton(tr("Beillesztés"), onClick = onPaste)
            SmallButton(tr("Eltávolítás"), enabled = slot.preview != null, onClick = onRemove)
        }
    }
}

@Composable
private fun PagerArrow(symbol: String, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xFF0B0E13))
            .border(1.dp, OmpolyColors.Line, RoundedCornerShape(9.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(symbol, color = OmpolyColors.Accent, fontSize = 20.sp) }
}

@Composable
private fun FieldLabel(text: String) {
    Text(text, color = OmpolyColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 0.dp))
}

@Composable
private fun EditorField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier.fillMaxWidth(), keyboard: KeyboardType = KeyboardType.Text) {
    BasicTextField(
        value = value, onValueChange = onChange, singleLine = true,
        textStyle = TextStyle(color = OmpolyColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFamily = Inter),
        cursorBrush = SolidColor(OmpolyColors.Accent),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = modifier.height(42.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF0B0E13))
            .border(1.dp, OmpolyColors.Line, RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 11.dp)
    )
}

/** Mufajlista: 12 sor latszik, a tobbi gorgetheto; gepelesre szur. */
@Composable
private fun GenreList(all: List<String>, current: String, onPick: (String) -> Unit) {
    val needle = current.trim().lowercase()
    val exact = all.any { it.lowercase() == needle }
    val list = if (needle.isEmpty() || exact) all else all.filter { it.lowercase().contains(needle) }
    if (list.isEmpty()) return
    LazyColumn(
        Modifier.fillMaxWidth().heightIn(max = (12 * 40 + 8).dp).clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF0D1D16)).border(1.dp, OmpolyColors.LineStrong, RoundedCornerShape(10.dp)).padding(4.dp)
    ) {
        items(list) { g ->
            val on = g.lowercase() == needle
            // A sor kozepere igazitott felirat (fix sormagassag mellett sem vagodik le)
            Box(
                Modifier.fillMaxWidth().heightIn(min = 40.dp).clip(RoundedCornerShape(6.dp))
                    .clickable { onPick(g) }.padding(horizontal = 10.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    g, color = if (on) OmpolyColors.Accent else OmpolyColors.Text, fontSize = 14.sp,
                    fontWeight = if (on) FontWeight.ExtraBold else FontWeight.Normal, maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun SmallButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.height(36.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1A3326))
            .border(1.dp, OmpolyColors.Line, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (enabled) OmpolyColors.Text else OmpolyColors.Muted, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    }
}

@Composable
private fun BigButton(label: String, bg: Color, fg: Color, modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier.height(48.dp).clip(RoundedCornerShape(14.dp)).background(bg).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(label, color = fg, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1) }
}

/** PNG: Konvertalas JPG-re / Marad PNG. Mas formatum: JPG-re / PNG-re (at kell alakitani). */
@Composable
private fun FormatDialog(q: FormatQuestion, answer: (Boolean?) -> Unit) {
    Dialog(onDismissRequest = { answer(null) }) {
        Column(
            Modifier.clip(RoundedCornerShape(22.dp)).background(Color(0xFF0D1D16))
                .border(1.dp, OmpolyColors.LineStrong, RoundedCornerShape(22.dp)).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(tr("{0} borítókép", q.label), color = OmpolyColors.Text, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                if (q.isPng) tr("A PNG kép minőségvesztés nélküli, de nagyobb fájlméretű, és néhány régebbi autós fejegység vagy hordozható MP3-lejátszó nem jeleníti meg – ott üres marad a borító helye. JPG-be alakítva minden lejátszón biztosan látszik, és a fájl is kisebb lesz.")
                else tr("A {0} képet az MP3-lejátszók nem jelenítik meg, ezért át kell alakítani. A JPG minden lejátszón biztosan látszik és kisebb; a PNG minőségvesztés nélküli, de néhány régebbi lejátszó nem mutatja.", q.label),
                color = OmpolyColors.Muted, fontSize = 12.sp, lineHeight = 17.sp
            )
            if (q.transparent) Text(tr("A képnek átlátszó háttere van – JPG-ben ez feketére változik."), color = OmpolyColors.Warning, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton(if (q.isPng) tr("Marad PNG") else tr("Konvertálás PNG-re"), OmpolyColors.Panel2, OmpolyColors.Text, Modifier.weight(1f), true) { answer(true) }
                BigButton(tr("Konvertálás JPG-re"), OmpolyColors.Accent, Color(0xFF101407), Modifier.weight(1f), true) { answer(false) }
            }
        }
    }
}
