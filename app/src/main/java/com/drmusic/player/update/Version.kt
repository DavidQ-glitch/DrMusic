package com.drmusic.player.update

/** Versión semántica X.Y.Z (acepta prefijo "v" y sufijos como "-debug" o "-beta1"). */
data class Version(val major: Int, val minor: Int, val patch: Int) : Comparable<Version> {
    override fun compareTo(other: Version): Int =
        compareValuesBy(this, other, Version::major, Version::minor, Version::patch)

    override fun toString() = "$major.$minor.$patch"

    companion object {
        private val pattern = Regex("""^[vV]?(\d+)(?:\.(\d+))?(?:\.(\d+))?""")

        fun parse(text: String): Version? {
            val m = pattern.find(text.trim()) ?: return null
            return Version(
                m.groupValues[1].toInt(),
                m.groupValues[2].ifEmpty { "0" }.toInt(),
                m.groupValues[3].ifEmpty { "0" }.toInt(),
            )
        }

        /** true si [remoteTag] es más nueva que [installed]. */
        fun isNewer(remoteTag: String, installed: String): Boolean {
            val r = parse(remoteTag) ?: return false
            val i = parse(installed) ?: return true
            return r > i
        }
    }
}
