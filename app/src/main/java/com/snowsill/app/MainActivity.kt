package com.snowsill.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var layout: LinearLayout

    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    private fun addText(text: String, size: Float = 16f) {
        layout.addView(TextView(this).apply {
            this.text = text
            textSize = size
            setPadding(0, dp(10), 0, dp(4))
        })
    }

    private fun addButton(text: String, onClick: () -> Unit) {
        layout.addView(Button(this).apply {
            this.text = text
            setOnClickListener { onClick() }
        })
    }

    private fun addSeek(max: Int, progress: Int, onChange: (Int) -> Unit) {
        layout.addView(SeekBar(this).apply {
            this.max = max
            this.progress = progress
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) onChange(p)
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        })
    }

    private fun addSwitch(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        layout.addView(Switch(this).apply {
            this.text = text
            isChecked = checked
            setPadding(0, dp(8), 0, dp(8))
            setOnCheckedChangeListener { _, c -> onChange(c) }
        })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("snow", Context.MODE_PRIVATE)

        layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }

        addText("Подоконник — зима", 26f)
        addText("Снег падает поверх рабочего стола и приложений и копится сугробами на иконках и кнопках.")

        addButton("Включить снег") { startSnow() }
        addButton("Выключить снег") {
            this@MainActivity.stopService(Intent(this@MainActivity, SnowService::class.java))
        }
        addButton("Сугробы на настоящих иконках (спецвозможности)") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        addText("Включи «Подоконник: снег на иконках» в списке служб. Без этого сугробы лежат на примерной сетке рабочего стола.", 13f)

        addText("Густота снега")
        addSeek(400, prefs.getInt("density", 150)) {
            prefs.edit().putInt("density", maxOf(20, it)).apply()
        }

        addText("Ветер: влево ← → вправо")
        addSeek(200, prefs.getInt("wind", 0) + 100) {
            prefs.edit().putInt("wind", it - 100).apply()
        }

        addSwitch("Порывы ветра", prefs.getBoolean("gust", true)) {
            prefs.edit().putBoolean("gust", it).apply()
        }
        addSwitch("Сугробы на иконках", prefs.getBoolean("piles", true)) {
            prefs.edit().putBoolean("piles", it).apply()
        }

        setContentView(ScrollView(this).apply { addView(layout) })
    }

    private fun startSnow() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        startForegroundService(Intent(this, SnowService::class.java))
    }
}
