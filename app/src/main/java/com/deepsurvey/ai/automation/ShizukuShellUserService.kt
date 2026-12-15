package com.deepsurvey.ai.automation

import android.util.Log
import com.deepsurvey.ai.IShellService
import kotlin.system.exitProcess

class ShizukuShellUserService : IShellService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun exec(command: String?): Int {
        if (command.isNullOrBlank()) return -1
        return try {
            val process = Runtime.getRuntime().exec(arrayOf("sh", "-c", command))
            process.waitFor()
        } catch (e: Throwable) {
            Log.e("ShizukuShellService", "Failed exec: $command", e)
            -1
        }
    }
}
