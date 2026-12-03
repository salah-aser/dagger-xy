package com.salah.stickers

import android.app.Activity
import android.content.Intent
import android.app.AlertDialog
import androidx.core.content.FileProvider
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.os.Build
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
    private val webpImporter = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> if (uris.isNotEmpty()) importWebpFiles(uris) }
    private val videoImporter = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> if (uris.isNotEmpty()) importVideoFiles(uris) }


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
        r.addView(label("بعد حفظ 3 استيكرات أو أكثر، افتح مكتبتي لإضافة المجموعة كاملة إلى واتساب.", 12f, muted))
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
        gap(r, 8)
        r.addView(button("استيراد استيكرات WebP القديمة من المعرض", panel) { webpImporter.launch(arrayOf("image/webp")) }, LinearLayout.LayoutParams(-1, dp(54)))
        gap(r, 8)
        r.addView(button("استيراد فيديوهات MP4 القديمة", panel) { videoImporter.launch(arrayOf("video/mp4")) }, LinearLayout.LayoutParams(-1, dp(54)))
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


    private fun importWebpFiles(uris: List<Uri>) {
        if (Build.VERSION.SDK_INT < 28) {
            Toast.makeText(this, "استيراد WebP المتحرك يحتاج Android 9 أو أحدث.", Toast.LENGTH_LONG).show()
            return
        }
        var imported = 0
        var rejected = 0
        uris.forEach { uri ->
            try {
                val temp = File(cacheDir, "import_${System.currentTimeMillis()}_${imported}.webp")
                contentResolver.openInputStream(uri)?.use { input -> temp.outputStream().use { input.copyTo(it) } }
                    ?: throw IllegalStateException("تعذر قراءة الملف")
                val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(contentResolver, uri))
                val animated = drawable is AnimatedImageDrawable
                val maxSize = if (animated) 500 * 1024L else 100 * 1024L
                if (drawable.intrinsicWidth != 512 || drawable.intrinsicHeight != 512 || temp.length() > maxSize) {
                    temp.delete()
                    rejected++
                    return@forEach
                }
                if (drawable is AnimatedImageDrawable) drawable.stop()
                val targetDir = File(filesDir, if (animated) "wa_stickers" else "static_stickers").apply { mkdirs() }
                val existing = targetDir.listFiles()?.count { it.isFile && it.extension.equals("webp", true) } ?: 0
                if (existing >= 30) {
                    temp.delete()
                    rejected++
                    return@forEach
                }
                val name = "Salah_Imported_${if (animated) "Animated" else "Static"}_${System.currentTimeMillis()}_${imported}.webp"
                File(targetDir, name).outputStream().use { out -> temp.inputStream().use { it.copyTo(out) } }
                saveToLibrary(temp, name)
                temp.delete()
                imported++
            } catch (_: Exception) { rejected++ }
        }
        contentResolver.notifyChange(Uri.parse("content://${StickerContentProvider.AUTHORITY}/metadata"), null)
        contentResolver.notifyChange(Uri.parse("content://${StaticStickerContentProvider.AUTHORITY}/metadata"), null)
        Toast.makeText(this, "تم استيراد $imported ملف، وتعذر استيراد $rejected. افتح المكتبة مرة أخرى.", Toast.LENGTH_LONG).show()
        showLibrary()
    }

    private fun importVideoFiles(uris: List<Uri>) {
        var imported = 0
        uris.forEach { uri ->
            try {
                val name = "Salah_Imported_Video_${System.currentTimeMillis()}_$imported.mp4"
                val target = File(filesDir, "library").apply { mkdirs() }.resolve(name)
                contentResolver.openInputStream(uri)?.use { input -> target.outputStream().use { input.copyTo(it) } }
                    ?: throw IllegalStateException("تعذر قراءة الفيديو")
                imported++
            } catch (_: Exception) { }
        }
        Toast.makeText(this, "تم استيراد $imported فيديو إلى مكتبتك.", Toast.LENGTH_LONG).show()
        showLibrary()
    }

    private fun exportImageSticker() {
        val uri = selected ?: run { status.text = "اختار صورة الأول."; return }
        val currentStaticCount = File(filesDir, "static_stickers").listFiles()?.count { it.isFile && it.extension.equals("webp", true) } ?: 0
        if (currentStaticCount >= 30) { status.text = "مجموعة الصور الثابتة وصلت للحد الأقصى: 30 استيكرًا."; return }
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
        status.text = "جاري حفظ نسخة الفيديو الأصلية بالصوت داخل المكتبة…"
        val out = File(cacheDir, "salah_clip_${System.currentTimeMillis()}.mp4")
        val clipping = ClippingConfiguration.Builder().setStartPositionMs(start).setEndPositionMs(end).build()
        val item = MediaItem.Builder().setUri(uri).setClippingConfiguration(clipping).build()
        val edited = EditedMediaItem.Builder(item).build()
        val transformer = Transformer.Builder(this).addListener(object : Transformer.Listener {
            override fun onCompleted(composition: Composition, result: ExportResult) {
                try {
                    saveToLibrary(out, "Salah_Video_${System.currentTimeMillis()}.mp4")
                    out.delete()
                    runOnUiThread { status.text = "تم حفظ الفيديو الأصلي بالصوت داخل مكتبة التطبيق فقط." }
                } catch (e: Exception) {
                    runOnUiThread { status.text = "تعذر حفظ الفيديو: ${e.message}" }
                }
            }
            override fun onError(composition: Composition, result: ExportResult, exception: ExportException) {
                out.delete()
                runOnUiThread { status.text = "فشل تصدير الفيديو بالصوت: ${exception.message}" }
            }
        }).build()
        transformer.start(edited, out.absolutePath)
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
                if (temp.length() > 500 * 1024L) throw IllegalStateException("حجم الستيكر أكبر من 500 كيلوبايت المسموح لواتساب. جرّب مقطعًا أقصر أو أقل حركة.")
                if (Build.VERSION.SDK_INT >= 28) {
                    val checkDrawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(temp))
                    if (checkDrawable !is AnimatedImageDrawable) throw IllegalStateException("الملف الناتج مش WebP متحرك فعليًا؛ أوقفت حفظه بدل ما يتحفظ كصورة ثابتة.")
                    if (checkDrawable.intrinsicWidth != 512 || checkDrawable.intrinsicHeight != 512) throw IllegalStateException("أبعاد الاستيكر الناتج غير مطابقة لمقاس 512 في 512.")
                    checkDrawable.stop()
                }
                val stickerName = "Salah_Animated_Sticker_${System.currentTimeMillis()}.webp"
                val packDir = File(filesDir, "wa_stickers").apply { mkdirs() }
                File(packDir, stickerName).outputStream().use { output -> temp.inputStream().use { it.copyTo(output) } }
                contentResolver.notifyChange(Uri.parse("content://${StickerContentProvider.AUTHORITY}/metadata"), null)
                saveToLibrary(temp, stickerName)
                temp.delete()
                contentResolver.notifyChange(Uri.parse("content://${StickerContentProvider.AUTHORITY}/metadata"), null)
                runOnUiThread {
                    status.text = "تم إنشاء الاستيكر المتحرك وحفظه داخل المكتبة فقط، من غير إضافته لمعرض الصور."
                    onComplete?.invoke()
                }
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

    private fun addStickerPackToWhatsApp(animated: Boolean) {
        val packDir = File(filesDir, if (animated) "wa_stickers" else "static_stickers")
        val count = packDir.listFiles()?.count { it.isFile && it.extension.equals("webp", true) } ?: 0
        if (count < 3) {
            Toast.makeText(this, if (animated) "لازم تحفظ 3 استيكرات متحركة على الأقل قبل إضافة المجموعة." else "لازم تحفظ 3 استيكرات صور ثابتة على الأقل قبل إضافة المجموعة.", Toast.LENGTH_LONG).show()
            return
        }
        if (count > 30) { Toast.makeText(this, "المجموعة فيها أكتر من 30 استيكر. احذف الزائد الأول.", Toast.LENGTH_LONG).show(); return }
        val authority = if (animated) StickerContentProvider.AUTHORITY else StaticStickerContentProvider.AUTHORITY
        val packId = if (animated) StickerContentProvider.PACK_ID else StaticStickerContentProvider.PACK_ID
        val packName = if (animated) "Salah Animated Stickers" else "Salah Photo Stickers"
        val intent = Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK").apply {
            putExtra("sticker_pack_id", packId)
            putExtra("sticker_pack_authority", authority)
            putExtra("sticker_pack_name", packName)
        }
        val targets = listOf("com.whatsapp", "com.whatsapp.w4b").filter { packageManager.getLaunchIntentForPackage(it) != null }
        if (targets.isEmpty()) { Toast.makeText(this, "نزّل واتساب أو واتساب بيزنس الأول.", Toast.LENGTH_LONG).show(); return }
        if (targets.size == 1) {
            try { intent.setPackage(targets.first()); startActivity(intent) }
            catch (e: Exception) { Toast.makeText(this, "تعذر فتح واتساب: ${e.message}", Toast.LENGTH_LONG).show() }
        } else {
            AlertDialog.Builder(this).setTitle("اختار التطبيق")
                .setItems(arrayOf("WhatsApp", "WhatsApp Business")) { _, which ->
                    try { intent.setPackage(targets[which]); startActivity(intent) }
                    catch (e: Exception) { Toast.makeText(this, "تعذر فتح واتساب: ${e.message}", Toast.LENGTH_LONG).show() }
                }.show()
        }
    }

}
