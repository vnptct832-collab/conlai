package vn.callrec.app

import android.content.Context
import android.content.SharedPreferences
import android.media.MediaRecorder

/** Một lựa chọn nguồn âm thanh cho MediaRecorder. */
data class AudioSourceOption(val source: Int, val label: String)

object Prefs {
    private const val FILE = "settings"
    private const val KEY_AUTO = "auto_record"
    private const val KEY_OVERLAY = "show_overlay"
    private const val KEY_SOURCE = "audio_source_index"
    private const val KEY_OVERLAY_X = "overlay_x"
    private const val KEY_OVERLAY_Y = "overlay_y"

    /**
     * Thứ tự cũng là thứ tự dự phòng: nếu nguồn đã chọn không khởi động được,
     * app sẽ lần lượt thử các nguồn còn lại.
     */
    val SOURCES = listOf(
        AudioSourceOption(MediaRecorder.AudioSource.VOICE_RECOGNITION, "Nhận dạng giọng nói (khuyên dùng)"),
        AudioSourceOption(MediaRecorder.AudioSource.VOICE_COMMUNICATION, "Giao tiếp thoại"),
        AudioSourceOption(MediaRecorder.AudioSource.MIC, "Micro"),
        AudioSourceOption(MediaRecorder.AudioSource.CAMCORDER, "Micro quay phim"),
        AudioSourceOption(MediaRecorder.AudioSource.VOICE_CALL, "Luồng cuộc gọi (thường bị hệ thống chặn)")
    )

    private fun sp(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun autoRecord(ctx: Context): Boolean = sp(ctx).getBoolean(KEY_AUTO, true)
    fun setAutoRecord(ctx: Context, value: Boolean) = sp(ctx).edit().putBoolean(KEY_AUTO, value).apply()

    fun showOverlay(ctx: Context): Boolean = sp(ctx).getBoolean(KEY_OVERLAY, true)
    fun setShowOverlay(ctx: Context, value: Boolean) = sp(ctx).edit().putBoolean(KEY_OVERLAY, value).apply()

    fun sourceIndex(ctx: Context): Int =
        sp(ctx).getInt(KEY_SOURCE, 0).coerceIn(0, SOURCES.size - 1)

    fun setSourceIndex(ctx: Context, value: Int) = sp(ctx).edit().putInt(KEY_SOURCE, value).apply()

    /** Nguồn đã chọn đứng đầu, các nguồn khác theo sau làm dự phòng. */
    fun sourceOrder(ctx: Context): List<Int> {
        val first = SOURCES[sourceIndex(ctx)].source
        return listOf(first) + SOURCES.map { it.source }.filter { it != first }
    }

    fun overlayX(ctx: Context, default: Int): Int = sp(ctx).getInt(KEY_OVERLAY_X, default)
    fun overlayY(ctx: Context, default: Int): Int = sp(ctx).getInt(KEY_OVERLAY_Y, default)
    fun setOverlayPos(ctx: Context, x: Int, y: Int) =
        sp(ctx).edit().putInt(KEY_OVERLAY_X, x).putInt(KEY_OVERLAY_Y, y).apply()
}
