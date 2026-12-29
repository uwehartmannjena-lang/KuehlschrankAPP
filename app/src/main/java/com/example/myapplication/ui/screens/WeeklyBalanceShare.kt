package com.example.myapplication.ui.screens

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import com.example.myapplication.AppLogger
import com.example.myapplication.R
import com.example.myapplication.data.ConsumedItem
import com.example.myapplication.data.StatisticsHelper
import java.io.File
import kotlinx.coroutines.*

// FIX: Nur aggregierte Daten teilen. Keine Namen, Bonbilder oder Kontodaten im PNG.
@Composable
internal fun WeeklyBalanceShare(items: List<ConsumedItem>) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val label = stringResource(R.string.rescue_share)
    FilledTonalButton(modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = {
        busy = true
        scope.launch {
            try {
                val uri = withContext(Dispatchers.IO) {
                    val file = renderWeek(context, StatisticsHelper.weeklyBalance(items))
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    clipData = android.content.ClipData.newRawUri(label, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(send, label))
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                AppLogger.log(AppLogger.Level.WARN, AppLogger.Category.UI, error.javaClass.simpleName)
                Toast.makeText(context, R.string.rescue_failed, Toast.LENGTH_SHORT).show()
            } finally {
                busy = false
            }
        }
    }) { Text(label) }
}

private fun renderWeek(context: Context, result: StatisticsHelper.WeekBalance): File {
    val dir = File(context.cacheDir, "weekly").apply { mkdirs() }
    val now = System.currentTimeMillis()
    dir.listFiles()?.filter { it.extension == "png" && now - it.lastModified() > 86400000L }?.forEach { it.delete() }
    val image = Bitmap.createBitmap(1080, 850, Bitmap.Config.ARGB_8888)
    try {
        val canvas = Canvas(image)
        canvas.drawColor(0xFF073A37.toInt())
        val ink = Paint(Paint.ANTI_ALIAS_FLAG)
        fun line(text: String, y: Float, size: Float, accent: Boolean = false) {
            ink.typeface = if (size >= 40) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            ink.color = if (accent) 0xFFACF7BC.toInt() else 0xFFFFFFFF.toInt()
            ink.textSize = size
            val width = ink.measureText(text)
            if (width > 940f) ink.textSize = size * 940f / width
            canvas.drawText(text, 70f, y, ink)
        }
        // FIX: Markenrechtliches Rebranding der App von FoodRadar auf FridgeSave in Strings, UI, Widgets, Benachrichtigungen, Web-UI und User-Agent durchgeführt.
        line("FridgeSave   /   7 TAGE", 90f, 32f, true)
        line("Meine Wochen-Sparbilanz", 182f, 68f)
        line("Gerettete Lebensmittel · Schätzung", 277f, 38f, true)
        line("${result.count} Verbrauchsbuchungen", 346f, 54f)
        line(context.getString(R.string.rescue_euros, result.euros), 455f, 66f)
        line(context.getString(R.string.rescue_co2, result.co2Kg), 553f, 56f)
        line("Annahme: Verzehr statt Entsorgung, 4 €/kg und 2 kg CO₂e/kg.", 690f, 30f, true)
        line("1 l ≈ 1 kg · ohne Gewichtsangabe 250 g je Einheit", 745f, 30f)
        line("Letzte 7 Tage bis ${java.text.DateFormat.getDateInstance().format(java.util.Date(now))}", 796f, 28f)
        val file = File.createTempFile("bilanz-", ".png", dir)
        try {
            file.outputStream().use { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            return file
        } catch (error: Exception) {
            file.delete()
            throw error
        }
    } finally {
        image.recycle()
    }
}
