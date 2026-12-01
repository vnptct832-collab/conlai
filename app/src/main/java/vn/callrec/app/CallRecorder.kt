package vn.callrec.app

import android.content.Context
import android.media.MediaRecorder
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log

/** Bọc MediaRecorder: ghi âm thẳng vào một file trong Recordings/GhiAmCuocGoi. */
class CallRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var pfd: ParcelFileDescriptor? = null
    private var uri: Uri? = null

    /** Thời điểm bắt đầu ghi (ms). */
    var startedAt: Long = 0L
        private set

    val isRecording: Boolean
        get() = recorder != null

    /** Bắt đầu ghi. Thử nguồn âm thanh đã chọn trước, hỏng thì thử các nguồn khác. */
    fun start(): Boolean {
        if (recorder != null) return true
        val newUri = Storage.createPending(context) ?: return false

        for (source in Prefs.sourceOrder(context)) {
            val fd: ParcelFileDescriptor = (
                try {
                    context.contentResolver.openFileDescriptor(newUri, "rwt")
                } catch (e: Exception) {
                    Log.e(TAG, "Không mở được file", e)
                    null
                }
            ) ?: break

            val r = MediaRecorder(context)
            try {
                r.setAudioSource(source)
                r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                r.setAudioChannels(1)
                r.setAudioSamplingRate(44100)
                r.setAudioEncodingBitRate(96000)
                r.setOutputFile(fd.fileDescriptor)
                r.prepare()
                r.start()
                recorder = r
                pfd = fd
                uri = newUri
                startedAt = System.currentTimeMillis()
                Log.i(TAG, "Đang ghi với nguồn âm thanh $source")
                return true
            } catch (e: Exception) {
                Log.w(TAG, "Nguồn âm thanh $source không dùng được", e)
                try { r.release() } catch (_: Exception) {}
                try { fd.close() } catch (_: Exception) {}
            }
        }

        Storage.discard(context, newUri)
        return false
    }

    /**
     * Dừng ghi. Trả về Uri của file (chưa hoàn tất — gọi Storage.publish để đặt tên),
     * hoặc null nếu bản ghi hỏng (ví dụ quá ngắn, không có dữ liệu).
     */
    fun stop(): Uri? {
        val r = recorder ?: return null
        var ok = true
        try {
            r.stop()
        } catch (e: Exception) {
            ok = false
            Log.w(TAG, "Dừng ghi lỗi", e)
        }
        try { r.release() } catch (_: Exception) {}
        recorder = null
        try { pfd?.close() } catch (_: Exception) {}
        pfd = null

        val u = uri ?: return null
        uri = null
        if (!ok) {
            Storage.discard(context, u)
            return null
        }
        return u
    }

    companion object {
        private const val TAG = "CallRecorder"
    }
}
