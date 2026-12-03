package com.salah.stickers

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.media3.common.MediaItem
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.common.MediaItem.ClippingConfiguration
import java.io.File
import java.io.FileOutputStream

class MainActivity : ComponentActivity() {
    private var selected: Uri? = null
    private lateinit var preview: VideoView
    private lateinit var status: TextView
    private lateinit var startInput: EditText
    private lateinit var endInput: EditText

    private val picker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            selected = uri
            preview.setVideoURI(uri)
            preview.setOnPreparedListener { it.isLooping = true; preview.start() }
            status.text = "تم اختيار الفيديو. حدد بداية ونهاية المقطع."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(18, 16, 30)
        window.navigationBarColor = android.graphics.Color.rgb(18, 16, 30)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 28, 22, 22)
            setBackgroundColor(android.graphics.Color.rgb(18, 16, 30))
        }
        fun text(value: String, size: Float, color: Int = android.graphics.Color.WHITE) =
            TextView(this).apply { text = value; textSize = size; setTextColor(color); setPadding(0, 10, 0, 10) }
        root.addView(text("Salah Stickers ✂️", 27f))
        root.addView(text("حوّل لحظات الفيديو إلى ملصقات ولقطات قابلة للمشاركة", 14f, 0xFFBDB6D8.toInt()))
        preview = VideoView(this)
        root.addView(preview, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 230))
        val choose = Button(this).apply { text = "اختيار فيديو من الهاتف"; setOnClickListener { picker.launch("video/*") } }
        root.addView(choose)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        startInput = EditText(this).apply { hint = "البداية بالثواني"; inputType = 8194; setText("0"); setTextColor(-1); setHintTextColor(0xFFBDB6D8.toInt()) }
        endInput = EditText(this).apply { hint = "النهاية بالثواني"; inputType = 8194; setText("5"); setTextColor(-1); setHintTextColor(0xFFBDB6D8.toInt()) }
        row.addView(startInput, LinearLayout.LayoutParams(0, 58, 1f))
        row.addView(endInput, LinearLayout.LayoutParams(0, 58, 1f))
        root.addView(row)
        root.addView(Button(this).apply { text = "تصدير المقطع بالصوت"; setOnClickListener { exportClip() } })
        root.addView(Button(this).apply { text = "استخراج لقطة كستيكر WebP"; setOnClickListener { exportStickerFrame() } })
        root.addView(Button(this).apply { text = "مشاركة آخر فيديو"; setOnClickListener { shareLastVideo() } })
        root.addView(Button(this).apply { text = "مشاركة آخر صورة ستيكر"; setOnClickListener { shareLastSticker() } })
        status = text("اختار فيديو للبدء.", 14f, 0xFFBDB6D8.toInt())
        root.addView(status)
        root.addView(text("تنبيه: واتساب لا يدعم الصوت داخل ملصقاته. الصوت يُحفظ في مقطع فيديو منفصل. لقطة WebP هنا صورة ثابتة وليست حزمة ملصقات متحركة.", 12f, 0xFFFFD18B.toInt()))
        val scroll = ScrollView(this); scroll.addView(root); setContentView(scroll)
    }

    private fun exportClip() {
        val uri = selected ?: run { status.text = "اختار فيديو الأول."; return }
        val start = (startInput.text.toString().toLongOrNull() ?: 0L).coerceAtLeast(0L) * 1000
        val end = (endInput.text.toString().toLongOrNull() ?: 5L) * 1000
        if (end <= start) { status.text = "وقت النهاية لازم يكون بعد البداية."; return }
        status.text = "جاري تصدير الفيديو بالصوت…"
        val out = File(cacheDir, "salah_clip_${System.currentTimeMillis()}.mp4")
        val clipping = ClippingConfiguration.Builder().setStartPositionMs(start).setEndPositionMs(end).build()
        val item = MediaItem.Builder().setUri(uri).setClippingConfiguration(clipping).build()
        val edited = EditedMediaItem.Builder(item).build()
        val transformer = Transformer.Builder(this).addListener(object : Transformer.Listener {
            override fun onCompleted(composition: Composition, result: ExportResult) {
                try {
                    val values = ContentValues().apply {
                        put(MediaStore.Video.Media.DISPLAY_NAME, "Salah_Sticker_Clip_${System.currentTimeMillis()}.mp4")
                        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                        put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/SalahStickers")
                    }
                    val dest = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    if (dest == null) {
                        status.text = "تعذر إنشاء ملف الحفظ."
                        return
                    }
                    contentResolver.openOutputStream(dest)?.use { output ->
                        out.inputStream().use { input -> input.copyTo(output) }
                    } ?: run {
                        status.text = "تعذر فتح ملف الحفظ."
                        return
                    }
                    lastVideo = dest
                    out.delete()
                    status.text = "تم حفظ الفيديو بالصوت في Movies/SalahStickers."
                } catch (e: Exception) { status.text = "تعذر حفظ الفيديو: ${e.message}" }
            }
            override fun onError(composition: Composition, result: ExportResult, exception: ExportException) {
                status.text = "فشل التصدير: ${exception.message}"
            }
        }).build()
        transformer.start(edited, out.absolutePath)
    }

    private var lastVideo: Uri? = null
    private var lastSticker: Uri? = null
    private fun exportStickerFrame() {
        val uri = selected ?: run { status.text = "اختار فيديو الأول."; return }
        try {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(this, uri)
            val seconds = (startInput.text.toString().toLongOrNull() ?: 0L).coerceAtLeast(0L)
            val bitmap = retriever.getFrameAtTime(seconds * 1_000_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            retriever.release()
            if (bitmap == null) { status.text = "مش قادر أقرأ اللقطة دي."; return }
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "Salah_Sticker_${System.currentTimeMillis()}.webp")
                put(MediaStore.Images.Media.MIME_TYPE, "image/webp")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SalahStickers")
            }
            val dest = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (dest == null) {
                bitmap.recycle()
                status.text = "تعذر إنشاء ملف الستيكر."
                return
            }
            val saved = contentResolver.openOutputStream(dest)?.use {
                bitmap.compress(Bitmap.CompressFormat.WEBP, 90, it)
            } ?: false
            bitmap.recycle()
            if (saved) lastSticker = dest
            status.text = if (saved) "تم حفظ صورة WebP في Pictures/SalahStickers. دي صورة ثابتة وليست متحركة."
                else "تعذر حفظ صورة الستيكر."
        } catch (e: Exception) { status.text = "تعذر استخراج اللقطة: ${e.message}" }
    }

    private fun shareLastVideo() {
        val uri = lastVideo ?: run { status.text = "صدّر مقطع فيديو الأول."; return }
        val intent = Intent(Intent.ACTION_SEND).apply { type = "video/mp4"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        startActivity(Intent.createChooser(intent, "مشاركة الفيديو"))
    }

    private fun shareLastSticker() {
        val uri = lastSticker ?: run { status.text = "استخرج صورة ستيكر الأول."; return }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/webp"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, "مشاركة صورة الستيكر"))
    }
}
