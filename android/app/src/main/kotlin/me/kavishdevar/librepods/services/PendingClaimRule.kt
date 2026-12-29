package me.kavishdevar.librepods.services

/** A claim held back until the AirPods list their other devices is dropped after this long. */
internal const val PENDING_CLAIM_MAX_AGE_MS = 15_000L

/** Connecting because this phone plays media also takes the AirPods over; a call connects without that. */
internal fun claimsAfterConnecting(trigger: String) = trigger == "media"

/** Whether a claim held back [ageMs] ago still goes out once the other devices are listed. */
internal fun shouldSendPendingClaim(ageMs: Long, phonePlaying: Boolean) =
    ageMs < PENDING_CLAIM_MAX_AGE_MS && phonePlaying
