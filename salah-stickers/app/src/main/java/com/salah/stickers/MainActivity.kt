package com.salah.stickers

import android.app.Activity
import android.content.Intent
import android.app.AlertDialog
import androidx.core.content.FileProvider
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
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
import android.graphics.Canvas
import android.graphics.RectF
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenter
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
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
    private var selectedIsVideo = true
    private var removeBackground = false
    private var includeAudio = false
    private val videoPicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) { selected = uri; selectedIsVideo = true; showOptions() } }
    private val imagePicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) { selected = uri; selectedIsVideo = false; showOptions() } }


    private val ink = android.graphics.Color.rgb(13, 15, 30)
    private val panel = android.graphics.Color.rgb(29, 32, 55)
    private val muted = android.graphics.Color.rgb(174, 180, 205)
    private val purple = android.graphics.Color.rgb(119, 82, 245)
    private val cyan = android.graphics.Color.rgb(28, 169, 179)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = ink
        window.navigationBarColor = ink
        showHome()
    }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun card(color: Int, radius: Int = 22) = android.graphics.drawable.GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    private fun label(s: String, size: Float, color: Int = -1, bold: Boolean = false) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color); gravity = Gravity.RIGHT
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        setPadding(0, dp(5), 0, dp(5))
    }
    private fun button(s: String, color: Int, click: () -> Unit) = TextView(this).apply {
        text = s; textSize = 16f; setTextColor(-1); gravity = Gravity.CENTER
        typeface = android.graphics.Typeface.DEFAULT_BOLD; background = card(color, 18)
        setPadding(dp(14), dp(17), dp(14), dp(17)); setOnClickListener { click() }
    }
    private fun root() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(18), dp(20), dp(26))
        background = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(ink, android.graphics.Color.rgb(20, 22, 42)))
    }
    private fun gap(r: LinearLayout, h: Int = 12) { r.addView(android.view.View(this), LinearLayout.LayoutParams(1, dp(h))) }
    private fun show(r: LinearLayout) { setContentView(ScrollView(this).apply { isFillViewport = true; addView(r) }) }
    private fun title(r: LinearLayout, sub: String) {
        r.addView(label("Salah Stickers", 28f, -1, true))
        r.addView(label(sub, 13f, muted)); gap(r, 18)
    }
    private fun showHome() {
        val r = root(); title(r, "استيكراتك… بطريقتك ✨")
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(22), dp(20), dp(22))
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                intArrayOf(android.graphics.Color.rgb(105, 69, 226), android.graphics.Color.rgb(25, 165, 180))
            ).apply { cornerRadius = dp(25).toFloat() }
        }
        hero.addView(label("حوّل صورك وفيديوهاتك\nلاستيكرات مميزة", 24f, -1, true))
        hero.addView(label("بخطوات سهلة وواجهة بسيطة", 14f, 0xFFEDE9FF.toInt()))
        r.addView(hero); gap(r, 24)
        r.addView(label("ابدأ من هنا", 19f, -1, true)); gap(r, 8)
        r.addView(button("▦   مكتبتي\nاستيكراتي المحفوظة", panel) { showLibrary() }, LinearLayout.LayoutParams(-1, dp(92)))
        gap(r, 14)
        r.addView(button("＋   إنشاء استيكر جديد", purple) { showCreate() }, LinearLayout.LayoutParams(-1, dp(76)))
        gap(r, 22); r.addView(label("صورة • فيديو متحرك • فيديو بالصوت", 13f, muted))
        show(r)
    }
    private fun showCreate() {
        val r = root()
        r.addView(button("‹   رجوع", panel) { showHome() }); gap(r, 18)
        title(r, "اختار الملف اللي عايز تحوّله")
        r.addView(label("اختار من معرض الموبايل", 19f, -1, true)); gap(r, 12)
        r.addView(button("▧   صورة", panel) { imagePicker.launch("image/*") }, LinearLayout.LayoutParams(-1, dp(76)))
        gap(r, 12)
        r.addView(button("▶   فيديو", purple) { videoPicker.launch("video/*") }, LinearLayout.LayoutParams(-1, dp(76)))
        gap(r, 18); r.addView(label("بعد الاختيار هتظهر لك المعاينة وإعدادات بسيطة.", 13f, muted))
        show(r)
    }
    private fun showOptions() {
        val r = root()
        r.addView(button("‹   رجوع", panel) { showCreate() }); gap(r, 12)
        title(r, if (selectedIsVideo) "إعدادات الفيديو" else "إعدادات الصورة")
        if (selectedIsVideo) {
            preview = VideoView(this)
            r.addView(preview, LinearLayout.LayoutParams(-1, dp(210)))
            selected?.let { preview.setVideoURI(it); preview.setOnPreparedListener { p -> p.isLooping = true; preview.start() } }
            gap(r, 10); r.addView(label("مدة الاستيكر بالثواني", 15f, -1, true))
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            startInput = EditText(this).apply { hint = "من"; setText("0"); setTextColor(-1); setHintTextColor(muted); inputType = 8194; background = card(panel); setPadding(dp(12),0,dp(12),0) }
            endInput = EditText(this).apply { hint = "إلى"; setText("5"); setTextColor(-1); setHintTextColor(muted); inputType = 8194; background = card(panel); setPadding(dp(12),0,dp(12),0) }
            row.addView(startInput, LinearLayout.LayoutParams(0, dp(52), 1f))
            row.addView(android.view.View(this), LinearLayout.LayoutParams(dp(10), 1))
            row.addView(endInput, LinearLayout.LayoutParams(0, dp(52), 1f)); r.addView(row)
            gap(r, 10)
            r.addView(android.widget.Switch(this).apply {
                text = "احتفظ بصوت الفيديو"; setTextColor(-1); isChecked = includeAudio
                setOnCheckedChangeListener { _, v -> includeAudio = v }
            })
            r.addView(label("الصوت يُحفظ كفيديو MP4 منفصل؛ واتساب لا يضع صوتًا داخل الاستيكر.", 12f, muted))
        } else {
            val image = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER; background = card(panel); setPadding(dp(8),dp(8),dp(8),dp(8)) }
            selected?.let { image.setImageURI(it) }
            r.addView(image, LinearLayout.LayoutParams(-1, dp(245)))
        }
        gap(r, 12)
        r.addView(android.widget.Switch(this).apply {
            text = "إزالة الخلفية"; setTextColor(-1); isChecked = removeBackground
            setOnCheckedChangeListener { _, v -> removeBackground = v }
        })
        r.addView(label("اقفل الاختيار للاحتفاظ بالخلفية الأصلية.", 12f, muted))
        gap(r, 16)
        status = label("راجع اختياراتك ثم صدّر الاستيكر.", 13f, muted); r.addView(status)
        gap(r, 8)
        r.addView(button("تصدير الاستيكر", purple) {
            if (selectedIsVideo) { exportAnimatedSticker { if (includeAudio) exportClip() } } else exportImageSticker()
        }, LinearLayout.LayoutParams(-1, dp(62)))
        gap(r, 10)
        r.addView(button("إضافة مجموعة الاستيكرات إلى واتساب", cyan) {
            val count = File(filesDir, "wa_stickers").listFiles()?.count { it.isFile && it.extension.equals("webp", true) } ?: 0
            if (count >= 3) addStickerPackToWhatsApp()
            else status.text = "لازم تصدّر 3 استيكرات متحركة على الأقل. واتساب لا يضيف استيكرًا منفردًا بهذه الطريقة، ومشاركة الملف كصورة لن تجعله استيكرًا."
        }, LinearLayout.LayoutParams(-1, dp(58)))
        show(r)
    }
    private fun showLibrary() {
        val r = root(); r.addView(button("‹   رجوع", panel) { showHome() }); gap(r, 12)
        title(r, "استيكراتي المحفوظة")
        val dir = File(filesDir, "library").apply { mkdirs() }
        val files = dir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: emptyList()
        val animatedCount = File(filesDir, "wa_stickers").listFiles()?.count { it.isFile && it.extension.equals("webp", true) } ?: 0
        val staticCount = File(filesDir, "static_stickers").listFiles()?.count { it.isFile && it.extension.equals("webp", true) } ?: 0
        r.addView(button("إضافة مجموعة الاستيكرات المتحركة ($animatedCount)", cyan) { addStickerPackToWhatsApp(true) }, LinearLayout.LayoutParams(-1, dp(58)))
        gap(r, 8)
        r.addView(button("إضافة مجموعة الصور الثابتة ($staticCount)", purple) { addStickerPackToWhatsApp(false) }, LinearLayout.LayoutParams(-1, dp(58)))
        gap(r, 16)
        if (files.isEmpty()) {
            r.addView(label("مكتبتك لسه فاضية", 20f, -1, true))
            r.addView(label("أي استيكر تصدّره هيظهر هنا.", 13f, muted))
        } else files.forEach { file ->
            val item = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = card(panel); setPadding(dp(12),dp(8),dp(12),dp(8)) }
            item.addView(label(file.name, 12f, -1), LinearLayout.LayoutParams(0,-2,1f))
            val isVideo = file.extension.equals("mp4", true)
            item.addView(button(if (isVideo) "مشاركة الفيديو بالصوت" else "استيكر محفوظ", if (isVideo) purple else panel) {
                if (!isVideo) {
                    Toast.makeText(this, "استخدم زر إضافة المجموعة بالأعلى لإضافة الاستيكرات إلى واتساب.", Toast.LENGTH_LONG).show()
                    return@button
                }
                try {
                    val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "video/mp4"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(send, "مشاركة الفيديو الأصلي بالصوت"))
                } catch (e: Exception) {
                    Toast.makeText(this, "تعذر مشاركة الفيديو: ${e.message}", Toast.LENGTH_LONG).show()
                }
            })
            r.addView(item, LinearLayout.LayoutParams(-1,-2)); gap(r,8)
        }
        show(r)
    }
    private fun saveToLibrary(source: File, name: String = source.name) {
        try { val dir = File(filesDir, "library").apply { mkdirs() }; source.inputStream().use { input -> File(dir,name).outputStream().use { input.copyTo(it) } } } catch (_: Exception) {}
    }


    private fun exportImageSticker() {
        val uri = selected ?: run { status.text = "اختار صورة الأول."; return }
        Thread {
            try {
                val source = contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it) }
                    ?: throw IllegalStateException("مش قادر أفتح الصورة.")
                val scale = minOf(512f / source.width, 512f / source.height)
                val w = (source.width * scale).toInt().coerceAtLeast(1)
                val h = (source.height * scale).toInt().coerceAtLeast(1)
                val bitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                canvas.drawColor(android.graphics.Color.TRANSPARENT)
                val left = (512 - w) / 2f
                val top = (512 - h) / 2f
                canvas.drawBitmap(source, null, RectF(left, top, left + w, top + h), null)
                source.recycle()
                val outputBitmap = if (removeBackground) {
                    val segmenter = SubjectSegmentation.getClient(SubjectSegmenterOptions.Builder().enableForegroundConfidenceMask().build())
                    try {
                        Tasks.await(segmenter.getInitTask())
                        val mask = Tasks.await(segmenter.process(InputImage.fromBitmap(bitmap, 0)))
                        val buffer = (mask.foregroundConfidenceMask ?: throw IllegalStateException("تعذر إزالة الخلفية.")).duplicate()
                        buffer.rewind()
                        val pixels = IntArray(512 * 512)
                        bitmap.getPixels(pixels, 0, 512, 0, 0, 512, 512)
                        for (i in pixels.indices) {
                            val alpha = (android.graphics.Color.alpha(pixels[i]) * buffer.get().coerceIn(0f, 1f)).toInt()
                            pixels[i] = (pixels[i] and 0x00FFFFFF) or (alpha shl 24)
                        }
                        Bitmap.createBitmap(pixels, 512, 512, Bitmap.Config.ARGB_8888)
                    } finally { segmenter.close() }
                } else bitmap
                if (outputBitmap !== bitmap) bitmap.recycle()
                val temp = File(cacheDir, "salah_static_${System.currentTimeMillis()}.webp")
                var quality = 90
                var encoded = false
                while (quality >= 40) {
                    temp.outputStream().use { encoded = outputBitmap.compress(Bitmap.CompressFormat.WEBP, quality, it) }
                    if (encoded && temp.length() <= 100 * 1024L) break
                    quality -= 10
                }
                outputBitmap.recycle()
                if (!encoded || temp.length() > 100 * 1024L) throw IllegalStateException("حجم الصورة أكبر من 100 كيلوبايت، جرّب صورة أبسط.")
                val name = "Salah_Static_Sticker_${System.currentTimeMillis()}.webp"
                val packDir = File(filesDir, "static_stickers").apply { mkdirs() }
                File(packDir, name).outputStream().use { out -> temp.inputStream().use { it.copyTo(out) } }
                saveToLibrary(temp, name)
                temp.delete()
                contentResolver.notifyChange(Uri.parse("content://${StaticStickerContentProvider.AUTHORITY}/metadata"), null)
                runOnUiThread { status.text = "تم إنشاء الاستيكر الثابت وحفظه داخل المكتبة فقط، من غير إضافته لمعرض الصور." }
            } catch (e: Exception) {
                runOnUiThread { status.text = "فشل إنشاء الاستيكر: ${e.message}" }
            }
        }.start()
    }

    private fun exportClip() {
        val uri = selected ?: run { status.text = "اختار فيديو الأول."; return }
        val start = ((startInput.text.toString().toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0) * 1000.0).toLong()
        val end = ((endInput.text.toString().toDoubleOrNull() ?: 5.0).coerceAtLeast(0.0) * 1000.0).toLong()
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
                    saveToLibrary(out, "Salah_Video_" + System.currentTimeMillis() + ".mp4")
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
            val seconds = (startInput.text.toString().toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
            val bitmap = retriever.getFrameAtTime((seconds * 1_000_000.0).toLong(), MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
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

    private fun exportAnimatedSticker(onComplete: (() -> Unit)? = null) {
        val uri = selected ?: run { status.text = "اختار فيديو الأول."; return }
        val startSec = (startInput.text.toString().toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
        val endSec = (endInput.text.toString().toDoubleOrNull() ?: 5.0).coerceAtLeast(0.0)
        if (endSec <= startSec) { status.text = "وقت النهاية لازم يكون بعد البداية."; return }
        if (endSec - startSec > 5.0) { status.text = "الستيكر المتحرك محدود بخمس ثوانٍ في النسخة دي. قلل المدة."; return }
        val savedCount = File(filesDir, "wa_stickers").listFiles()?.count { it.isFile && it.extension.equals("webp", true) } ?: 0
        if (savedCount >= 30) { status.text = "مجموعة الاستيكرات المتحركة وصلت للحد الأقصى: 30 استيكرًا."; return }

        status.text = "جاري استخراج الإطارات وإزالة الخلفية…"
        Thread {
            var retriever: MediaMetadataRetriever? = null
            var segmenter: SubjectSegmenter? = null
            var encoder: WebPAnimEncoder? = null
            val temp = File(cacheDir, "salah_animated_${System.currentTimeMillis()}.webp")
            try {
                retriever = MediaMetadataRetriever()
                retriever.setDataSource(this, uri)
                val videoDuration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                val startMs = (startSec * 1000.0).toLong()
                val endMs = (endSec * 1000.0).toLong()
                if (endMs > videoDuration) throw IllegalArgumentException("وقت النهاية أكبر من مدة الفيديو.")
                if (removeBackground) {
                    val options = SubjectSegmenterOptions.Builder().enableForegroundConfidenceMask().build()
                    segmenter = SubjectSegmentation.getClient(options)
                    Tasks.await(segmenter.getInitTask())
                }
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
                    val inputBitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
                    val inputCanvas = Canvas(inputBitmap)
                    inputCanvas.drawColor(android.graphics.Color.TRANSPARENT)
                    val ratio = minOf(512f / source.width, 512f / source.height)
                    val scaledWidth = (source.width * ratio).toInt().coerceAtLeast(1)
                    val scaledHeight = (source.height * ratio).toInt().coerceAtLeast(1)
                    val left = (512 - scaledWidth) / 2f
                    val top = (512 - scaledHeight) / 2f
                    inputCanvas.drawBitmap(source, null, RectF(left, top, left + scaledWidth, top + scaledHeight), null)
                    source.recycle()
                    val frameBitmap = if (removeBackground) {
                        val mask = Tasks.await(segmenter!!.process(InputImage.fromBitmap(inputBitmap, 0)))
                        val maskBuffer = (mask.foregroundConfidenceMask ?: throw IllegalStateException("تعذر الحصول على قناع إزالة الخلفية.")).duplicate()
                        maskBuffer.rewind()
                        val pixels = IntArray(512 * 512)
                        inputBitmap.getPixels(pixels, 0, 512, 0, 0, 512, 512)
                        for (i in pixels.indices) {
                            val confidence = maskBuffer.get().coerceIn(0f, 1f)
                            val old = pixels[i]
                            val alpha = (android.graphics.Color.alpha(old) * confidence).toInt()
                            pixels[i] = (old and 0x00FFFFFF) or (alpha shl 24)
                        }
                        Bitmap.createBitmap(pixels, 512, 512, Bitmap.Config.ARGB_8888).also { inputBitmap.recycle() }
                    } else inputBitmap
                    encoder.addFrame(timeMs - startMs, frameBitmap)
                    frameBitmap.recycle()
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
                saveToLibrary(temp, stickerName)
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
            status.text = "صدّر 3 استيكرات متحركة على الأقل لإضافتها إلى واتساب. الحد الأقصى للمجموعة 10 استيكرات."
            return
        }
        try {
            val intent = Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK").apply {
                putExtra("sticker_pack_id", StickerContentProvider.PACK_ID)
                putExtra("sticker_pack_authority", StickerContentProvider.AUTHORITY)
                putExtra("sticker_pack_name", "Salah Stickers")
            }
            startActivity(intent)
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
