package com.yugentech.neev.data

import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

// Backup and restore of everything Neev keeps: the database and the site photos, in one zip file.
//
// A backup holds:
//   neev-backup.properties   what it is: app, format, database version, when it was made
//   database/neev_database   a consistent copy of the database, as a single file
//   photos/<name>.jpg        every site photo
//
// Restoring happens in two steps, so live data is never half replaced:
//   1. stageRestore unpacks and checks the backup in a private folder. Nothing live is touched.
//   2. After the user confirms, scheduleRestore marks it ready, and the app restarts. At the next
//      start, applyStagedRestore swaps it in before the database is opened. Every step of the swap
//      can be repeated, so if the app is killed halfway the next start finishes it; if a step
//      fails, the old data is moved back.

/** The database's file name. Use it in Room.databaseBuilder, so backups find the same file. */
const val NEEV_DATABASE_NAME = "neev_database"

/** Must equal AppDatabase's version. Use it in @Database(version = ...), so the two can't drift apart. */
const val NEEV_DATABASE_VERSION = 3

/** Where PhotoStore keeps photos, inside filesDir. */
private const val PHOTOS_DIR = "photos"

private const val FORMAT = 1
private const val APP = "neev"
private const val MANIFEST = "neev-backup.properties"
private const val DATABASE_ENTRY = "database/$NEEV_DATABASE_NAME"
private const val PHOTOS_PREFIX = "$PHOTOS_DIR/"
private const val STAGING_DIR = "restore-staging"
private const val OLD_DIR = "restore-old"
private const val COMMIT_MARKER = "restore-commit"
private val DATABASE_SIDE_FILES = listOf("-wal", "-shm", "-journal")
private val photoName = Regex("[A-Za-z0-9._-]{1,128}")

sealed interface RestoreResult {
    /** Checked and ready to restore once the user confirms. [madeAt] is when the backup was made, in epoch millis. */
    data class Ready(val projects: Int, val photos: Int, val madeAt: Long) : RestoreResult

    /** Not restorable; [reason] is a sentence to show the user. Live data is untouched. */
    data class Refused(val reason: String) : RestoreResult
}

enum class RestoreOutcome {
    /** No restore was waiting. */
    NONE,

    /** The backup is now the live data. */
    RESTORED,

    /** The swap failed and the old data was put back. */
    FAILED
}

/** Limits on what a backup may hold, against damaged or hostile files. */
internal class BackupLimits(
    val maxEntries: Int = 100_000,
    val maxManifestBytes: Long = 64L * 1024,
    val maxDatabaseBytes: Long = 512L * 1024 * 1024,
    val maxPhotoBytes: Long = 32L * 1024 * 1024,
    val maxTotalBytes: Long = 16L * 1024 * 1024 * 1024,
    /** Unpacking stops before the phone has less than this free. */
    val keepFreeBytes: Long = 64L * 1024 * 1024
)

/** A backup that can't be restored. The message is meant for the user. */
internal class BackupRefused(message: String) : IOException(message)

internal class BackupManifest(val format: Int, val databaseVersion: Int, val madeAt: Long, val photos: Int)

// Writing

/**
 * Writes a backup of the database and every site photo to [to], a file the user picked with the
 * system file picker (ACTION_CREATE_DOCUMENT, type "application/zip"). The database is copied while
 * holding its write lock, so no change can land halfway through, and changes still in the
 * write-ahead log are included. Throws IOException if the backup can't be written.
 */
suspend fun writeBackup(context: Context, db: AppDatabase, to: Uri): Unit = withContext(Dispatchers.IO) {
    val work = File(context.cacheDir, "backup-${System.nanoTime()}").apply { mkdirs() }
    try {
        val snapshot = File(work, NEEV_DATABASE_NAME)
        val version = snapshotDatabase(context, db, snapshot)
        val photos = File(context.filesDir, PHOTOS_DIR).listFiles { file -> file.isFile }?.sortedBy { it.name }.orEmpty()

        // Built in full first, so the chosen file only ever receives a finished backup.
        val zip = File(work, "backup.zip")
        ZipOutputStream(BufferedOutputStream(FileOutputStream(zip))).use { out ->
            out.putNextEntry(ZipEntry(MANIFEST))
            manifest(version, System.currentTimeMillis(), photos.size).store(out, "Neev backup")
            out.closeEntry()
            out.addFile(DATABASE_ENTRY, snapshot)
            photos.forEach { out.addFile(PHOTOS_PREFIX + it.name, it) }
        }
        openForWriting(context, to).use { target -> zip.inputStream().use { it.copyTo(target) } }
    } catch (e: SecurityException) {
        throw IOException("Neev isn't allowed to write to that file.", e)
    } finally {
        work.deleteRecursively()
    }
}

