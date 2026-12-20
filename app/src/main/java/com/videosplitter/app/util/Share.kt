package com.videosplitter.app.util

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.widget.Toast
import androidx.core.content.FileProvider
import com.videosplitter.app.data.StatusItemEntity
import com.videosplitter.app.data.StatusItemKind
import java.io.File

/** Opens a file in the user's player app. */
fun openExternally(context: Context, uri: Uri, mime: String) {
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mime)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try { context.startActivity(intent) } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No app can open this file", Toast.LENGTH_SHORT).show()
    }
}

private fun shareIntent(uris: List<Uri>, mime: String): Intent {
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).apply { putExtra(Intent.EXTRA_STREAM, uris.first()) }
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).apply { putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris)) }
    }
    return intent.apply {
        type = mime
        clipData = ClipData.newRawUri(null, uris.first()).also { cd -> uris.drop(1).forEach { cd.addItem(ClipData.Item(it)) } }
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}

/** "Share All": one share sheet with every clip (ACTION_SEND_MULTIPLE), in list order. */
fun shareAll(context: Context, uris: List<Uri>, mime: String) {
    if (uris.isEmpty()) {
        Toast.makeText(context, "Ainda não tem nada pronto pra compartilhar", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        context.startActivity(Intent.createChooser(shareIntent(uris, mime), "Share clips"))
    } catch (e: Exception) {
        Toast.makeText(context, "Não consegui abrir o compartilhamento: ${e.message}", Toast.LENGTH_LONG).show()
    }
}

/** Share one clip (video or audio) on its own, from the share button on its row. */
fun shareOne(context: Context, uri: Uri, mime: String, title: String = "Share clip") {
    try {
        context.startActivity(Intent.createChooser(shareIntent(listOf(uri), mime), title))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No app can share this file", Toast.LENGTH_SHORT).show()
    }
}

/** Renders a written status card as a 1080x1920 image so it can travel with photos/videos. */
fun textStatusImage(context: Context, item: StatusItemEntity): Uri {
    val dir = File(context.cacheDir, "status-text").apply { mkdirs() }
    val file = File(dir, "status-${item.id}-${item.text.hashCode()}.png")
    if (!file.exists()) {
        val w = 1080
        val h = 1920
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bg = Paint().apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), 0xFF2563EB.toInt(), 0xFF9333EA.toInt(), Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 92f
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        val layout = StaticLayout.Builder.obtain(item.text, 0, item.text.length, paint, w - 160)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.15f)
            .build()
        canvas.save()
        canvas.translate(80f, (h - layout.height) / 2f)
        layout.draw(canvas)
        canvas.restore()
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
    }
    return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
}

/**
 * Shares the whole status sequence, in the exact order arranged on screen, straight to
 * WhatsApp (or WhatsApp Business). WhatsApp then asks where to post: the user taps
 * "Meu status". If WhatsApp is missing or refuses the intent, the normal share sheet
 * opens instead of the app just leaving the screen (the old bug).
 *
 * [resolveUri] gives the current file Uri for an item (clips finish exporting over time).
 */
fun shareStatus(
    context: Context,
    items: List<StatusItemEntity>,
    statusType: String,
    resolveUri: (StatusItemEntity) -> Uri?,
) {
    val uris = ArrayList<Uri>()
    var hasImage = false
    var hasVideo = false
    for (item in items) {
        when (item.kind) {
            StatusItemKind.TEXT -> {
                if (item.text.isNotBlank()) {
                    runCatching { uris += textStatusImage(context, item); hasImage = true }
                }
            }
            StatusItemKind.IMAGE -> resolveUri(item)?.let { uris += it; hasImage = true }
            StatusItemKind.VIDEO, StatusItemKind.CLIP -> resolveUri(item)?.let { uris += it; hasVideo = true }
        }
    }
    if (uris.isEmpty()) {
        Toast.makeText(context, "Nenhum item pronto ainda. Espera exportar ou importa uma foto/vídeo.", Toast.LENGTH_LONG).show()
        return
    }
    val mime = when {
        hasImage && hasVideo -> "*/*"
        hasVideo -> "video/*"
        else -> "image/*"
    }
    val packages = when (statusType) {
        "WHATSAPP_BUSINESS" -> listOf("com.whatsapp.w4b", "com.whatsapp")
        "OTHER" -> emptyList()
        else -> listOf("com.whatsapp", "com.whatsapp.w4b")
    }
    for (pkg in packages) {
        val installed = runCatching { context.packageManager.getPackageInfo(pkg, 0) }.isSuccess
        if (!installed) continue
        val intent = shareIntent(uris, mime).apply { setPackage(pkg) }
        // Grant read access to every file explicitly; missing grants were a silent failure.
        uris.forEach { uri ->
            runCatching { context.grantUriPermission(pkg, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        try {
            context.startActivity(intent)
            Toast.makeText(context, "Escolhe “Meu status” no WhatsApp pra postar na ordem da lista", Toast.LENGTH_LONG).show()
            return
        } catch (e: Exception) {
            // fall through to the share sheet below
        }
    }
    try {
        context.startActivity(Intent.createChooser(shareIntent(uris, mime), "Compartilhar Status"))
    } catch (e: Exception) {
        Toast.makeText(context, "Não consegui compartilhar: ${e.message}", Toast.LENGTH_LONG).show()
    }
}
