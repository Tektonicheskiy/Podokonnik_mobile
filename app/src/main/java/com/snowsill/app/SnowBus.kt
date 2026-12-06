package com.snowsill.app

import android.graphics.Rect

object SnowBus {
    @Volatile var rects: List<Rect> = emptyList()
    @Volatile var version: Int = 0
    @Volatile var active: Boolean = false

    fun publish(list: List<Rect>) {
        rects = list
        version++
    }
}
