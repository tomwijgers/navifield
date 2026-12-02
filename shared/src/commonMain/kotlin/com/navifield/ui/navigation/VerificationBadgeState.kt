package com.navifield.ui.navigation

/**
 * Local download and lookahead verification state shown on track and media surfaces.
 */
enum class VerificationBadgeState {
    NONE,
    DOWNLOADING,
    OFFLINE_VERIFIED,
    LOOKAHEAD_CACHED,
    VERIFICATION_FAILED,
}
