package com.example.autoclicker

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var storageManager: ScriptStorageManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        storageManager = ScriptStorageManager(this)

        val etInterval = EditText(this).apply {
            hint = "单点默认间隔（毫秒，如 100）"
            setText("100")
        }

        val etLoop = EditText(this).apply {
            hint = "循环次数（0 为无限循环）"
            setText("0")
        }

        val btnAccessibility = Button(this).apply {
            text = "1. 开启辅助功能权限"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }

        val btnOverlay = Button(this).apply {
            text = "2. 开启悬浮窗权限"
            setOnClickListener {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                    )
                } else {
                    Toast.makeText(this, "已获得悬浮窗权限", Toast.LENGTH_SHORT).show()
                }
            }
        }

        val btnStart = Button(this).apply {
            text = "3. 启动悬浮连点器"
            setOnClickListener {
                if (!checkReady()) return@setOnClickListener
                syncParamsFromInputs(etInterval, etLoop)
                AutoClickService.pendingScript = null
                startService(Intent(this, AutoClickService::class.java).apply {
                    action = "ACTION_SHOW_OVERLAY"
                })
            }
        }

        val btnLoadScript = Button(this).apply {
            text = "读取本地存档"
            setOnClickListener {
                if (!checkReady()) return@setOnClickListener
                showSavedScriptsDialog()
            }
        }

        val btnStop = Button(this).apply {
            text = "关闭悬浮窗"
            setOnClickListener {
                startService(Intent(this, AutoClickService::class.java).apply {
                    action = "ACTION_HIDE_OVERLAY"
                })
            }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 80, 40, 40)
            addView(etInterval)
            addView(etLoop)
            addView(btnAccessibility)
            addView(btnOverlay)
            addView(btnStart)
            addView(btnLoadScript)
            addView(btnStop)
        }

        setContentView(root)
    }

    private fun checkReady(): Boolean {
        if (AutoClickService.instance == null) {
            Toast.makeText(this, "请先在辅助功能中开启本应用服务", Toast.LENGTH_SHORT).show()
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "请先授予悬浮窗权限", Toast.LENGTH_SHORT).show()
            return false
        }
        return true
    }

    private fun syncParamsFromInputs(etInterval: EditText, etLoop: EditText) {
        val interval = etInterval.text.toString().toLongOrNull() ?: 100L
        val loop = etLoop.text.toString().toIntOrNull() ?: 0
        AutoClickService.defaultIntervalMs = interval.coerceAtLeast(10L)
        AutoClickService.defaultLoopCount = loop.coerceAtLeast(0)
    }

    private fun showSavedScriptsDialog() {
        val scripts = storageManager.loadAllScripts()
        if (scripts.isEmpty()) {
            Toast.makeText(this, "暂无本地存档", Toast.LENGTH_SHORT).show()
            return
        }

        val labels = scripts.map {
            "${it.name}（${it.steps.size}步 / 循环:${if (it.loopCount == 0) "无限" else it.loopCount}）"
        }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("选择本地存档")
            .setItems(labels) { _, which ->
                val chosen = scripts[which]
                AutoClickService.pendingScript = chosen
                startService(Intent(this, AutoClickService::class.java).apply {
                    action = "ACTION_LOAD_SCRIPT"
                })
            }
            .setNegativeButton("取消", null)
            .show()
    }
}
