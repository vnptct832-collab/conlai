package vn.callrec.app

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Một bản ghi đã lưu. */
data class Recording(
    val id: Long,
    val uri: Uri,
    val fileName: String,
    val size: Long,
    val dateAddedSec: Long,
    val durationMs: Long
) {
    /** Tên file dạng: 2026-12-01_20-15-03_GoiDen_Ten-danh-ba_0901234567.m4a */
    val title: String
        get() {
            val base = fileName.removeSuffix(".m4a")
            val parts = base.split("_")
            if (parts.size >= 3 && (parts[2] == "GoiDen" || parts[2] == "GoiDi")) {
                val dir = if (parts[2] == "GoiDen") "↙ Gọi đến" else "↗ Gọi đi"
                val who = parts.drop(3).joinToString(" · ")
                return if (who.isEmpty()) "$dir · không rõ số" else "$dir · $who"
            }
            return base
        }

    val info: String
        get() {
            val date = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                .format(Date(dateAddedSec * 1000L))
            val sec = durationMs / 1000L
            val dur = if (sec > 0) String.format(Locale.US, "%d:%02d", sec / 60, sec % 60) else "--:--"
            val sz = if (size >= 1_048_576L) {
                String.format(Locale.US, "%.1f MB", size / 1_048_576.0)
            } else {
                "${size / 1024L} KB"
            }
            return "$date · $dur · $sz"
        }
}

/** Lưu và đọc bản ghi trong thư mục công khai Recordings/GhiAmCuocGoi. */
object Storage {
    private const val TAG = "Storage"

    val RELATIVE_DIR: String = Environment.DIRECTORY_RECORDINGS + "/GhiAmCuocGoi"

    fun collection(): Uri = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    /** Tạo một file trống (đang ở trạng thái chờ) để ghi vào. */
    fun createPending(ctx: Context): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, "dang-ghi_${System.currentTimeMillis()}.m4a")
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
            put(MediaStore.Audio.Media.RELATIVE_PATH, RELATIVE_DIR)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }
        return try {
            ctx.contentResolver.insert(collection(), values)
        } catch (e: Exception) {
            Log.e(TAG, "Không tạo được file ghi âm", e)
            null
        }
    }

    /** Đặt tên cuối cùng và hoàn tất file để hiện trong danh sách / Quản lý tệp. */
    fun publish(ctx: Context, uri: Uri, name: String) {
        val candidates = listOf("$name.m4a", "${name}_${System.currentTimeMillis() % 100000}.m4a")
        for (fileName in candidates) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.IS_PENDING, 0)
            }
            try {
                if (ctx.contentResolver.update(uri, values, null, null) > 0) return
            } catch (e: Exception) {
                Log.w(TAG, "Đổi tên thành $fileName lỗi", e)
            }
        }
        // Đổi tên không được thì ít nhất cũng hoàn tất file
        try {
            val values = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
            ctx.contentResolver.update(uri, values, null, null)
        } catch (e: Exception) {
            Log.e(TAG, "Không hoàn tất được file", e)
        }
    }

    fun discard(ctx: Context, uri: Uri) {
        try {
            ctx.contentResolver.delete(uri, null, null)
        } catch (e: Exception) {
            Log.w(TAG, "Không xóa được file lỗi", e)
        }
    }

    fun list(ctx: Context): List<Recording> {
        val out = ArrayList<Recording>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DURATION
        )
        val selection = "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?"
        val args = arrayOf("$RELATIVE_DIR%")
        val sort = "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        try {
            ctx.contentResolver.query(collection(), projection, selection, args, sort)?.use { c ->
                val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val iName = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val iSize = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val iDate = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val iDur = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                while (c.moveToNext()) {
                    val id = c.getLong(iId)
                    out.add(
                        Recording(
                            id = id,
                            uri = ContentUris.withAppendedId(collection(), id),
                            fileName = c.getString(iName) ?: "",
                            size = c.getLong(iSize),
                            dateAddedSec = c.getLong(iDate),
                            durationMs = c.getLong(iDur)
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Không đọc được danh sách bản ghi", e)
        }
        return out
    }
}
