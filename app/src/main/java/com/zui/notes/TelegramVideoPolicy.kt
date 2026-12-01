package com.zui.notes

internal const val TELEGRAM_VIDEO_MAX_BYTES = 50L * 1024 * 1024

internal fun validTelegramVideoSize(size: Long): Boolean = size in 1..TELEGRAM_VIDEO_MAX_BYTES
