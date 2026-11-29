package com.pedro.heartratewatch.mobile

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Process
import android.os.SystemClock
import java.io.File

/**
 * The second half of a restore (see [Backup.restore]). It runs in a process of its own (see the
 * manifest): it ends the app's process, puts the restored files in place while nothing is left that
 * could write the old data over them, opens Home in a fresh process, and ends its own.
 */
class RestartActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val oldPid = intent.getIntExtra(EXTRA_OLD_PID, 0)
        if (oldPid > 0) endProcess(oldPid)
        Backup.applyStaged(applicationContext)
        startActivity(Intent(this, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        finish()
        Process.killProcess(Process.myPid())
    }

    /** Kills the process and waits (briefly) until it has gone. */
    private fun endProcess(pid: Int) {
        Process.killProcess(pid)
        val deadline = SystemClock.elapsedRealtime() + EXIT_TIMEOUT_MS
        while (File("/proc/$pid").exists() && SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(10)
    }

    companion object {
        const val EXTRA_OLD_PID = "old_pid"
        private const val EXIT_TIMEOUT_MS = 2_000L
    }
}
