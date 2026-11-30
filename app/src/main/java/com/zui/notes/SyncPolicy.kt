package com.zui.notes

/** Decisions use equality against the last acknowledged server value, including tombstones (null). */
internal enum class SyncDecision { NOOP, PUSH, PULL, ADVANCE, CONFLICT, MISSING_HISTORY, INCONSISTENT_HISTORY }
internal enum class ConflictValidation { READY, LOCAL_CHANGED, SERVER_CHANGED }

/** Foreground lifecycle is enforced by repeatOnLifecycle; these gates prevent unsafe sync starts. */
internal fun mayStartAutomaticSync(online: Boolean, noteEditing: Boolean, calendarEditing: Boolean, deleting: Boolean, hasConflicts: Boolean): Boolean =
    online && !noteEditing && !calendarEditing && !deleting && !hasConflicts

internal fun validRemoteRecord(kind: String, id: String, version: Long): Boolean {
    if (version <= 0 || id.length !in 1..100 || !id.matches(Regex("[A-Za-z0-9_.:-]+"))) return false
    if (kind in setOf("note", "library", "study")) return true
    if (kind != "calendar" || !id.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}:[0-9]{2}"))) return false
    return try {
        java.time.LocalDate.parse(id.substring(0, 10))
        id.substring(11).toInt() in 0..23
    } catch (_: Exception) { false }
}

internal fun needsAttachmentDeletionReview(kind: String, remoteValue: String?, hasLocalAttachment: Boolean): Boolean =
    kind in setOf("note", "study") && remoteValue == null && hasLocalAttachment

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
    // A rollback or changed payload at the same version cannot safely replace local data.
    if (hasBaseline && (remoteVersion < baselineVersion || (remoteVersion == baselineVersion && remote != baseline))) {
        return SyncDecision.INCONSISTENT_HISTORY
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
