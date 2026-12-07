package com.philips.tah6519companion

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class NowPlayingInfo(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val isPlaying: Boolean = false,
    val packageName: String = "",
    val artwork: Bitmap? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
)

class MediaNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        refreshNowPlaying()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (instance === this) instance = null
        _nowPlaying.value = NowPlayingInfo()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refreshNowPlaying()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshNowPlaying()
    }

    fun refreshNowPlaying() {
        try {
            val msm = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val component = ComponentName(this, MediaNotificationListener::class.java)
            val controllers = msm.getActiveSessions(component)
            val active = controllers.firstOrNull { ctrl ->
                val state = ctrl.playbackState?.state
                state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_PAUSED
            } ?: controllers.firstOrNull()

            if (active != null) {
                val meta = active.metadata
                val state = active.playbackState
                val art = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                    ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                val duration = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
                val position = state?.position ?: 0L
                _nowPlaying.value = NowPlayingInfo(
                    title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
                        ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                        ?: "",
                    artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                        ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
                        ?: "",
                    album = meta?.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: "",
                    isPlaying = state?.state == PlaybackState.STATE_PLAYING,
                    packageName = active.packageName ?: "",
                    artwork = art,
                    positionMs = position.coerceAtLeast(0L),
                    durationMs = duration.coerceAtLeast(0L)
                )
            } else {
                _nowPlaying.value = NowPlayingInfo()
            }
        } catch (_: Exception) {
            _nowPlaying.value = NowPlayingInfo()
        }
    }

    companion object {
        @Volatile
        private var instance: MediaNotificationListener? = null

        private val _nowPlaying = MutableStateFlow(NowPlayingInfo())
        val nowPlaying: StateFlow<NowPlayingInfo> = _nowPlaying

        fun isEnabled(context: Context): Boolean {
            val cn = ComponentName(context, MediaNotificationListener::class.java)
            val flat = android.provider.Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            return flat.split(":").any {
                ComponentName.unflattenFromString(it)?.flattenToString() == cn.flattenToString()
            }
        }

        fun openSettings(context: Context) {
            val intent = android.content.Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
            intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }

        fun refresh() {
            instance?.refreshNowPlaying()
        }
    }
}
