package com.namazim.app.data

/** One position reading, kept apart from Android's Location so the rules for choosing one can be tested. */
data class Fix(
    val latitude: Double,
    val longitude: Double,
    /** Radius in metres the position is expected to lie within. */
    val accuracyM: Float,
    /** SystemClock.elapsedRealtime() when the reading was taken. */
    val takenAtMs: Long,
) {
    companion object {
        /** Used when the phone gives no accuracy: treated as very poor. */
        const val UNKNOWN_ACCURACY_M = 10_000f

        /** The more accurate of two readings; on a tie the newer one. */
        fun better(a: Fix?, b: Fix): Fix = when {
            a == null -> b
            b.accuracyM < a.accuracyM -> b
            b.accuracyM == a.accuracyM && b.takenAtMs > a.takenAtMs -> b
            else -> a
        }

        /** Whether a saved reading may stand in for asking the phone again. */
        fun reusable(fix: Fix, nowMs: Long, maxAgeMs: Long, goodEnoughM: Float): Boolean {
            val age = nowMs - fix.takenAtMs
            return age in 0..maxAgeMs && fix.accuracyM <= goodEnoughM
        }
    }
}