/** Copies the live database to [target] as one self-contained file. Returns its schema version. */
private fun snapshotDatabase(context: Context, db: AppDatabase, target: File): Int {
    val live = context.getDatabasePath(NEEV_DATABASE_NAME)
    val sqlite = db.openHelper.writableDatabase
    val version = sqlite.version
    // Move what it can out of the log first, so less has to be copied.
    sqlite.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
    // An exclusive transaction holds the write lock: other writes wait until both files are copied.
    // Nothing is changed in it, so ending it without success simply releases the lock.
    sqlite.beginTransaction()
    try {
        live.copyTo(target, overwrite = true)
        val log = File(live.path + "-wal")
        if (log.isFile && log.length() > 0) log.copyTo(File(target.path + "-wal"), overwrite = true)
    } finally {
        sqlite.endTransaction()
    }
    // Opening the copy replays its log into it; leaving write-ahead mode folds the log in for good.
    SQLiteDatabase.openDatabase(target.path, null, SQLiteDatabase.OPEN_READWRITE).use { copy ->
        copy.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
        copy.rawQuery("PRAGMA journal_mode=DELETE", null).use { it.moveToFirst() }
    }
    DATABASE_SIDE_FILES.forEach { File(target.path + it).delete() }
    return version
}

private fun ZipOutputStream.addFile(name: String, file: File) {
    putNextEntry(ZipEntry(name))
    file.inputStream().use { it.copyTo(this) }
    closeEntry()
}

/** Truncates the file if the provider allows it; some (such as cloud drives) only take "w". */
private fun openForWriting(context: Context, uri: Uri): OutputStream {
    val resolver = context.contentResolver
    val stream = try {
        resolver.openOutputStream(uri, "wt")
    } catch (_: FileNotFoundException) {
        resolver.openOutputStream(uri, "w")
    } catch (_: IllegalArgumentException) {
        resolver.openOutputStream(uri, "w")
    }
    return stream ?: throw IOException("Can't open the chosen file.")
}

internal fun manifest(databaseVersion: Int, madeAt: Long, photos: Int) = Properties().apply {
    setProperty("app", APP)
    setProperty("format", FORMAT.toString())
    setProperty("databaseVersion", databaseVersion.toString())
    setProperty("madeAt", madeAt.toString())
    setProperty("photos", photos.toString())
}

// Checking

/**
 * Unpacks the backup at [from] into a private staging folder and checks it fully: that it is a Neev
 * backup, that every file is where a backup puts it and within the size limits, that its database
 * opens and passes SQLite's integrity check, and that it isn't from a newer version of the app.
 * Live data is not touched. A refused backup leaves nothing behind.
 */
suspend fun stageRestore(context: Context, from: Uri): RestoreResult = withContext(Dispatchers.IO) {
    val staging = File(context.filesDir, STAGING_DIR)
    File(context.filesDir, COMMIT_MARKER).delete()
    staging.deleteRecursively()
    try {
        staging.mkdirs()
        val input = context.contentResolver.openInputStream(from) ?: throw BackupRefused("Can't open that file.")
        input.use { unpackBackup(it, staging, BackupLimits()) }
        val manifest = checkManifest(readManifest(File(staging, MANIFEST)))
        val database = File(staging, DATABASE_ENTRY)
        if (!database.isFile) throw BackupRefused("This backup has no database in it.")
        val photos = File(staging, PHOTOS_DIR).apply { mkdirs() }
        val projects = checkDatabase(database, photos)
        RestoreResult.Ready(projects, photos.listFiles()?.size ?: 0, manifest.madeAt)
    } catch (e: BackupRefused) {
        staging.deleteRecursively()
        RestoreResult.Refused(e.message.orEmpty())
    } catch (e: android.database.SQLException) {
        staging.deleteRecursively()
        RestoreResult.Refused("The database in this backup is damaged.")
    } catch (e: SecurityException) {
        staging.deleteRecursively()
        RestoreResult.Refused("Neev isn't allowed to read that file.")
    } catch (e: IOException) {
        staging.deleteRecursively()
        RestoreResult.Refused("Couldn't read the backup. It may be damaged or not a Neev backup.")
    }
}

/**
 * Unzips [input] into [into], accepting only the files a Neev backup holds, each at a safe path inside
 * [into] and within [limits]. Sizes are counted while reading, so a file can't claim to be smaller
 * than it is. Throws [BackupRefused] with a reason for the user.
 */
