package vn.callrec.app

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.MediaStore
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.ListView
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {

    private lateinit var list: ListView
    private lateinit var txtPerm: TextView
    private lateinit var txtService: TextView
    private lateinit var txtBattery: TextView
    private lateinit var txtEmpty: TextView

    private val adapter = RecAdapter()
    private var player: MediaPlayer? = null
    private var playingId: Long = -1L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        list = findViewById(R.id.list)
        val header = layoutInflater.inflate(R.layout.header_settings, list, false)
        list.addHeaderView(header, null, false)
        list.adapter = adapter

        txtPerm = header.findViewById(R.id.txtPermStatus)
        txtService = header.findViewById(R.id.txtServiceStatus)
        txtBattery = header.findViewById(R.id.txtBatteryStatus)
        txtEmpty = header.findViewById(R.id.txtEmpty)

        header.findViewById<Button>(R.id.btnPermissions).setOnClickListener { requestPerms() }
        header.findViewById<Button>(R.id.btnAccessibility).setOnClickListener {
            open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        header.findViewById<Button>(R.id.btnAppInfo).setOnClickListener {
            open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
        header.findViewById<Button>(R.id.btnBattery).setOnClickListener { requestBattery() }

        val swAuto = header.findViewById<Switch>(R.id.swAuto)
        swAuto.isChecked = Prefs.autoRecord(this)
        swAuto.setOnCheckedChangeListener { _, checked -> Prefs.setAutoRecord(this, checked) }

        val swOverlay = header.findViewById<Switch>(R.id.swOverlay)
        swOverlay.isChecked = Prefs.showOverlay(this)
        swOverlay.setOnCheckedChangeListener { _, checked -> Prefs.setShowOverlay(this, checked) }

        val spSource = header.findViewById<Spinner>(R.id.spSource)
        val sourceAdapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            Prefs.SOURCES.map { it.label }
        )
        sourceAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spSource.adapter = sourceAdapter
        spSource.setSelection(Prefs.sourceIndex(this))
        spSource.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                Prefs.setSourceIndex(this@MainActivity, position)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        list.setOnItemClickListener { parent, _, position, _ ->
            val rec = parent.getItemAtPosition(position) as? Recording
            if (rec != null) togglePlay(rec)
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        reload()
    }

    override fun onDestroy() {
        stopPlayer()
        super.onDestroy()
    }

    // ---------------------------------------------------------------- trạng thái thiết lập

    private fun neededPermissions(): List<String> {
        val perms = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.READ_CONTACTS
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.READ_MEDIA_AUDIO)
        } else {
            perms.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        return perms
    }

    private fun missingPermissions(): List<String> =
        neededPermissions().filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }

    private fun permLabel(p: String): String = when (p) {
        Manifest.permission.RECORD_AUDIO -> "Micro"
        Manifest.permission.READ_PHONE_STATE -> "Điện thoại"
        Manifest.permission.READ_CALL_LOG -> "Nhật ký cuộc gọi"
        Manifest.permission.READ_CONTACTS -> "Danh bạ"
        else -> "Nhạc và âm thanh"
    }

    private fun isServiceEnabled(): Boolean {
        if (CallRecorderService.running) return true
        val am = getSystemService(AccessibilityManager::class.java) ?: return false
        return am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.resolveInfo?.serviceInfo?.packageName == packageName }
    }

    private fun refreshStatus() {
        val ok = getColor(R.color.ok)
        val warn = getColor(R.color.warn)

        val missing = missingPermissions()
        if (missing.isEmpty()) {
            txtPerm.text = "✓ Đã cấp đủ quyền"
            txtPerm.setTextColor(ok)
        } else {
            txtPerm.text = "Còn thiếu quyền: " + missing.joinToString(", ") { permLabel(it) }
            txtPerm.setTextColor(warn)
        }

        if (isServiceEnabled()) {
            txtService.text = "✓ Dịch vụ đang bật"
            txtService.setTextColor(ok)
        } else {
            txtService.text = "✗ Dịch vụ chưa bật — app chưa thể ghi âm"
            txtService.setTextColor(warn)
        }

        val pm = getSystemService(PowerManager::class.java)
        if (pm != null && pm.isIgnoringBatteryOptimizations(packageName)) {
            txtBattery.text = "✓ Đã bỏ tối ưu hóa pin"
            txtBattery.setTextColor(ok)
        } else {
            txtBattery.text = "Chưa bỏ tối ưu hóa pin — máy có thể tự tắt app"
            txtBattery.setTextColor(warn)
        }
    }

    private fun requestPerms() {
        val missing = missingPermissions()
        if (missing.isEmpty()) {
            toast("Đã đủ quyền")
            return
        }
        requestPermissions(missing.toTypedArray(), REQ_PERMS)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshStatus()
        reload()
        if (requestCode == REQ_PERMS && missingPermissions().isNotEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("Vẫn còn thiếu quyền")
                .setMessage("Nếu hộp thoại không hiện nữa, hãy vào Thông tin ứng dụng › Quyền và cấp thủ công: Micro, Điện thoại, Nhật ký cuộc gọi, Danh bạ, Nhạc và âm thanh.")
                .setPositiveButton("Mở Thông tin ứng dụng") { _, _ ->
                    open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                }
                .setNegativeButton("Để sau", null)
                .show()
        }
    }

    @SuppressLint("BatteryLife")
    private fun requestBattery() {
        val pm = getSystemService(PowerManager::class.java)
        if (pm != null && pm.isIgnoringBatteryOptimizations(packageName)) {
            open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } else {
            open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        }
    }

    // ---------------------------------------------------------------- danh sách bản ghi

    private fun reload() {
        adapter.items = Storage.list(this)
        adapter.notifyDataSetChanged()
        txtEmpty.visibility = if (adapter.items.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun togglePlay(rec: Recording) {
        if (playingId == rec.id) {
            stopPlayer()
            return
        }
        stopPlayer()
        val mp = MediaPlayer()
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            mp.setDataSource(this, rec.uri)
            mp.setOnCompletionListener { stopPlayer() }
            mp.prepare()
            mp.start()
            player = mp
            playingId = rec.id
        } catch (e: Exception) {
            try { mp.release() } catch (_: Exception) {}
            toast("Không phát được bản ghi này")
        }
        adapter.notifyDataSetChanged()
    }

    private fun stopPlayer() {
        val mp = player
        if (mp != null) {
            try { mp.stop() } catch (_: Exception) {}
            try { mp.release() } catch (_: Exception) {}
        }
        player = null
        playingId = -1L
        adapter.notifyDataSetChanged()
    }

    private fun showOptions(rec: Recording) {
        val labels = arrayOf(
            if (playingId == rec.id) "Dừng phát" else "Phát",
            "Mở bằng ứng dụng khác",
            "Chia sẻ",
            "Xóa"
        )
        AlertDialog.Builder(this)
            .setTitle(rec.title)
            .setItems(labels) { _, which ->
                when (which) {
                    0 -> togglePlay(rec)
                    1 -> open(
                        Intent(Intent.ACTION_VIEW)
                            .setDataAndType(rec.uri, "audio/*")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    )
                    2 -> {
                        val send = Intent(Intent.ACTION_SEND)
                            .setType("audio/mp4")
                            .putExtra(Intent.EXTRA_STREAM, rec.uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        open(Intent.createChooser(send, "Chia sẻ bản ghi"))
                    }
                    3 -> confirmDelete(rec)
                    else -> {}
                }
            }
            .show()
    }

    private fun confirmDelete(rec: Recording) {
        AlertDialog.Builder(this)
            .setTitle("Xóa bản ghi này?")
            .setMessage(rec.title + "\n" + rec.info)
            .setPositiveButton("Xóa") { _, _ -> delete(rec) }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun delete(rec: Recording) {
        if (playingId == rec.id) stopPlayer()
        try {
            contentResolver.delete(rec.uri, null, null)
            reload()
        } catch (e: SecurityException) {
            // File không do bản cài hiện tại tạo ra (ví dụ sau khi cài lại app): nhờ hệ thống xác nhận
            try {
                val request = MediaStore.createDeleteRequest(contentResolver, listOf(rec.uri))
                startIntentSenderForResult(request.intentSender, REQ_DELETE, null, 0, 0, 0)
            } catch (e2: Exception) {
                toast("Không xóa được bản ghi")
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_DELETE) reload()
    }

    // ---------------------------------------------------------------- tiện ích

    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: Exception) {
            toast("Không mở được màn hình này trên máy bạn")
        }
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    private inner class RecAdapter : BaseAdapter() {
        var items: List<Recording> = emptyList()

        override fun getCount(): Int = items.size

        override fun getItem(position: Int): Any = items[position]

        override fun getItemId(position: Int): Long = items[position].id

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val v = convertView ?: layoutInflater.inflate(R.layout.item_recording, parent, false)
            val rec = items[position]
            v.findViewById<TextView>(R.id.recName).text = rec.title
            v.findViewById<TextView>(R.id.recInfo).text = rec.info
            v.findViewById<TextView>(R.id.recPlay).text = if (rec.id == playingId) "■" else "▶"
            v.findViewById<View>(R.id.recMore).setOnClickListener { showOptions(rec) }
            return v
        }
    }

    companion object {
        private const val REQ_PERMS = 1
        private const val REQ_DELETE = 2
    }
}
