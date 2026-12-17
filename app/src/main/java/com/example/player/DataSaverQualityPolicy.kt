package com.example.player

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * Pure Data Saver streaming policy: caps auto quality to 720p when streaming over metered mobile data
 * if Data Saver is enabled.
 */
object DataSaverQualityPolicy {
    const val DATA_SAVER_MAX_HEIGHT = 720
    const val DATA_SAVER_MAX_HLS_BITRATE_BPS = 2_500_000L

    fun isMeteredNetwork(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        val isWifiOrEthernet = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        val isCellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        val notUnmetered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
        return cm.isActiveNetworkMetered || (isCellular && !isWifiOrEthernet && notUnmetered)
    }

    fun shouldApplyDataSaverCap(
        dataSaverEnabled: Boolean,
        isMeteredConnection: Boolean,
        isLocalOffline: Boolean,
    ): Boolean = dataSaverEnabled && isMeteredConnection && !isLocalOffline

    fun chooseDataSaverVideoTrack(
        tracks: List<UnifiedTrackInfo>,
        maxHeight: Int = DATA_SAVER_MAX_HEIGHT,
    ): UnifiedTrackInfo? {
        val realTracks = CinetraTrackSelector.filterSelectableVideoTracks(tracks)
            .filter { it.height > 0 }
        if (realTracks.isEmpty()) return null
        val withinCap = realTracks.filter { it.height <= maxHeight }
        return withinCap.maxByOrNull { it.height }
            ?: realTracks.minByOrNull { it.height }
    }
}
