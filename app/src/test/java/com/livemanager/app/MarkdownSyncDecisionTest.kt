package com.livemanager.app

import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownSyncDecisionTest {
    @Test fun identicalCopiesAdvanceTheBaselineWithoutWriting() {
        assertEquals(MarkdownSyncDecision.UNCHANGED, decideMarkdownSync("same", "same", "old"))
    }

    @Test fun externalOnlyChangeIsImported() {
        assertEquals(MarkdownSyncDecision.IMPORT_EXTERNAL, decideMarkdownSync("base", "external", "base"))
    }

    @Test fun localOnlyChangeIsExported() {
        assertEquals(MarkdownSyncDecision.EXPORT_LOCAL, decideMarkdownSync("local", "base", "base"))
    }

    @Test fun divergentChangesAreNeverSilentlyResolved() {
        assertEquals(MarkdownSyncDecision.CONFLICT, decideMarkdownSync("local", "external", "base"))
    }

    @Test fun bothChangedToSameContentIsNotAConflict() {
        assertEquals(MarkdownSyncDecision.UNCHANGED, decideMarkdownSync("new", "new", "base"))
    }
}
