package com.yugentech.neev.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupTest {
    @get:Rule val folder = TemporaryFolder()

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArrayInputStream {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { out ->
            entries.forEach { (name, data) ->
                out.putNextEntry(ZipEntry(name))
                out.write(data)
                out.closeEntry()
            }
        }
        return ByteArrayInputStream(bytes.toByteArray())
    }

    private fun manifestBytes(version: Int = 2): ByteArray =
        ByteArrayOutputStream().also { manifest(version, 1_000L, 1).store(it, null) }.toByteArray()

    private fun refusal(block: () -> Unit): String {
        try {
            block()
        } catch (e: BackupRefused) {
            return e.message.orEmpty()
        }
        fail("Expected the backup to be refused")
        error("unreachable")
    }

    private val generous = BackupLimits(keepFreeBytes = 0)

    // Unpacking

    @Test
    fun unpacksEveryFileABackupHolds() {
        val into = folder.newFolder("staging")
        unpackBackup(
            zip(
                "neev-backup.properties" to manifestBytes(),
                "database/neev_database" to "db".toByteArray(),
                "photos/a1.jpg" to "jpeg".toByteArray()
            ),
            into, generous
        )
        assertEquals("db", File(into, "database/neev_database").readText())
        assertEquals("jpeg", File(into, "photos/a1.jpg").readText())
        assertTrue(File(into, "neev-backup.properties").isFile)
    }

    @Test
    fun refusesPathsThatLeaveTheStagingFolder() {
        listOf("../evil", "photos/../../evil", "database/../../evil", "/etc/evil", "photos/sub/a.jpg", "photos/..\\a.jpg").forEach { name ->
            val into = folder.newFolder()
            refusal { unpackBackup(zip(name to "x".toByteArray()), into, generous) }
            assertFalse("$name escaped", File(into.parentFile, "evil").exists())
        }
    }

    @Test
    fun refusesFilesABackupNeverHolds() {
        refusal { unpackBackup(zip("database/other.db" to "x".toByteArray()), folder.newFolder(), generous) }
        refusal { unpackBackup(zip("shared_prefs/settings.xml" to "x".toByteArray()), folder.newFolder(), generous) }
    }

    @Test
    fun refusesAFileOverItsLimitCountingWhatIsActuallyRead() {
        val limits = BackupLimits(maxPhotoBytes = 10, keepFreeBytes = 0)
        val reason = refusal { unpackBackup(zip("photos/a.jpg" to ByteArray(11)), folder.newFolder(), limits) }
        assertTrue(reason.contains("larger"))
    }

    @Test
    fun refusesABackupOverTheTotalLimit() {
        val limits = BackupLimits(maxTotalBytes = 15, keepFreeBytes = 0)
        refusal {
            unpackBackup(zip("photos/a.jpg" to ByteArray(10), "photos/b.jpg" to ByteArray(10)), folder.newFolder(), limits)
        }
    }

    @Test
    fun refusesTooManyFiles() {
        val limits = BackupLimits(maxEntries = 2, keepFreeBytes = 0)
        refusal {
            unpackBackup(
                zip("photos/a.jpg" to ByteArray(1), "photos/b.jpg" to ByteArray(1), "photos/c.jpg" to ByteArray(1)),
                folder.newFolder(), limits
            )
        }
    }

    @Test
    fun refusesAFileThatIsNotAZip() {
        refusal { unpackBackup(ByteArrayInputStream("just some text".toByteArray()), folder.newFolder(), generous) }
    }

    @Test
    fun photoNamesArePlainFileNames() {
        assertTrue(isPhotoEntry("photos/0b6c1f2e-9a1d.jpg"))
        listOf("photos/", "photos/.", "photos/..", "photos/a/b.jpg", "photos/a b.jpg", "photo/a.jpg", "photos/" + "a".repeat(129))
            .forEach { assertFalse(it, isPhotoEntry(it)) }
    }

    // What the backup says about itself

    @Test
    fun acceptsItsOwnManifestAndOlderVersions() {
        val loaded = Properties().apply { load(ByteArrayInputStream(manifestBytes(version = 1))) }
        val checked = checkManifest(loaded, appDatabaseVersion = 2)
        assertEquals(1, checked.databaseVersion)
        assertEquals(1_000L, checked.madeAt)
    }

    @Test
    fun refusesABackupFromANewerApp() {
        val loaded = Properties().apply { load(ByteArrayInputStream(manifestBytes(version = 3))) }
        assertTrue(refusal { checkManifest(loaded, appDatabaseVersion = 2) }.contains("newer version"))
    }

    @Test
    fun refusesAManifestFromAnotherApp() {
        val other = Properties().apply { setProperty("app", "other"); setProperty("format", "1"); setProperty("databaseVersion", "1") }
        refusal { checkManifest(other) }
        refusal { checkManifest(Properties()) }
    }

    // Swapping in

    private inner class Device {
        val root: File = folder.newFolder()
        val paths = RestorePaths(
            database = File(root, "databases/neev_database"),
            photos = File(root, "files/photos"),
            staging = File(root, "files/restore-staging"),
            old = File(root, "files/restore-old"),
            commit = File(root, "files/restore-commit")
        )

        fun put(file: File, text: String) = file.apply { parentFile?.mkdirs(); writeText(text) }

        init {
            put(paths.database, "old db")
            put(File(paths.database.path + "-wal"), "old wal")
            put(File(paths.database.path + "-shm"), "old shm")
            put(File(paths.photos, "old.jpg"), "old photo")
            put(File(paths.staging, "database/neev_database"), "new db")
            put(File(paths.staging, "photos/new.jpg"), "new photo")
        }

        fun commit() = put(paths.commit, "restore")
    }

    @Test
    fun doesNothingUnlessTheRestoreWasConfirmed() {
        val device = Device()
        assertEquals(RestoreOutcome.NONE, swapIn(device.paths))
        assertEquals("old db", device.paths.database.readText())
        assertEquals("old wal", File(device.paths.database.path + "-wal").readText())
        assertTrue(File(device.paths.photos, "old.jpg").exists())
        assertFalse("an unconfirmed backup is thrown away", device.paths.staging.exists())
    }

    @Test
    fun swapsInTheDatabaseAndPhotosAndDropsTheOldLog() {
        val device = Device()
        device.commit()
        assertEquals(RestoreOutcome.RESTORED, swapIn(device.paths))
        assertEquals("new db", device.paths.database.readText())
        assertFalse(File(device.paths.database.path + "-wal").exists())
        assertFalse(File(device.paths.database.path + "-shm").exists())
        assertEquals(listOf("new.jpg"), device.paths.photos.list()!!.toList())
        assertFalse(device.paths.commit.exists())
        assertFalse(device.paths.staging.exists())
        assertFalse(device.paths.old.exists())
    }

    @Test
    fun finishesASwapCutShortAfterTheOldDatabaseWasSetAside() {
        val device = Device()
        device.commit()
        // As if the app was killed right after moving the old database and its log aside.
        device.paths.old.mkdirs()
        listOf("", "-wal", "-shm").forEach { File(device.paths.database.path + it).renameTo(File(device.paths.oldDatabase.path + it)) }
        assertEquals(RestoreOutcome.RESTORED, swapIn(device.paths))
        assertEquals("new db", device.paths.database.readText())
        assertEquals(listOf("new.jpg"), device.paths.photos.list()!!.toList())
    }

    @Test
    fun finishesASwapCutShortBetweenDatabaseAndPhotos() {
        val device = Device()
        device.commit()
        device.paths.old.mkdirs()
        device.paths.database.renameTo(device.paths.oldDatabase)
        File(device.paths.staging, "database/neev_database").renameTo(device.paths.database)
        assertEquals(RestoreOutcome.RESTORED, swapIn(device.paths))
        assertEquals("new db", device.paths.database.readText())
        assertEquals(listOf("new.jpg"), device.paths.photos.list()!!.toList())
    }

    @Test
    fun runningAgainAfterItFinishedChangesNothing() {
        val device = Device()
        device.commit()
        swapIn(device.paths)
        assertEquals(RestoreOutcome.NONE, swapIn(device.paths))
        assertEquals("new db", device.paths.database.readText())
    }

    @Test
    fun putsTheOldDataBackWhenTheSwapFails() {
        val root = folder.newFolder()
        // The photos can't be moved in, because their folder's parent is a file.
        val blocker = File(root, "files").apply { writeText("not a folder") }
        val paths = RestorePaths(
            database = File(root, "databases/neev_database"),
            photos = File(blocker, "photos"),
            staging = File(root, "staging"),
            old = File(root, "old"),
            commit = File(root, "commit")
        )
        paths.database.parentFile!!.mkdirs()
        paths.database.writeText("old db")
        File(paths.database.path + "-wal").writeText("old wal")
        File(paths.staging, "database").mkdirs()
        paths.stagedDatabase.writeText("new db")
        File(paths.staging, "photos").mkdirs()
        File(paths.staging, "photos/new.jpg").writeText("new photo")
        paths.commit.writeText("restore")

        assertEquals(RestoreOutcome.FAILED, swapIn(paths))
        assertEquals("old db", paths.database.readText())
        assertEquals("old wal", File(paths.database.path + "-wal").readText())
        assertFalse("a failed restore isn't tried again", paths.commit.exists())
        assertFalse(paths.staging.exists())
    }
}
