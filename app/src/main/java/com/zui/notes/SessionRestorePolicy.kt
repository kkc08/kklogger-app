package com.zui.notes

internal enum class SessionRestoreFailure { SIGN_IN_AGAIN, RETRY }

/** Only an explicit server rejection invalidates a saved session; outages must not erase it. */
internal fun sessionRestoreFailure(status: Int?): SessionRestoreFailure =
    if (status == 401) SessionRestoreFailure.SIGN_IN_AGAIN else SessionRestoreFailure.RETRY

/** Never open a different account's local database using a saved session. */
internal fun restoredAccountMatches(savedId: String, serverId: String): Boolean = savedId == serverId