internal fun unpackBackup(input: InputStream, into: File, limits: BackupLimits) {
    val root = into.canonicalFile
    var entries = 0
    var total = 0L
    val buffer = ByteArray(64 * 1024)
    val zip = ZipInputStream(BufferedInputStream(input))
    while (true) {
        val entry = zip.nextEntry ?: break
        if (++entries > limits.maxEntries) throw BackupRefused("This backup holds more files than Neev allows.")
        val name = entry.name
        if (entry.isDirectory) {
            if (name.trimEnd('/') != PHOTOS_DIR && name.trimEnd('/') != "database") throw notABackup()
            continue
        }
        val limit = when {
            name == MANIFEST -> limits.maxManifestBytes
            name == DATABASE_ENTRY -> limits.maxDatabaseBytes
            isPhotoEntry(name) -> limits.maxPhotoBytes
            else -> throw notABackup()
        }
        val target = File(root, name).canonicalFile
        if (!target.path.startsWith(root.path + File.separator)) throw notABackup()
        if (target.exists()) throw BackupRefused("This backup holds the same file twice, so it may be damaged.")
        target.parentFile?.mkdirs()
        var size = 0L
        target.outputStream().use { out ->
            while (true) {
                val read = zip.read(buffer)
                if (read < 0) break
                size += read
                total += read
                if (size > limit) throw BackupRefused("A file in this backup is larger than Neev allows.")
                if (total > limits.maxTotalBytes) throw BackupRefused("This backup is larger than Neev allows.")
                out.write(buffer, 0, read)
            }
        }
        if (root.usableSpace < limits.keepFreeBytes) {
            throw BackupRefused("There isn't enough free space on the phone to restore this backup.")
        }
    }
    if (entries == 0) throw BackupRefused("This file is empty or isn't a backup.")
}

/** "photos/<name>": one plain file name, no folders. */
internal fun isPhotoEntry(name: String): Boolean {
    if (!name.startsWith(PHOTOS_PREFIX)) return false
    val file = name.removePrefix(PHOTOS_PREFIX)
    return photoName.matches(file) && file != "." && file != ".."
}

private fun notABackup() = BackupRefused("This isn't a Neev backup, or it has been changed.")

internal fun readManifest(file: File): Properties {
    if (!file.isFile) throw notABackup()
    return Properties().apply { file.reader(Charsets.UTF_8).use { load(it) } }
}

/** Checks what the backup says about itself against this version of the app. */
internal fun checkManifest(properties: Properties, appDatabaseVersion: Int = NEEV_DATABASE_VERSION): BackupManifest {
    if (properties.getProperty("app") != APP) throw notABackup()
    val format = properties.getProperty("format")?.toIntOrNull() ?: throw notABackup()
    val version = properties.getProperty("databaseVersion")?.toIntOrNull() ?: throw notABackup()
    if (format > FORMAT || version > appDatabaseVersion) {
        throw BackupRefused("This backup was made by a newer version of Neev. Update the app, then restore it.")
    }
    if (format < 1 || version < 1) throw notABackup()
    return BackupManifest(
        format = format,
        databaseVersion = version,
        madeAt = properties.getProperty("madeAt")?.toLongOrNull() ?: 0L,
        photos = properties.getProperty("photos")?.toIntOrNull() ?: 0
    )
}

/** Opens the staged database and checks it. Returns how many projects it holds. */
private fun checkDatabase(file: File, photos: File): Int =
    SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
        val integrity = db.rawQuery("PRAGMA integrity_check", null).use { if (it.moveToFirst()) it.getString(0) else null }
        if (integrity != "ok") throw BackupRefused("The database in this backup is damaged.")
        val foreignKeysBroken = db.rawQuery("PRAGMA foreign_key_check", null).use { it.count > 0 }
        if (foreignKeysBroken) throw BackupRefused("The database in this backup is damaged.")
        if (db.version > NEEV_DATABASE_VERSION) {
            throw BackupRefused("This backup was made by a newer version of Neev. Update the app, then restore it.")
        }
        val tables = db.rawQuery("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { cursor ->
            buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }
        if ("projects" !in tables || "room_master_table" !in tables || db.version < 1) throw notABackup()
        if ("photos" in tables) {
            db.rawQuery("SELECT fileName FROM photos", null).use { cursor ->
                while (cursor.moveToNext()) {
                    // A name from the database becomes a file path later, so it must be a plain name.
                    if (!photoName.matches(cursor.getString(0))) throw notABackup()
                }
            }
        }
        db.rawQuery("SELECT COUNT(*) FROM projects", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
    }

// Swapping in

/**
 * Marks the staged backup to be restored at the next start. Call it after the user confirms, then
 * restart the app (see [restartApp]). Returns false if nothing is staged.
 */
fun scheduleRestore(context: Context): Boolean {
    if (!File(context.filesDir, "$STAGING_DIR/$DATABASE_ENTRY").isFile) return false
    // The swap reads anything in this folder as the user's data already set aside, so it must start empty.
    val old = File(context.filesDir, OLD_DIR)
    if (!old.deleteRecursively() && old.exists()) return false
    FileOutputStream(File(context.filesDir, COMMIT_MARKER)).use { out ->
        out.write("restore".toByteArray())
        out.fd.sync()
    }
    return true
}

