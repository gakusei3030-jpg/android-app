package com.livemanager.app

/** Deterministic three-way merge decision; never guesses when both copies diverge. */
internal enum class MarkdownSyncDecision { UNCHANGED, IMPORT_EXTERNAL, EXPORT_LOCAL, CONFLICT }

internal fun decideMarkdownSync(localHash: String, externalHash: String, baseHash: String): MarkdownSyncDecision =
    when {
        localHash == externalHash -> MarkdownSyncDecision.UNCHANGED
        localHash == baseHash -> MarkdownSyncDecision.IMPORT_EXTERNAL
        externalHash == baseHash -> MarkdownSyncDecision.EXPORT_LOCAL
        else -> MarkdownSyncDecision.CONFLICT
    }
