package com.example.autoclicker

enum class ActionType {
    CLICK,
    SWIPE
}

data class ActionStep(
    val startX: Float,
    val startY: Float,
    val endX: Float = startX,
    val endY: Float = startY,
    val durationMs: Long = 25L,
    val delayAfterMs: Long = 100L,
    val type: ActionType = ActionType.CLICK
)
