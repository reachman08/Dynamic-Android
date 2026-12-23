package com.jihoon.dynamicisland

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.5: 영상 앱 분류기(순수 Kotlin) JVM 단위 테스트.
 * XPlayer·MX·VLC·YouTube·Netflix·TikTok·갤러리 → 영상(HIDDEN 가능)
 * Spotify·YouTube Music·Samsung Music·Poweramp·FLO → 음악 전용(VISIBLE)
 */
class VideoAppClassifierTest {

    private fun classify(pkg: String?, label: String? = null, o: VideoAppOverrides = VideoAppOverrides()) =
        VideoAppClassifier.classify(pkg, label, o)

    @Test
    fun xplayer_isVideoOnly() {
        assertEquals(VideoAppKind.VIDEO_ONLY, classify("video.player.videoplayer", "XPlayer"))
    }

    @Test
    fun mxVlcKodiNovaMpvNplayer_areVideoOnly() {
        assertEquals(VideoAppKind.VIDEO_ONLY, classify("com.mxtech.videoplayer.ad", "MX Player"))
        assertEquals(VideoAppKind.VIDEO_ONLY, classify("org.videolan.vlc", "VLC"))
        assertEquals(VideoAppKind.VIDEO_ONLY, classify("org.xbmc.kodi", "Kodi"))
        assertEquals(VideoAppKind.VIDEO_ONLY, classify("org.courville.nova", "Nova Video Player"))
        assertEquals(VideoAppKind.VIDEO_ONLY, classify("is.xyz.mpv", "mpv"))
        assertEquals(VideoAppKind.VIDEO_ONLY, classify("com.newin.nplayer.pro", "nPlayer"))
        assertEquals(VideoAppKind.VIDEO_ONLY, classify("com.kmplayer", "KM Player"))
    }

    @Test
    fun streamingApps_areVideoOnly() {
        assertEquals(VideoAppKind.VIDEO_ONLY, classify("com.google.android.youtube", "YouTube"))
        assertEquals(VideoAppKind.VIDEO_ONLY, classify("com.netflix.mediaclient", "Netflix"))
        assertEquals(VideoAppKind.VIDEO_ONLY, classify("com.zhiliaoapp.musically", "TikTok"))
        assertEquals(VideoAppKind.VIDEO_ONLY, classify("com.disney.disneyplus", "Disney+"))
        assertEquals(VideoAppKind.VIDEO_ONLY, classify("com.primevideo.android", "Prime Video"))
    }

    @Test
    fun gallery_isGalleryKind() {
        assertEquals(VideoAppKind.GALLERY, classify("com.sec.android.gallery3d", "Gallery"))
        assertEquals(VideoAppKind.GALLERY, classify("com.google.android.apps.photos", "Photos"))
        assertEquals(VideoAppKind.GALLERY, classify("com.miui.gallery", "Gallery"))
    }

    @Test
    fun instagramAndFacebook_areSocialVideo() {
        assertEquals(VideoAppKind.SOCIAL_VIDEO, classify("com.instagram.android", "Instagram"))
        assertEquals(VideoAppKind.SOCIAL_VIDEO, classify("com.facebook.katana", "Facebook"))
        // SNS 는 재생 증거로는 숨김 가능하지만, 포그라운드만으로는 숨기지 않음
        assertTrue(VideoAppClassifier.isVideoEvidenceKind(VideoAppKind.SOCIAL_VIDEO))
        assertFalse(VideoAppClassifier.isForegroundHideKind(VideoAppKind.SOCIAL_VIDEO))
    }

    @Test
    fun musicOnlyApps_areMusicOnly() {
        assertEquals(VideoAppKind.MUSIC_ONLY, classify("com.spotify.music", "Spotify"))
        assertEquals(VideoAppKind.MUSIC_ONLY, classify("com.google.android.apps.youtube.music", "YouTube Music"))
        assertEquals(VideoAppKind.MUSIC_ONLY, classify("com.samsung.android.music", "Samsung Music"))
        assertEquals(VideoAppKind.MUSIC_ONLY, classify("com.sec.android.app.music", "Music"))
        assertEquals(VideoAppKind.MUSIC_ONLY, classify("com.maxmpz.audioplayer", "Poweramp"))
        assertEquals(VideoAppKind.MUSIC_ONLY, classify("com.aimp.player", "AIMP"))
        assertEquals(VideoAppKind.MUSIC_ONLY, classify("skplanet.musicmate", "FLO"))
        assertEquals(VideoAppKind.MUSIC_ONLY, classify("com.melon.app", "Melon"))
        assertEquals(VideoAppKind.MUSIC_ONLY, classify("com.apple.android.music", "Apple Music"))
        assertEquals(VideoAppKind.MUSIC_ONLY, classify("com.soundcloud.android", "SoundCloud"))
        assertEquals(VideoAppKind.MUSIC_ONLY, classify("au.com.shiftyjelly.pocketcasts", "Pocket Casts"))
    }

