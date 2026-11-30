package com.zui.notes

/** Decisions use equality against the last acknowledged server value, including tombstones (null). */
internal enum class SyncDecision { NOOP, PUSH, PULL, ADVANCE, CONFLICT, MISSING_HISTORY }
internal enum class ConflictValidation { READY, LOCAL_CHANGED, SERVER_CHANGED }

internal fun validateConflict(
    localNow: String?, expectedLocal: String?,
    remoteExists: Boolean, remoteVersion: Long, expectedVersion: Long,
    remoteValue: String?, expectedRemote: String?,
): ConflictValidation = when {
    localNow != expectedLocal -> ConflictValidation.LOCAL_CHANGED
    !remoteExists || remoteVersion != expectedVersion || remoteValue != expectedRemote -> ConflictValidation.SERVER_CHANGED
    else -> ConflictValidation.READY
}

internal fun decideSync(
    local: String?,
    hasBaseline: Boolean,
    baseline: String?,
    baselineVersion: Long,
    hasRemote: Boolean,
    remote: String?,
    remoteVersion: Long,
): SyncDecision {
    if (!hasRemote) {
        if (hasBaseline) return SyncDecision.MISSING_HISTORY
        return if (local == null) SyncDecision.NOOP else SyncDecision.PUSH
    }
    val localChanged = if (hasBaseline) local != baseline else local != null
    val remoteChanged = !hasBaseline || remoteVersion != baselineVersion
    return when {
        localChanged && remoteChanged && local != remote -> SyncDecision.CONFLICT
        localChanged && !remoteChanged -> SyncDecision.PUSH
        remoteChanged && !localChanged -> SyncDecision.PULL
        remoteChanged && local == remote -> SyncDecision.ADVANCE
        else -> SyncDecision.NOOP
    }
}
