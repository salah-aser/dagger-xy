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
import java.nio.ByteOrder
import android.graphics.Canvas
import android.graphics.RectF
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.Segmenter
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.aureusapps.android.webpandroid.encoder.WebPAnimEncoder
import com.aureusapps.android.webpandroid.encoder.WebPAnimEncoderOptions
import com.aureusapps.android.webpandroid.encoder.WebPMuxAnimParams
import com.aureusapps.android.webpandroid.encoder.WebPConfig
import com.aureusapps.android.webpandroid.encoder.WebPPreset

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
        root.addView(Button(this).apply { text = "إنشاء ستيكر متحرك وإزالة الخلفية"; setOnClickListener { exportAnimatedSticker() } })
        root.addView(Button(this).apply { text = "مشاركة آخر فيديو"; setOnClickListener { shareLastVideo() } })
        root.addView(Button(this).apply { text = "مشاركة آخر صورة ستيكر"; setOnClickListener { shareLastSticker() } })
        root.addView(Button(this).apply { text = "إضافة مجموعة الستيكرات إلى واتساب"; setOnClickListener { addStickerPackToWhatsApp() } })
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
    private var lastAnimatedSticker: Uri? = null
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

    private fun exportAnimatedSticker() {
        val uri = selected ?: run { status.text = "اختار فيديو الأول."; return }
        val startSec = (startInput.text.toString().toLongOrNull() ?: 0L).coerceAtLeast(0L)
        val endSec = endInput.text.toString().toLongOrNull() ?: 5L
        if (endSec <= startSec) { status.text = "وقت النهاية لازم يكون بعد البداية."; return }
        if (endSec - startSec > 5L) { status.text = "الستيكر المتحرك محدود بخمس ثوانٍ في النسخة دي. قلل المدة."; return }

        status.text = "جاري استخراج الإطارات وإزالة الخلفية…"
        Thread {
            var retriever: MediaMetadataRetriever? = null
            var segmenter: Segmenter? = null
            var encoder: WebPAnimEncoder? = null
            val temp = File(cacheDir, "salah_animated_${System.currentTimeMillis()}.webp")
            try {
                retriever = MediaMetadataRetriever()
                retriever.setDataSource(this, uri)
                val videoDuration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                val startMs = startSec * 1000L
                val endMs = endSec * 1000L
                if (endMs > videoDuration) throw IllegalArgumentException("وقت النهاية أكبر من مدة الفيديو.")
                val options = SelfieSegmenterOptions.Builder()
                    .setDetectorMode(SelfieSegmenterOptions.STREAM_MODE)
                    .build()
                segmenter = Segmentation.getClient(options)
                encoder = WebPAnimEncoder(
                    this, 512, 512,
                    WebPAnimEncoderOptions(
                        minimizeSize = true,
                        animParams = WebPMuxAnimParams(backgroundColor = android.graphics.Color.TRANSPARENT, loopCount = 0)
                    )
                )
                encoder.configure(
                    WebPConfig(
                        lossless = WebPConfig.COMPRESSION_LOSSY,
                        quality = 68f,
                        targetSize = 450000,
                        alphaQuality = 100,
                        method = 6,
                        lowMemory = true,
                        threadLevel = 1
                    ),
                    WebPPreset.WEBP_PRESET_PICTURE
                )
                var frameCount = 0
                var timeMs = startMs
                while (timeMs < endMs) {
                    val source = retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                        ?: throw IllegalStateException("تعذر قراءة إطار من الفيديو.")
                    val ratio = minOf(512f / source.width, 512f / source.height)
                    val scaledWidth = (source.width * ratio).toInt().coerceAtLeast(1)
                    val scaledHeight = (source.height * ratio).toInt().coerceAtLeast(1)
                    val small = Bitmap.createScaledBitmap(source, scaledWidth, scaledHeight, true)
                    source.recycle()
                    val mask = Tasks.await(segmenter.process(InputImage.fromBitmap(small, 0)))
                    val maskBuffer = mask.buffer.duplicate().order(ByteOrder.nativeOrder())
                    val mw = mask.width
                    val mh = mask.height
                    val maskValues = FloatArray(mw * mh)
                    maskBuffer.rewind()
                    for (i in maskValues.indices) maskValues[i] = maskBuffer.float
                    val pixels = IntArray(small.width * small.height)
                    small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
                    for (y in 0 until small.height) {
                        val my = (y * mh / small.height).coerceIn(0, mh - 1)
                        for (x in 0 until small.width) {
                            val mx = (x * mw / small.width).coerceIn(0, mw - 1)
                            val confidence = maskValues[my * mw + mx].coerceIn(0f, 1f)
                            val index = y * small.width + x
                            val old = pixels[index]
                            val alpha = (android.graphics.Color.alpha(old) * confidence).toInt()
                            pixels[index] = (old and 0x00FFFFFF) or (alpha shl 24)
                        }
                    }
                    val cutout = Bitmap.createBitmap(pixels, small.width, small.height, Bitmap.Config.ARGB_8888)
                    val canvasBitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(canvasBitmap)
                    val left = (512 - small.width) / 2f
                    val top = (512 - small.height) / 2f
                    canvas.drawBitmap(cutout, null, RectF(left, top, left + small.width, top + small.height), null)
                    encoder.addFrame(timeMs - startMs, canvasBitmap)
                    small.recycle()
                    cutout.recycle()
                    canvasBitmap.recycle()
                    frameCount++
                    timeMs += 100L
                    runOnUiThread { status.text = "جاري تجهيز الستيكر… إطار $frameCount" }
                }
                if (frameCount < 2) throw IllegalStateException("المقطع قصير جدًا لإنشاء حركة.")
                encoder.assemble(endMs - startMs, Uri.fromFile(temp))
                encoder.release()
                encoder = null
                if (temp.length() > 500_000L) throw IllegalStateException("حجم الستيكر أكبر من الحد المسموح لواتساب. جرّب مقطعًا أقصر أو أقل حركة.")
                val stickerName = "Salah_Animated_Sticker_${System.currentTimeMillis()}.webp"
                val packDir = File(filesDir, "wa_stickers").apply { mkdirs() }
                File(packDir, stickerName).outputStream().use { output -> temp.inputStream().use { it.copyTo(output) } }
                contentResolver.notifyChange(Uri.parse("content://${StickerContentProvider.AUTHORITY}/metadata"), null)
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, stickerName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/webp")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SalahStickers")
                }
                val dest = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("تعذر إنشاء ملف الستيكر.")
                contentResolver.openOutputStream(dest)?.use { output -> temp.inputStream().use { it.copyTo(output) } }
                    ?: throw IllegalStateException("تعذر حفظ ملف الستيكر.")
                lastSticker = dest
                lastAnimatedSticker = dest
                temp.delete()
                runOnUiThread { status.text = "تم إنشاء ستيكر WebP متحرك وإزالة الخلفية وحفظه في Pictures/SalahStickers." }
            } catch (e: Exception) {
                runOnUiThread { status.text = "فشل إنشاء الستيكر: ${e.message ?: "خطأ غير معروف"}" }
            } finally {
                try { encoder?.release() } catch (_: Exception) {}
                try { segmenter?.close() } catch (_: Exception) {}
                try { retriever?.release() } catch (_: Exception) {}
                temp.delete()
            }
        }.start()
    }

    private fun shareLastVideo() {
        val uri = lastVideo ?: run { status.text = "صدّر مقطع فيديو الأول."; return }
        val intent = Intent(Intent.ACTION_SEND).apply { type = "video/mp4"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        startActivity(Intent.createChooser(intent, "مشاركة الفيديو"))
    }

    private fun addStickerPackToWhatsApp() {
        val packDir = File(filesDir, "wa_stickers")
        val count = packDir.listFiles()?.count { it.isFile && it.extension.equals("webp", true) } ?: 0
        if (count < 3) {
            status.text = "اعمل 3 ستيكرات متحركة على الأقل الأول، وبعدها أضف المجموعة لواتساب."
            return
        }
        try {
            val intent = Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK").apply {
                putExtra("sticker_pack_id", StickerContentProvider.PACK_ID)
                putExtra("sticker_pack_authority", StickerContentProvider.AUTHORITY)
                putExtra("sticker_pack_name", "Salah Stickers")
            }
            startActivity(Intent.createChooser(intent, "إضافة مجموعة الستيكرات إلى واتساب"))
        } catch (e: Exception) {
            status.text = "مش قادر أفتح واتساب لإضافة المجموعة: ${e.message}"
        }
    }

    private fun shareLastSticker() {
        val uri = lastAnimatedSticker ?: lastSticker ?: run { status.text = "استخرج ستيكر الأول."; return }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/webp"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(intent, "مشاركة صورة الستيكر"))
    }
}
