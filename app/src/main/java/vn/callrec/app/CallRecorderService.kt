package vn.callrec.app

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import android.provider.ContactsContract
import android.telephony.TelephonyManager
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Dịch vụ Trợ năng: theo dõi trạng thái cuộc gọi, tự ghi âm hoặc hiện nút ghi âm nổi.
 * Trên Android 10 trở lên, app thường chỉ được dùng micro trong lúc gọi khi có dịch vụ Trợ năng đang bật.
 */
class CallRecorderService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var recorder: CallRecorder
    private var windowManager: WindowManager? = null
    private var receiverRegistered = false

    // Nút nổi
    private var overlay: TextView? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private val overlayBg = GradientDrawable()

    // Trạng thái cuộc gọi hiện tại
    private var lastState: String = TelephonyManager.EXTRA_STATE_IDLE
    private var inCall = false
    private var incoming = false
    private var number: String? = null
    private var callStartedAt = 0L

    private data class CallSnapshot(
        val callStartedAt: Long,
        val recStartedAt: Long,
        val incoming: Boolean,
        val number: String?
    )

    private val phoneReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
            val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
            // Hệ thống gửi 2 lần: một lần có số (khi có quyền Nhật ký cuộc gọi), một lần không có.
            @Suppress("DEPRECATION")
            val num = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
            if (!num.isNullOrBlank()) number = num
            onPhoneState(state)
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            updateOverlay()
            if (overlay != null) handler.postDelayed(this, 1000L)
        }
    }

    // ---------------------------------------------------------------- vòng đời dịch vụ

    override fun onServiceConnected() {
        super.onServiceConnected()
        recorder = CallRecorder(this)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        overlayBg.cornerRadius = dp(24).toFloat()

        val filter = IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(phoneReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(phoneReceiver, filter)
        }
        receiverRegistered = true
        running = true
        Log.i(TAG, "Dịch vụ ghi âm đã sẵn sàng")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Không cần đọc sự kiện màn hình.
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        shutdown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        shutdown()
        super.onDestroy()
    }

    private fun shutdown() {
        running = false
        if (receiverRegistered) {
            try { unregisterReceiver(phoneReceiver) } catch (_: Exception) {}
            receiverRegistered = false
        }
        if (::recorder.isInitialized && recorder.isRecording) {
            finishRecording(snapshot(), waitForCallLog = false)
        }
        hideOverlay()
    }

    // ---------------------------------------------------------------- cuộc gọi

    private fun onPhoneState(state: String) {
        when (state) {
            TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                if (!inCall) {
                    inCall = true
                    incoming = lastState == TelephonyManager.EXTRA_STATE_RINGING
                    callStartedAt = System.currentTimeMillis()
                    if (Prefs.showOverlay(this)) showOverlay()
                    if (Prefs.autoRecord(this)) {
                        // Đợi đường âm thanh cuộc gọi ổn định rồi mới ghi
                        handler.postDelayed({ if (inCall) startRecording() }, 700L)
                    }
                }
            }
            TelephonyManager.EXTRA_STATE_IDLE -> {
                if (inCall) {
                    if (recorder.isRecording) finishRecording(snapshot(), waitForCallLog = true)
                    hideOverlay()
                }
                inCall = false
                incoming = false
                number = null
            }
        }
        lastState = state
    }

    private fun snapshot(): CallSnapshot {
        val now = System.currentTimeMillis()
        return CallSnapshot(
            callStartedAt = if (callStartedAt > 0L) callStartedAt else now,
            recStartedAt = if (recorder.startedAt > 0L) recorder.startedAt else now,
            incoming = incoming,
            number = number
        )
    }

    private fun startRecording() {
        if (recorder.isRecording) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            toast("Chưa cấp quyền Ghi âm cho ứng dụng")
            return
        }
        if (!recorder.start()) {
            toast("Không ghi âm được. Hãy thử đổi nguồn âm thanh trong ứng dụng.")
        }
        updateOverlay()
    }

    private fun finishRecording(snap: CallSnapshot, waitForCallLog: Boolean) {
        val uri = recorder.stop()
        updateOverlay()
        if (uri == null) {
            toast("Bản ghi bị lỗi hoặc quá ngắn nên không được lưu")
            return
        }
        val save = Runnable {
            val num = snap.number ?: numberFromCallLog(snap.callStartedAt)
            Storage.publish(this, uri, buildName(snap, num))
            toast("Đã lưu bản ghi âm")
        }
        // Với cuộc gọi đi, số điện thoại đôi khi chỉ có trong nhật ký cuộc gọi sau khi cúp máy
        if (waitForCallLog && snap.number == null) handler.postDelayed(save, 2500L) else save.run()
    }

    private fun toggleRecording() {
        if (recorder.isRecording) {
            finishRecording(snapshot(), waitForCallLog = false)
        } else {
            startRecording()
        }
    }

    private fun numberFromCallLog(since: Long): String? {
        if (checkSelfPermission(Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) return null
        return try {
            contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.NUMBER),
                "${CallLog.Calls.DATE} >= ?",
                arrayOf((since - 60_000L).toString()),
                "${CallLog.Calls.DATE} DESC"
            )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        } catch (e: Exception) {
            Log.w(TAG, "Không đọc được nhật ký cuộc gọi", e)
            null
        }
    }

    private fun contactName(num: String): String? {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        return try {
            val lookup = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(num))
            contentResolver.query(lookup, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        } catch (e: Exception) {
            null
        }
    }

    /** Ví dụ: 2026-12-01_20-15-03_GoiDen_Nguyen Van A_0901234567 */
    private fun buildName(snap: CallSnapshot, num: String?): String {
        val time = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date(snap.recStartedAt))
        val parts = mutableListOf(time, if (snap.incoming) "GoiDen" else "GoiDi")
        if (!num.isNullOrBlank()) {
            contactName(num)?.let { name -> parts.add(name.replace("_", " ")) }
            parts.add(num)
        }
        return parts.joinToString("_")
            .replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "-")
            .take(120)
    }

    // ---------------------------------------------------------------- nút ghi âm nổi

    @SuppressLint("ClickableViewAccessibility")
    private fun showOverlay() {
        if (overlay != null) return
        val wm = windowManager ?: return
        val tv = TextView(this)
        tv.setTextColor(Color.WHITE)
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        tv.setPadding(dp(16), dp(10), dp(16), dp(10))
        tv.gravity = Gravity.CENTER
        tv.elevation = dp(6).toFloat()
        tv.background = overlayBg

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START
        params.x = Prefs.overlayX(this, dp(16))
        params.y = Prefs.overlayY(this, dp(160))

        tv.setOnTouchListener(DragListener())
        try {
            wm.addView(tv, params)
        } catch (e: Exception) {
            Log.e(TAG, "Không hiện được nút nổi", e)
            return
        }
        overlay = tv
        overlayParams = params
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    private fun updateOverlay() {
        val tv = overlay ?: return
        val recording = ::recorder.isInitialized && recorder.isRecording
        if (recording) {
            val sec = ((System.currentTimeMillis() - recorder.startedAt) / 1000L).toInt().coerceAtLeast(0)
            tv.text = String.format(Locale.US, "●  %02d:%02d", sec / 60, sec % 60)
            overlayBg.setColor(Color.parseColor("#E0D93636"))
        } else {
            tv.text = "●  Ghi âm"
            overlayBg.setColor(Color.parseColor("#CC333A45"))
        }
    }

    private fun hideOverlay() {
        handler.removeCallbacks(tick)
        val tv = overlay ?: return
        try { windowManager?.removeView(tv) } catch (_: Exception) {}
        overlay = null
        overlayParams = null
    }

    /** Kéo để di chuyển, chạm để bật/tắt ghi âm. */
    private inner class DragListener : View.OnTouchListener {
        private var startX = 0
        private var startY = 0
        private var downX = 0f
        private var downY = 0f
        private var moved = false

        override fun onTouch(v: View, e: MotionEvent): Boolean {
            val p = overlayParams ?: return false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = p.x
                    startY = p.y
                    downX = e.rawX
                    downY = e.rawY
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - downX).toInt()
                    val dy = (e.rawY - downY).toInt()
                    if (!moved && (abs(dx) > dp(8) || abs(dy) > dp(8))) moved = true
                    if (moved) {
                        p.x = startX + dx
                        p.y = startY + dy
                        try { windowManager?.updateViewLayout(v, p) } catch (_: Exception) {}
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) {
                        Prefs.setOverlayPos(this@CallRecorderService, p.x, p.y)
                    } else {
                        toggleRecording()
                    }
                }
            }
            return true
        }
    }

    // ---------------------------------------------------------------- tiện ích

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

    private fun toast(msg: String) {
        handler.post { Toast.makeText(applicationContext, msg, Toast.LENGTH_SHORT).show() }
    }

    companion object {
        private const val TAG = "CallRecorderService"

        /** true khi dịch vụ Trợ năng đang chạy. */
        @Volatile
        var running = false
            private set
    }
}
