package com.xworldhub.launcher.data

/**
 * An entry from Mojang's version_manifest_v2.json.
 *
 * The download URL points to the version-specific JSON metadata;
 * it is not the client JAR itself.
 */
data class MinecraftVersion(
    val id: String,
    val type: String,
    val url: String,
    val time: String,
    val releaseTime: String
) {
    val isRelease: Boolean get() = type == "release"
    val isSnapshot: Boolean get() = type == "snapshot"
    val isOldBeta: Boolean get() = type == "old_beta"
    val isOldAlpha: Boolean get() = type == "old_alpha"
}
