package com.omgchess.app.assets

import kotlinx.serialization.Serializable

@Serializable
data class GithubRelease(
    val tag_name: String,
    val name: String = "",
    val prerelease: Boolean = false,
    val published_at: String = "",
    val assets: List<GithubAsset> = emptyList()
)

@Serializable
data class GithubAsset(
    val name: String,
    val size: Long = 0L,
    val browser_download_url: String
)
