package com.terust.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.Toast
import java.io.File
import java.io.IOException

class MainActivity : Activity() {
    private lateinit var terminal: TerminalView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestStorage()
        writeShellConfig()
        terminal = TerminalView(this, filesDir.absolutePath) {
            stopService(Intent(this, KeepAliveService::class.java))
            finishAndRemoveTask()
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(terminal, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(KeyBar(context, terminal))
        }
        setContentView(root)
        terminal.requestFocus()
        startForegroundService(Intent(this, KeepAliveService::class.java))
    }

    private fun requestStorage() {
        val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
        if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(permission), 1)
        }
    }

    private fun writeShellConfig() {
        try {
            val abi = Build.SUPPORTED_ABIS.first()
            val lib = File(filesDir, "lib").apply { mkdirs() }
            for (name in listOf("libtalloc.so.2", "libandroid-shmem.so")) {
                copyAsset("$abi/$name", File(lib, name))
            }
            if (!File(filesDir, "rootfs").isDirectory) {
                copyAsset("$abi/rootfs.bin", File(filesDir, "rootfs.bin"))
            }
            copyAsset("linux.sh", File(filesDir, "linux.sh"))
            copyAsset("pkg", File(filesDir, "pkg"))
            copyAsset("termux.sh", File(filesDir, "termux.sh"))
            if (!File(filesDir, "termux/usr").isDirectory) {
                copyAsset("$abi/termux.bin", File(filesDir, "termux.bin"))
            }
            File(filesDir, ".mkshrc").writeText(
                "PS1='\${PWD##*/} \$ '\nNATIVE='${applicationInfo.nativeLibraryDir}'\n. \"\$HOME/linux.sh\"\n",
            )
        } catch (e: IOException) {
            Toast.makeText(this, e.message, Toast.LENGTH_LONG).show()
        }
    }

    private fun copyAsset(name: String, target: File) {
        val temp = File(target.path + ".tmp")
        assets.open(name).use { input -> temp.outputStream().use { input.copyTo(it) } }
        if (!temp.renameTo(target)) throw IOException(target.name)
    }

    override fun onDestroy() {
        terminal.close()
        super.onDestroy()
    }
}
