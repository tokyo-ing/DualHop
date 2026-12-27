package com.comssincy.app.data

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class UpdateTest {
    private val digest = "sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
    private val release = """{"tag_name":"v1.10.0","draft":false,"prerelease":false,
        "assets":[{"id":7,"name":"DualHop-v1.10.0-arm64-debug.apk","size":3,"digest":"$digest"}]}"""

    @Test fun onlyNewStableMatchingAssets() {
        assertEquals("1.10.0", GitHubUpdates.parse(release, "1.9.9")?.version)
        assertEquals("1.10.0", GitHubUpdates.parse(release.replace("-debug.apk", "-release.apk"), "1.9.9")?.version)
        assertNull(GitHubUpdates.parse(release, "1.10.0"))
        assertNull(GitHubUpdates.parse(release, "2.0.0"))
        assertThrows(IllegalStateException::class.java) { GitHubUpdates.parse(release.replace("arm64", "x86"), "1.0.0") }
        for (invalid in listOf(release.replace("false", "true"),
            release.replace(digest, ""), release.replace(":3,", ":0,"))) {
            assertThrows(IllegalArgumentException::class.java) { GitHubUpdates.parse(invalid, "1.0.0") }
        }
    }

    @Test fun rejectTruncatedAndModifiedFiles() {
        val file = File.createTempFile("update", ".apk")
        try {
            val asset = GitHubUpdates.parse(release, "1.0.0")!!.asset
            file.writeText("abc")
            GitHubUpdates.verifyDigest(file, asset)
            for (bad in listOf("ab", "abd")) {
                file.writeText(bad)
                assertThrows(IllegalStateException::class.java) { GitHubUpdates.verifyDigest(file, asset) }
            }
        } finally {
            file.delete()
        }
    }

    @Test fun preserveValidLegacyProfiles() {
        val record = """{"id":"a","name":"A","protocol":"trojan","server":"example.org","port":443,"singBoxOutboundJson":"secret"}"""
        assertFalse(SettingsStore.decodeProfiles(null).damaged)
        assertFalse(SettingsStore.decodeProfiles("[$record]").damaged)
        assertTrue(SettingsStore.decodeProfiles("[").damaged)
        val result = SettingsStore.decodeProfiles("[{},$record,null,$record]")
        assertTrue(result.damaged)
        assertEquals("secret", result.profiles.single().singBoxOutboundJson)
    }
}