/** Throws away a staged backup the user decided not to restore. */
fun discardStagedRestore(context: Context) {
    File(context.filesDir, COMMIT_MARKER).delete()
    File(context.filesDir, STAGING_DIR).deleteRecursively()
}

/** Closes the app and opens it again, so a scheduled restore is applied. */
fun restartApp(context: Context) {
    val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
    context.startActivity(Intent.makeRestartActivityTask(launch.component))
    Runtime.getRuntime().exit(0)
}

/**
 * Call at app start, before anything opens the database (first thing in Application.onCreate).
 * Swaps a scheduled restore in: the staged database replaces the live one (its -wal and -shm files
 * go with the old one), and the staged photos replace the live photos.
 */
fun applyStagedRestore(context: Context): RestoreOutcome = swapIn(
    RestorePaths(
        database = context.getDatabasePath(NEEV_DATABASE_NAME),
        photos = File(context.filesDir, PHOTOS_DIR),
        staging = File(context.filesDir, STAGING_DIR),
        old = File(context.filesDir, OLD_DIR),
        commit = File(context.filesDir, COMMIT_MARKER)
    )
)

internal class RestorePaths(val database: File, val photos: File, val staging: File, val old: File, val commit: File) {
    val stagedDatabase get() = File(staging, DATABASE_ENTRY)
    val stagedPhotos get() = File(staging, PHOTOS_DIR)
    val oldDatabase get() = File(old, database.name)
    val oldPhotos get() = File(old, PHOTOS_DIR)
    fun liveSide(suffix: String) = File(database.path + suffix)
    fun oldSide(suffix: String) = File(oldDatabase.path + suffix)
}

/**
 * Moves the old data into [RestorePaths.old] and the staged data into place, one rename at a time.
 * Each step checks what is already done, so running it again after the app was killed finishes the
 * job. Removing the commit marker is the point after which the restore counts as done.
 */
internal fun swapIn(paths: RestorePaths): RestoreOutcome {
    if (!paths.commit.exists()) {
        // Staged but never confirmed, or a finished swap whose tidying up was cut short.
        paths.staging.deleteRecursively()
        paths.old.deleteRecursively()
        return RestoreOutcome.NONE
    }
    try {
        paths.old.mkdirs()
        if (paths.stagedDatabase.exists()) {
            // The live log and shared memory belong to the old database and must go with it.
            DATABASE_SIDE_FILES.forEach { suffix -> moveAside(paths.liveSide(suffix), paths.oldSide(suffix)) }
            moveAside(paths.database, paths.oldDatabase)
            paths.database.parentFile?.mkdirs()
            move(paths.stagedDatabase, paths.database)
        }
        if (paths.stagedPhotos.exists()) {
            moveAside(paths.photos, paths.oldPhotos)
            move(paths.stagedPhotos, paths.photos)
        }
        if (!paths.commit.delete() && paths.commit.exists()) throw IOException("Can't finish the restore")
    } catch (e: IOException) {
        if (rollBack(paths)) {
            paths.commit.delete()
            paths.staging.deleteRecursively()
            paths.old.deleteRecursively()
        }
        // If even putting things back failed, everything is left as it is and the next start tries again.
        return RestoreOutcome.FAILED
    }
    paths.staging.deleteRecursively()
    paths.old.deleteRecursively()
    return RestoreOutcome.RESTORED
}

/** Moves a live file into the old folder, unless an earlier, interrupted run already did. */
private fun moveAside(live: File, old: File) {
    if (!live.exists()) return
    if (old.exists()) {
        // Already saved by an earlier run; what is live now isn't the user's data.
        if (!live.deleteRecursively()) throw IOException("Can't remove ${live.name}")
    } else {
        move(live, old)
    }
}

private fun move(from: File, to: File) {
    if (!from.renameTo(to)) throw IOException("Can't move ${from.name}")
}

/** Puts the old data back where it was. Returns whether all of it is back. */
private fun rollBack(paths: RestorePaths): Boolean = try {
    if (paths.oldDatabase.exists()) {
        // Whatever is live now came from the backup.
        (DATABASE_SIDE_FILES.map(paths::liveSide) + paths.database).forEach { it.delete() }
        move(paths.oldDatabase, paths.database)
    }
    // The log can be set aside before the database is, so it is put back on its own.
    DATABASE_SIDE_FILES.forEach { suffix ->
        if (paths.oldSide(suffix).exists()) {
            paths.liveSide(suffix).delete()
            move(paths.oldSide(suffix), paths.liveSide(suffix))
        }
    }
    if (paths.oldPhotos.exists()) {
        paths.photos.deleteRecursively()
        move(paths.oldPhotos, paths.photos)
    }
    true
} catch (_: IOException) {
    false
}
