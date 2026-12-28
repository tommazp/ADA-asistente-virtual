package app.ada.movil

import android.content.Context
import android.graphics.drawable.Drawable

/** De qué app sale lo que suena. Los dibujos son los de cada marca, en un solo color; de las que no están acá se usa el ícono de la propia app. */
class Origin(val name: String, val logo: Int = 0, val icon: Drawable? = null) {
    companion object {
        private val ALL = mapOf(
            Phone.YOUTUBE to ("YouTube" to R.drawable.src_youtube), Phone.MUSIC to ("YouTube Music" to R.drawable.src_youtubemusic), Phone.SPOTIFY to ("Spotify" to R.drawable.src_spotify),
            "com.whatsapp" to ("WhatsApp" to R.drawable.src_whatsapp), "com.whatsapp.w4b" to ("WhatsApp Business" to R.drawable.src_whatsapp),
            "org.telegram.messenger" to ("Telegram" to R.drawable.src_telegram), "org.telegram.messenger.web" to ("Telegram" to R.drawable.src_telegram),
            "com.instagram.android" to ("Instagram" to R.drawable.src_instagram), "com.facebook.katana" to ("Facebook" to R.drawable.src_facebook), "com.facebook.orca" to ("Messenger" to R.drawable.src_messenger),
            "com.zhiliaoapp.musically" to ("TikTok" to R.drawable.src_tiktok), "com.ss.android.ugc.trill" to ("TikTok" to R.drawable.src_tiktok), "com.twitter.android" to ("X" to R.drawable.src_x), "com.snapchat.android" to ("Snapchat" to R.drawable.src_snapchat), "com.reddit.frontpage" to ("Reddit" to R.drawable.src_reddit),
            "com.soundcloud.android" to ("SoundCloud" to R.drawable.src_soundcloud), "deezer.android.app" to ("Deezer" to R.drawable.src_deezer), "com.aspiro.tidal" to ("TIDAL" to R.drawable.src_tidal), "com.apple.android.music" to ("Apple Music" to R.drawable.src_applemusic), "com.sec.android.app.music" to ("Samsung Music" to R.drawable.src_samsung), "com.pandora.android" to ("Pandora" to R.drawable.src_pandora), "com.bandcamp.android" to ("Bandcamp" to R.drawable.src_bandcamp), "com.shazam.android" to ("Shazam" to R.drawable.src_shazam),
            "com.audible.application" to ("Audible" to R.drawable.src_audible), "au.com.shiftyjelly.pocketcasts" to ("Pocket Casts" to R.drawable.src_pocketcasts),
            "com.netflix.mediaclient" to ("Netflix" to R.drawable.src_netflix), "com.wbd.stream" to ("HBO Max" to R.drawable.src_hbomax), "com.crunchyroll.crunchyroid" to ("Crunchyroll" to R.drawable.src_crunchyroll), "tv.twitch.android.app" to ("Twitch" to R.drawable.src_twitch), "com.kick.mobile" to ("Kick" to R.drawable.src_kick), "com.plexapp.android" to ("Plex" to R.drawable.src_plex), "org.videolan.vlc" to ("VLC" to R.drawable.src_vlcmediaplayer),
            "com.discord" to ("Discord" to R.drawable.src_discord), "com.android.chrome" to ("Chrome" to R.drawable.src_googlechrome), "org.mozilla.firefox" to ("Firefox" to R.drawable.src_firefoxbrowser), "com.brave.browser" to ("Brave" to R.drawable.src_brave), "com.opera.browser" to ("Opera" to R.drawable.src_opera), "com.sec.android.app.sbrowser" to ("Samsung Internet" to R.drawable.src_samsung))

        /** null si no se sabe de dónde viene. */
        fun of(c: Context, pkg: String?): Origin? { ALL[pkg ?: return null]?.let { (n, l) -> return Origin(n, l) }
            return runCatching { c.packageManager.run { val i = getApplicationInfo(pkg, 0); Origin(getApplicationLabel(i).toString(), 0, getApplicationIcon(i)) } }.getOrNull() }
    }
}
