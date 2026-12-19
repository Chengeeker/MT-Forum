package dev.chengeeker.appinfo

import android.content.Context
import bbs.binmt.cc.BuildConfig

internal const val appName = "MT论坛"
internal val appVersion: String = BuildConfig.VERSION_NAME
internal val buildNumber: Long = BuildConfig.VERSION_CODE.toLong()
internal val releaseFeed = ReleaseFeed("MT-Forum")

internal fun Context.privacyText(): String = assets.open("app_info/privacy.txt")
    .bufferedReader().use { it.readText().replace("\r\n", "\n").trim() }
