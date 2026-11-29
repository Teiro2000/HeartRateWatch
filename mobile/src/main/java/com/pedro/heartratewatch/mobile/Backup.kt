package com.pedro.heartratewatch.mobile

import android.content.Context
import android.content.Intent
import android.os.Process
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * One file with everything the app keeps on this phone: the saved data of every part of it (cardio
 * history, workouts, templates and exercises, settings, personal bests, level progress) and the saved
 * routes. It's a zip of the app's own data files, so a restore brings back exactly what was saved.
 * Anything else in an older backup (such as food photos) is ignored.
 *
 * Not included: the alert volume (kept in a plain settings file, not the data files).
 */
object Backup {

    private const val FORMAT = 1
    private const val META = "meta.json"
    private const val STAGING = "restore_staged"
    private val ALLOWED = Regex("^(datastore/[A-Za-z0-9_.-]+\\.preferences_pb|routes/[0-9]+\\.bin)$")

    private fun dataFiles(context: Context): List<Pair<String, File>> {
        val datastore = File(context.filesDir, "datastore").listFiles { f -> f.name.endsWith(".preferences_pb") }.orEmpty()
        val routes = File(context.filesDir, "routes").listFiles { f -> f.name.endsWith(".bin") }.orEmpty()
        return datastore.map { "datastore/${it.name}" to it } + routes.map { "routes/${it.name}" to it }
    }

    /** Writes the backup; returns how many data files went in. */
    fun write(context: Context, out: OutputStream): Int {
        val files = dataFiles(context)
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(META))
            zip.write(
                JSONObject().put("app", "PulseGuard").put("format", FORMAT)
                    .put("createdAt", System.currentTimeMillis()).toString().toByteArray()
            )
            zip.closeEntry()
            files.forEach { (name, file) ->
                zip.putNextEntry(ZipEntry(name))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return files.size
    }

    /**
     * Reads a backup and, if it is a valid one, replaces this phone's data with it. Returns false
     * (changing nothing) for a file that isn't a PulseGuard backup. On success the app restarts, because
     * the screens hold the old data in memory: the files are only set aside here, and [RestartActivity]
     * puts them in place once this process is gone (see [applyStaged]).
     */
    fun restore(context: Context, input: InputStream): Boolean {
        val entries = LinkedHashMap<String, ByteArray>()
        var valid = false
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val bytes = zip.readBytes()
                if (entry.name == META) {
                    val meta = runCatching { JSONObject(String(bytes)) }.getOrNull()
                    valid = meta?.optString("app") == "PulseGuard" && meta.optInt("format") == FORMAT
                } else if (ALLOWED.matches(entry.name)) {
                    entries[entry.name] = bytes
                }
            }
        }
        if (!valid) return false

        val staging = File(context.filesDir, STAGING)
        staging.deleteRecursively()
        staging.mkdirs()
        entries.forEach { (name, bytes) ->
            File(staging, name).apply { parentFile?.mkdirs() }.writeBytes(bytes)
        }

        restartApp(context)
        return true
    }

    /**
     * Replaces this phone's data with the files [restore] set aside; does nothing if there are none.
     * Only call it while the app's main process is dead: its DataStores keep the old data in memory and
     * would write it back over the restored files.
     */
    fun applyStaged(context: Context) {
        val staging = File(context.filesDir, STAGING)
        if (!staging.isDirectory) return
        // Only the data this app owns is replaced: everything old goes, then the backup's files are written.
        dataFiles(context).forEach { (_, file) -> file.delete() }
        File(context.filesDir, "datastore").mkdirs()
        File(context.filesDir, "routes").mkdirs()
        staging.walkTopDown().filter { it.isFile }.forEach { file ->
            file.copyTo(File(context.filesDir, file.relativeTo(staging).path), overwrite = true)
        }
        staging.deleteRecursively()
    }

    /** Hands over to [RestartActivity], which ends this process and reopens the app in a new one. */
    private fun restartApp(context: Context) {
        val app = context.applicationContext
        app.startActivity(
            Intent(app, RestartActivity::class.java)
                .putExtra(RestartActivity.EXTRA_OLD_PID, Process.myPid())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
    }
}
