package com.example.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.FileProvider
import java.io.File

enum class SocialPlatform(
    val displayName: String,
    val packages: List<String>
) {
    WHATSAPP("WhatsApp", listOf("com.whatsapp", "com.whatsapp.w4b")),
    TIKTOK("TikTok", listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill")),
    DISCORD("Discord", listOf("com.discord")),
    FACEBOOK("Facebook", listOf("com.facebook.katana", "com.facebook.orca")),
    SYSTEM("Share Sheet", emptyList())
}

object SocialShareHelper {

    fun isPlatformInstalled(context: Context, platform: SocialPlatform): Boolean {
        if (platform.packages.isEmpty()) return true
        val pm = context.packageManager
        return platform.packages.any { pkg ->
            runCatching {
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                true
            }.getOrElse {
                @Suppress("DEPRECATION")
                runCatching { pm.getPackageInfo(pkg, 0); true }.getOrDefault(false)
            }
        }
    }

    fun shareRecording(
        context: Context,
        recording: RecordingItem,
        platform: SocialPlatform = SocialPlatform.SYSTEM
    ): Boolean {
        val file = File(recording.filePath)
        if (!file.exists()) return false

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )

        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = "audio/wav"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, recording.title)
            putExtra(Intent.EXTRA_TEXT, "Voice clip (${recording.presetName}) recorded with VoxLive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        val targetPkg = platform.packages.firstOrNull { pkg ->
            runCatching {
                context.packageManager.getPackageInfo(pkg, 0)
                true
            }.getOrDefault(false)
        }

        return try {
            if (targetPkg != null) {
                baseIntent.setPackage(targetPkg)
                context.startActivity(baseIntent)
            } else {
                val chooser = Intent.createChooser(baseIntent, "Share ${recording.title}").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
            }
            true
        } catch (_: Exception) {
            runCatching {
                baseIntent.setPackage(null)
                val chooser = Intent.createChooser(baseIntent, "Share ${recording.title}").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(chooser)
                true
            }.getOrDefault(false)
        }
    }
}
