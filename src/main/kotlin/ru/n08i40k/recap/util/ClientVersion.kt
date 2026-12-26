package ru.n08i40k.recap.util

import org.telegram.messenger.ApplicationLoader

const val TESTED_CLIENT_VERSION = "13.1.1"

fun getClientVersionName(): String =
    with(ApplicationLoader.applicationContext) { packageManager.getPackageInfo(packageName, 0) }
        .versionName
        ?: "unknown"

fun isClientVersionTested(): Boolean =
    getClientVersionName().substringBefore('-') == TESTED_CLIENT_VERSION