    @Test
    fun keywordHeuristics_detectUnknownVideoApps() {
        assertEquals(VideoAppKind.VIDEO_ONLY, classify("com.example.videoplayer", "Video Player"))
        assertEquals(VideoAppKind.VIDEO_ONLY, classify("com.example.fakevideo", "FakeVideoPlayer"))
        assertEquals(VideoAppKind.VIDEO_ONLY, classify("com.unknown.moviebox", "Movie Box"))
        assertEquals(VideoAppKind.VIDEO_ONLY, classify("com.example.cinema", "Cinema"))
        assertEquals(VideoAppKind.VIDEO_ONLY, classify("com.example.tube", "Tube"))
        assertEquals(VideoAppKind.VIDEO_ONLY, classify("kr.example.동영상플레이어", "동영상 플레이어"))
        assertEquals(VideoAppKind.GALLERY, classify("com.example.gallery", "Gallery"))
    }

    @Test
    fun musicKeywords_beatVideoKeywords() {
        // "Music Player" 처럼 player 가 들어가도 음악 키워드가 있으면 음악 전용
        assertEquals(VideoAppKind.MUSIC_ONLY, classify("com.example.musicplayer", "Music Player"))
        assertEquals(VideoAppKind.MUSIC_ONLY, classify("com.example.audioplayer", "Audio Player"))
        assertEquals(VideoAppKind.MUSIC_ONLY, classify("com.example.podcastplayer", "Podcast Player"))
    }

    @Test
    fun nonVideoApps_areNotVideo() {
        assertEquals(VideoAppKind.OTHER, classify("us.zoom.videomeetings", "Zoom"))
        assertEquals(VideoAppKind.OTHER, classify("com.wondershare.filmorago", "Filmora"))
        assertEquals(VideoAppKind.OTHER, classify("com.example.videoeditor", "Video Editor"))
        assertEquals(VideoAppKind.OTHER, classify("com.example.screenrecorder", "Screen Recorder"))
        assertEquals(VideoAppKind.OTHER, classify("com.android.chrome", "Chrome"))
        assertEquals(VideoAppKind.OTHER, classify("com.jihoon.dynamicisland", "Dynamic Android"))
        assertEquals(VideoAppKind.OTHER, classify(null, null))
    }

    @Test
    fun userOverrides_takePriority() {
        // 숨김 제외가 최우선: YouTube 도 OTHER 로
        val o1 = VideoAppOverrides(forceShow = setOf("com.google.android.youtube"))
        assertEquals(VideoAppKind.OTHER, classify("com.google.android.youtube", "YouTube", o1))
        // 항상 숨김: 임의 앱도 VIDEO_ONLY 로
        val o2 = VideoAppOverrides(forceHide = setOf("com.example.customapp"))
        assertEquals(VideoAppKind.VIDEO_ONLY, classify("com.example.customapp", "Custom", o2))
        // 둘 다 있으면 숨김 제외가 이김
        val o3 = VideoAppOverrides(forceHide = setOf("com.example.x"), forceShow = setOf("com.example.x"))
        assertEquals(VideoAppKind.OTHER, classify("com.example.x", "X", o3))
    }

    @Test
    fun evidenceAndForegroundKinds() {
        assertTrue(VideoAppClassifier.isVideoEvidenceKind(VideoAppKind.VIDEO_ONLY))
        assertTrue(VideoAppClassifier.isVideoEvidenceKind(VideoAppKind.GALLERY))
        assertFalse(VideoAppClassifier.isVideoEvidenceKind(VideoAppKind.MUSIC_ONLY))
        assertFalse(VideoAppClassifier.isVideoEvidenceKind(VideoAppKind.OTHER))
        assertTrue(VideoAppClassifier.isForegroundHideKind(VideoAppKind.VIDEO_ONLY))
        assertFalse(VideoAppClassifier.isForegroundHideKind(VideoAppKind.GALLERY))
        assertFalse(VideoAppClassifier.isForegroundHideKind(VideoAppKind.MUSIC_ONLY))
    }
}
