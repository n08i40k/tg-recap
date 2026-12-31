package ru.n08i40k.recap.util

import org.telegram.messenger.ApplicationLoader

private const val OLDEST_CLIENT_VERSION = "12.1.1"
private const val NEWEST_CLIENT_VERSION = "13.5.0"

const val SUPPORTED_CLIENT_VERSIONS = "$OLDEST_CLIENT_VERSION–$NEWEST_CLIENT_VERSION"

fun getClientVersionName(): String =
    with(ApplicationLoader.applicationContext) { packageManager.getPackageInfo(packageName, 0) }
        .versionName
        ?: "unknown"

fun isClientVersionSupported(): Boolean =
    weightOf(getClientVersionName()) in weightOf(OLDEST_CLIENT_VERSION)..weightOf(NEWEST_CLIENT_VERSION)

private fun weightOf(version: String): Int =
    version.substringBefore('-')
        .split('.')
        .map { it.toIntOrNull() ?: 0 }
        .let { parts -> (0..2).fold(0) { weight, index -> weight * 1000 + parts.getOrElse(index) { 0 } } }
