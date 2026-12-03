package com.salah.stickers

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileOutputStream

class StaticStickerContentProvider : ContentProvider() {
    companion object {
        const val AUTHORITY = "com.salah.stickers.staticstickercontentprovider"
        const val PACK_ID = "salah_static_stickers"
        private const val METADATA = 1
        private const val SINGLE_METADATA = 2
        private const val STICKERS = 3
        private const val STICKER_ASSET = 4
        private const val TRAY_ASSET = 5

        const val COL_PACK_ID = "sticker_pack_identifier"
        const val COL_PACK_NAME = "sticker_pack_name"
        const val COL_PUBLISHER = "sticker_pack_publisher"
        const val COL_PACK_ICON = "sticker_pack_icon"
        const val COL_ANDROID_LINK = "android_play_store_link"
        const val COL_IOS_LINK = "ios_app_download_link"
        const val COL_EMAIL = "sticker_pack_publisher_email"
        const val COL_WEBSITE = "sticker_pack_publisher_website"
        const val COL_PRIVACY = "sticker_pack_privacy_policy_website"
        const val COL_LICENSE = "sticker_pack_license_agreement_website"
        const val COL_VERSION = "image_data_version"
        const val COL_AVOID_CACHE = "whatsapp_will_not_cache_stickers"
        const val COL_ANIMATED = "animated_sticker_pack"
        const val COL_FILE = "sticker_file_name"
        const val COL_EMOJI = "sticker_emoji"
        const val COL_ACCESSIBILITY = "sticker_accessibility_text"
    }

    private lateinit var matcher: UriMatcher
    private lateinit var stickerDir: File
    private lateinit var trayFile: File

    override fun onCreate(): Boolean {
        val ctx = context ?: return false
        stickerDir = File(ctx.filesDir, "static_stickers").apply { mkdirs() }
        trayFile = File(ctx.cacheDir, "salah_sticker_tray.png")
        matcher = UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(AUTHORITY, "metadata", METADATA)
            addURI(AUTHORITY, "metadata/*", SINGLE_METADATA)
            addURI(AUTHORITY, "stickers/*", STICKERS)
            addURI(AUTHORITY, "stickers_asset/$PACK_ID/tray.png", TRAY_ASSET)
            addURI(AUTHORITY, "stickers_asset/$PACK_ID/*", STICKER_ASSET)
        }
        ensureTrayIcon()
        return true
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        return when (matcher.match(uri)) {
            METADATA, SINGLE_METADATA -> MatrixCursor(arrayOf(
                COL_PACK_ID, COL_PACK_NAME, COL_PUBLISHER, COL_PACK_ICON, COL_ANDROID_LINK,
                COL_IOS_LINK, COL_EMAIL, COL_WEBSITE, COL_PRIVACY, COL_LICENSE,
                COL_VERSION, COL_AVOID_CACHE, COL_ANIMATED
            )).apply {
                addRow(arrayOf(PACK_ID, "Salah Photo Stickers", "Salah", "tray.png", "", "", "", "", "", "", (stickerDir.listFiles()?.filter { it.isFile && it.extension.equals("webp", true) }?.maxOfOrNull { it.lastModified() }?.toString() ?: "1"), 0, 0))
            }
            STICKERS -> MatrixCursor(arrayOf(COL_FILE, COL_EMOJI, COL_ACCESSIBILITY)).apply {
                stickerDir.listFiles()?.filter { it.isFile && it.extension.equals("webp", true) }?.sortedBy { it.name }?.forEach {
                    addRow(arrayOf(it.name, "😀", "ملصق ثابت"))
                }
            }
            else -> throw IllegalArgumentException("Unknown URI: $uri")
        }
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        val file = when (matcher.match(uri)) {
            TRAY_ASSET -> { ensureTrayIcon(); trayFile }
            STICKER_ASSET -> File(stickerDir, uri.lastPathSegment ?: return null)
            else -> return null
        }
        if (!file.exists()) return null
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        return AssetFileDescriptor(pfd, 0, AssetFileDescriptor.UNKNOWN_LENGTH)
    }

    override fun getType(uri: Uri): String = when (matcher.match(uri)) {
        METADATA -> "vnd.android.cursor.dir/vnd.$AUTHORITY.metadata"
        SINGLE_METADATA -> "vnd.android.cursor.item/vnd.$AUTHORITY.metadata"
        STICKERS -> "vnd.android.cursor.dir/vnd.$AUTHORITY.stickers"
        STICKER_ASSET -> "image/webp"
        TRAY_ASSET -> "image/png"
        else -> throw IllegalArgumentException("Unknown URI: $uri")
    }

    private fun ensureTrayIcon() {
        if (trayFile.exists()) return
        val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.TRANSPARENT)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(93, 53, 177) }
        canvas.drawCircle(48f, 48f, 46f, paint)
        paint.color = Color.WHITE
        paint.textSize = 54f
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("S", 48f, 67f, paint)
        FileOutputStream(trayFile).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException()
}
