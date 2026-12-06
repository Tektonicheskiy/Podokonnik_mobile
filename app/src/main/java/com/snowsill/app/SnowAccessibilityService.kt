package com.snowsill.app

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class SnowAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var pending = false
    private val scan = Runnable {
        pending = false
        doScan()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        SnowBus.active = true
        schedule()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        schedule()
    }

    private fun schedule() {
        if (!pending) {
            pending = true
            handler.postDelayed(scan, 350)
        }
    }

    private fun doScan() {
        val root = rootInActiveWindow ?: return
        val d = resources.displayMetrics.density
        val out = ArrayList<Rect>()
        try {
            collect(root, out, d, 0)
        } catch (e: Exception) {
        }
        SnowBus.publish(out)
    }

    private fun collect(node: AccessibilityNodeInfo, out: ArrayList<Rect>, d: Float, depth: Int) {
        if (out.size >= 90 || depth > 25) return
        if (!node.isVisibleToUser) return
        val r = Rect()
        node.getBoundsInScreen(r)
        val w = r.width()
        val h = r.height()
        if (node.isClickable && w >= 28 * d && h >= 28 * d && w <= 220 * d && h <= 220 * d) {
            out.add(Rect(r))
        }
        for (i in 0 until node.childCount) {
            val c = node.getChild(i) ?: continue
            collect(c, out, d, depth + 1)
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacks(scan)
        SnowBus.active = false
        SnowBus.publish(emptyList())
        super.onDestroy()
    }
}
