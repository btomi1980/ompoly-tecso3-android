package hu.ompolytecso.android.ui

import hu.ompolytecso.android.i18n.tr

import android.app.RecoverableSecurityException
import android.content.ActivityNotFoundException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.widget.Toast
import hu.ompolytecso.android.data.PLAYER_ASK
import hu.ompolytecso.android.data.PLAYER_DEFAULT

/** Egy telepitett lejato app a Beallitasok valasztojahoz. */
data class PlayerApp(val packageName: String, val label: String)

const val MUSIC_FOLDER = "Music/Ompoly-Tecso 3"
const val VIDEO_FOLDER = "Movies/Ompoly-Tecso 3"

/** A telefonon levo, adott tipust (audio/mpeg, video/mp4) megnyito appok. */
fun playerApps(ctx: Context, mime: String): List<PlayerApp> {
    val sample = if (mime.startsWith("video")) "content://media/external/video/media/1" else "content://media/external/audio/media/1"
    val probe = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(sample), mime)
    val pm = ctx.packageManager
    return pm.queryIntentActivities(probe, PackageManager.MATCH_ALL)
        .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
        .filter { it.first != ctx.packageName }
        .distinctBy { it.first }
        .map { PlayerApp(it.first, it.second) }
        .sortedBy { it.label.lowercase() }
}

/** Letoltott fajl megnyitasa a beallitott lejatszoval. */
fun openDownloaded(ctx: Context, uri: Uri, mime: String, player: String) {
    if (!fileExists(ctx, uri)) {
        Toast.makeText(ctx, tr("A fájl már nem található a telefonon."), Toast.LENGTH_SHORT).show()
        return
    }
    val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    val intent = when (player) {
        PLAYER_DEFAULT -> view
        PLAYER_ASK -> Intent.createChooser(view, tr("Megnyitás ezzel"))
        else -> if (isInstalled(ctx, player)) Intent(view).setPackage(player) else view
    }
    try {
        ctx.startActivity(intent)
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(ctx, tr("Nincs ilyen fájlt lejátszó alkalmazás."), Toast.LENGTH_SHORT).show()
    }
}

private fun isInstalled(ctx: Context, pkg: String) =
    runCatching { ctx.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false)

/**
 * A letoltesi mappa megnyitasa a telefon fajlkezelojeben.
 * Az Android nem minden fajlkezelonel enged mappat kivulrol megnyitni: ilyenkor megmondjuk a helyet.
 */
fun openFolder(ctx: Context, relPath: String) {
    // Ha meg nincs letoltes, a mappa sem letezik: ilyenkor a szulo mappat (Music / Movies) nyitjuk
    val root = android.os.Environment.getExternalStorageDirectory()
    val target = if (java.io.File(root, relPath).exists()) relPath else relPath.substringBefore('/')

    // 1. Samsung Sajat fajlok: kozvetlenul a mappaban nyilik meg
    try {
        ctx.startActivity(
            Intent("samsung.myfiles.intent.action.LAUNCH_MY_FILES")
                .setPackage("com.sec.android.app.myfiles")
                .putExtra("samsung.myfiles.intent.extra.START_PATH", java.io.File(root, target).absolutePath)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return
    } catch (_: Exception) {
    }

    // 2. Mas telefonokon: az Android fajlkezeloje
    val docUri = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:$target")
    val attempts = listOf(
        Intent(Intent.ACTION_VIEW).setDataAndType(docUri, DocumentsContract.Document.MIME_TYPE_DIR),
        Intent(Intent.ACTION_VIEW).setDataAndType(docUri, "resource/folder"),
        Intent(Intent.ACTION_VIEW, docUri)
    )
    // A rendszer fajlkezeloje (DocumentsUI) kulon is megcelozva
    val docsUi = listOf("com.google.android.documentsui", "com.android.documentsui").flatMap { pkg ->
        listOf(
            Intent(Intent.ACTION_VIEW).setDataAndType(docUri, DocumentsContract.Document.MIME_TYPE_DIR).setPackage(pkg),
            Intent(Intent.ACTION_VIEW).setDataAndType(docUri, "vnd.android.document/root").setPackage(pkg)
        )
    }
    for (i in attempts + docsUi) {
        try {
            ctx.startActivity(i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: Exception) {
        }
    }
    // 3. Vegso tartalek: legalabb a Sajat fajlok (vagy mas fajlkezelo) induljon el, a hely kiirasaval
    val launch = listOf("com.sec.android.app.myfiles", "com.google.android.apps.nbu.files")
        .firstNotNullOfOrNull { ctx.packageManager.getLaunchIntentForPackage(it) }
    if (launch != null) {
        ctx.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        Toast.makeText(ctx, tr("Belső tárhely › {0}", target.replace("/", " › ")), Toast.LENGTH_LONG).show()
        return
    }
    Toast.makeText(ctx, tr("Nyisd meg a Fájlkezelőben: Belső tárhely/{0}", target), Toast.LENGTH_LONG).show()
}

fun fileExists(ctx: Context, uri: Uri): Boolean =
    runCatching {
        ctx.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns._ID), null, null, null)?.use { it.count > 0 }
    }.getOrNull() == true

/** Regebbi valtozatok letoltesei: a fajlt nev alapjan keressuk meg a letoltesi mappaban. */
fun findDownloaded(ctx: Context, fileName: String, isVideo: Boolean): Uri? {
    val collection = if (isVideo) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    else MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    val folder = if (isVideo) VIDEO_FOLDER else MUSIC_FOLDER
    return runCatching {
        ctx.contentResolver.query(
            collection, arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
            arrayOf(fileName, "$folder%"), null
        )?.use { c -> if (c.moveToFirst()) ContentUris.withAppendedId(collection, c.getLong(0)) else null }
    }.getOrNull()
}

fun mimeOf(fileName: String, isVideo: Boolean): String = when (fileName.substringAfterLast('.', "").lowercase()) {
    "mp3" -> "audio/mpeg"
    "m4a" -> "audio/mp4"
    "webm" -> if (isVideo) "video/webm" else "audio/webm"
    "mp4" -> "video/mp4"
    else -> if (isVideo) "video/*" else "audio/*"
}

/** Torles; ha az Android kulon jovahagyast ker, az ahhoz tartozo IntentSendert adja vissza. */
fun deleteFile(ctx: Context, uri: Uri): IntentSender? = try {
    ctx.contentResolver.delete(uri, null, null)
    null
} catch (e: SecurityException) {
    when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
            MediaStore.createDeleteRequest(ctx.contentResolver, listOf(uri)).intentSender
        e is RecoverableSecurityException -> e.userAction.actionIntent.intentSender
        else -> {
            Toast.makeText(ctx, tr("A fájl nem törölhető."), Toast.LENGTH_SHORT).show()
            null
        }
    }
}
