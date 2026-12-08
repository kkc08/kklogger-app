package com.zui.notes

import org.junit.Assert.assertEquals
import org.junit.Test

class SyncPolicyTest {
    private fun decision(local: String?, baseline: String?, baseVersion: Long, remote: String?, remoteVersion: Long) =
        decideSync(local, true, baseline, baseVersion, true, remote, remoteVersion)

    @Test fun newLocalRecordIsUploaded() {
        assertEquals(SyncDecision.PUSH, decideSync("local", false, null, 0, false, null, 0))
    }
    @Test fun remoteRecordOnNewDeviceIsDownloaded() {
        assertEquals(SyncDecision.PULL, decideSync(null, false, null, 0, true, "remote", 1))
    }
    @Test fun localAndRemoteIndependentEditsConflict() {
        assertEquals(SyncDecision.CONFLICT, decision("local", "old", 1, "remote", 2))
    }
    @Test fun localDeleteVersusRemoteEditConflicts() {
        assertEquals(SyncDecision.CONFLICT, decision(null, "old", 1, "remote", 2))
    }
    @Test fun remoteDeleteVersusLocalEditConflicts() {
        assertEquals(SyncDecision.CONFLICT, decision("local", "old", 1, null, 2))
    }
    @Test fun unchangedLocalAcceptsRemoteDelete() {
        assertEquals(SyncDecision.PULL, decision("old", "old", 1, null, 2))
    }
    @Test fun localDeleteIsUploadedIfRemoteUnchanged() {
        assertEquals(SyncDecision.PUSH, decision(null, "old", 1, "old", 1))
    }
    @Test fun serverAcceptedPreviousWriteButClientCrashed() {
        assertEquals(SyncDecision.ADVANCE, decision("new", "old", 1, "new", 2))
    }
    @Test fun matchingNewRecordsEstablishBaseline() {
        assertEquals(SyncDecision.ADVANCE, decideSync("same", false, null, 0, true, "same", 1))
    }
    @Test fun remoteHistoryMissingDoesNotOverwriteData() {
        assertEquals(SyncDecision.MISSING_HISTORY, decideSync("local", true, "old", 1, false, null, 0))
    }
    @Test fun unchangedRecordsAreNoOp() {
        assertEquals(SyncDecision.NOOP, decision("same", "same", 1, "same", 1))
    }
    @Test fun sameDeletedRecordAdvancesBaseline() {
        assertEquals(SyncDecision.ADVANCE, decision(null, "old", 1, null, 2))
    }
    @Test fun unchangedConflictCanBeResolved() {
        assertEquals(ConflictValidation.READY, validateConflict("device", "device", true, 3, 3, "server", "server"))
    }
    @Test fun conflictCannotResolveAfterLocalChange() {
        assertEquals(ConflictValidation.LOCAL_CHANGED, validateConflict("new device edit", "device", true, 3, 3, "server", "server"))
    }
    @Test fun conflictCannotResolveAfterServerChangeOrRemoval() {
        assertEquals(ConflictValidation.SERVER_CHANGED, validateConflict("device", "device", true, 4, 3, "server", "server"))
        assertEquals(ConflictValidation.SERVER_CHANGED, validateConflict("device", "device", false, 0, 3, null, "server"))
        assertEquals(ConflictValidation.SERVER_CHANGED, validateConflict("device", "device", true, 3, 3, "changed", "server"))
    }
    @Test fun tombstoneConflictCanBeResolved() {
        assertEquals(ConflictValidation.READY, validateConflict(null, null, true, 3, 3, "server", "server"))
    }
    @Test fun malformedRemoteRecordsAreRejected() {
        assertEquals(true, validRemoteRecord("note", "550e8400-e29b-41d4-a716-446655440000", 1))
        assertEquals(true, validRemoteRecord("calendar", "2026-11-30:23", 7))
        assertEquals(false, validRemoteRecord("calendar", "2026-02-30:09", 1))
        assertEquals(false, validRemoteRecord("calendar", "2026-11-30:24", 1))
        assertEquals(false, validRemoteRecord("note", "../note", 1))
        assertEquals(false, validRemoteRecord("note", "valid", 0))
        assertEquals(false, validRemoteRecord("other", "valid", 1))
    }
    @Test fun rolledBackServerVersionCannotOverwriteLocalData() {
        assertEquals(SyncDecision.INCONSISTENT_HISTORY, decision("local", "local", 3, "old server", 2))
    }
    @Test fun sameVersionWithDifferentServerContentIsNotTrusted() {
        assertEquals(SyncDecision.INCONSISTENT_HISTORY, decision("local", "local", 3, "other", 3))
    }
    @Test fun remoteDeletionOfNoteWithLocalImageNeedsReview() {
        assertEquals(true, needsAttachmentDeletionReview("note", null, true))
        assertEquals(false, needsAttachmentDeletionReview("note", null, false))
        assertEquals(false, needsAttachmentDeletionReview("note", "remote data", true))
        assertEquals(false, needsAttachmentDeletionReview("calendar", null, true))
    }
    @Test fun automaticSyncRequiresOnlineModeAndSafeUiState() {
        assertEquals(true, mayStartAutomaticSync(true, false, false, false, false))
        assertEquals(false, mayStartAutomaticSync(false, false, false, false, false))
        assertEquals(false, mayStartAutomaticSync(true, true, false, false, false))
        assertEquals(false, mayStartAutomaticSync(true, false, true, false, false))
        assertEquals(false, mayStartAutomaticSync(true, false, false, true, false))
        assertEquals(false, mayStartAutomaticSync(true, false, false, false, true))
    }
    @Test fun acceptsLibraryAndStudyRecordIds() {
        assertEquals(true, validRemoteRecord("library", "book-1", 1))
        assertEquals(true, validRemoteRecord("study", "session-1", 1))
        assertEquals(false, validRemoteRecord("study", "bad/id", 1))
        assertEquals(true, needsAttachmentDeletionReview("study", null, true))
    }

}
