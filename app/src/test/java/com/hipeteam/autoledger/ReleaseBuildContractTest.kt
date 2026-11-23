package com.hipeteam.autoledger

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ReleaseBuildContractTest {
    private fun appFile(relative: String): File =
        listOf(File(relative), File("app/$relative")).first { it.exists() }

    private fun repoFile(relative: String): File =
        listOf(File("../$relative"), File(relative)).first { it.exists() }

    @Test fun roomSchemasAreCommittedThroughCurrentVersion() {
        val currentVersion = 7
        for (version in 1..currentVersion) {
            val file = appFile("schemas/com.hipeteam.autoledger.data.db.AutoLedgerDatabase/$version.json")
            assertTrue("Missing Room schema $version", file.isFile && file.length() > 100)
            val content = file.readText(Charsets.UTF_8)
            assertTrue("Schema $version version mismatch", Regex("\"version\"\\s*:\\s*$version\\b").containsMatchIn(content))
            assertTrue("Schema $version missing identityHash", Regex("\"identityHash\"\\s*:\\s*\"[^\"]+\"").containsMatchIn(content))
        }
    }

    @Test fun r8KeepRulesProtectSqlCipherJniAndRoomEntities() {
        val rules = appFile("src/main/keepRules/rules.keep").readText(Charsets.UTF_8)
        assertTrue("Must keep SQLCipher JNI classes", rules.contains("-keep class net.zetetic.database.sqlcipher.**"))
        assertTrue("Must keep SQLCipher database callbacks", rules.contains("-keep class net.zetetic.database.**"))
        assertTrue("Must keep Room generated implementations", rules.contains("-keep class * extends androidx.room.RoomDatabase"))
    }

    @Test fun gitignoreProtectsLocalSigningDirectory() {
        val gitignore = repoFile(".gitignore").readText(Charsets.UTF_8)
        assertTrue(gitignore.lines().any { it.trim() == "/.android-local/" || it.trim() == ".android-local/" })
    }

    @Test fun docsReviewEvidenceContainsNoDuplicateKotlinSources() {
        val dir = listOf(File("../docs/review-evidence"), File("docs/review-evidence")).firstOrNull { it.exists() }
        val ktFiles = dir?.listFiles()?.filter { it.extension == "kt" }.orEmpty()
        assertTrue("Duplicate .kt probes found in docs/review-evidence: $ktFiles", ktFiles.isEmpty())
    }

    @Test fun ciWorkflowRunsLintAndManifestDocumentsLauncherQueriesJustification() {
        val workflow = repoFile(".github/workflows/deploy.yml").readText(Charsets.UTF_8)
        assertTrue("CI must run lintDebug", workflow.contains("lintDebug"))
        val manifest = appFile("src/main/AndroidManifest.xml").readText(Charsets.UTF_8)
        assertTrue("Manifest must document Play policy justification for LAUNCHER queries",
            manifest.contains("Play policy justification:"))
    }
}
