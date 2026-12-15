package com.deepsurvey.ai.automation

import android.content.ComponentName
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.deepsurvey.ai.BuildConfig
import com.deepsurvey.ai.IShellService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

object ShizukuController {

    @Volatile
    private var shellService: IShellService? = null

    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(BuildConfig.APPLICATION_ID, ShizukuShellUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("shell")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            shellService = IShellService.Stub.asInterface(service)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            shellService = null
        }
    }

    fun isShizukuAvailable(): Boolean {
        return try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }
    }

    fun hasPermission(): Boolean {
        return try {
            if (!isShizukuAvailable()) return false
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            false
        }
    }

    fun requestPermission(requestCode: Int = 1001) {
        if (isShizukuAvailable() && !hasPermission()) {
            Shizuku.requestPermission(requestCode)
        } else if (hasPermission()) {
            bindService()
        }
    }

    fun bindService() {
        if (!hasPermission()) return
        try {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
        } catch (_: Throwable) {
        }
    }

    suspend fun tap(x: Int, y: Int): Boolean = execShell("input tap $x $y")

    suspend fun swipe(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Int = 300): Boolean =
        execShell("input swipe $x1 $y1 $x2 $y2 $durationMs")

    suspend fun inputText(text: String): Boolean {
        val escaped = text.replace(" ", "%s").replace("\"", "\\\"")
        return execShell("input text \"$escaped\"")
    }

    suspend fun screencap(outputPath: String): Boolean =
        execShell("screencap -p $outputPath")

    private suspend fun execShell(command: String): Boolean = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext false
        if (shellService == null) {
            bindService()
            return@withContext false
        }
        return@withContext try {
            shellService?.exec(command) == 0
        } catch (_: Throwable) {
            shellService = null
            false
        }
    }
}
