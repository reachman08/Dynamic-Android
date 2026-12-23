package com.jihoon.dynamicisland

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.3.6: XPlayer "정밀 감지" 실패 원인 보강분(순수 Kotlin) JVM 단위 테스트.
 * - 일시 시스템 패키지(systemui·스크린샷·키보드·권한 컨트롤러) 무시
 * - 5분 lookback 이벤트 해석(무시 패키지가 이전 영상 앱을 덮어쓰지 않음, PAUSED 무시)
 * - queryUsageStats 폴백(lastTimeUsed 최대, 자기 앱·무시·0 제외)
 * - XPlayer - Video Player HD 변형 패키지·라벨 → VIDEO_ONLY (음악 화이트리스트 최우선 유지)
 * - framelessIdle → Mode.HIDDEN 전환 계획·취소 시 정리 조건
 */
class ForegroundDetectionTest {

    private val selfPkg = "com.jihoon.dynamicisland"
    private val xplayer = "video.player.videoplayer"
    private val xplayerLabel = "XPlayer - Video Player HD"

    // ---------- 1. 일시 시스템/오버레이 패키지 ----------

    @Test
    fun transientSystemPackages_areIgnored() {
        val ignored = listOf(
            "com.android.systemui",
            "com.samsung.android.app.smartcapture",
            "com.samsung.android.honeyboard",
            "com.sec.android.inputmethod",
            "com.google.android.inputmethod.latin",
            "com.google.android.permissioncontroller",
            "com.android.permissioncontroller",
            "com.samsung.android.app.telephonyui",
            "com.samsung.android.app.cocktailbarservice",
            "android"
        )
        for (p in ignored) assertTrue("$p 는 무시해야 함", VideoAppClassifier.isTransientSystemPackage(p))
    }

    @Test
    fun realApps_areNotIgnored() {
        val notIgnored = listOf(
            "com.sec.android.app.launcher",   // 홈 런처 — 홈으로 가면 숨김이 풀려야 함
            "com.android.settings",           // 설정
            "com.samsung.android.dialer",     // 전화
            "com.sec.android.app.camera",     // 카메라
            "com.google.android.gms",         // GMS — 무시하지 않음
            xplayer,
            selfPkg,
            null,
            ""
        )
        for (p in notIgnored) assertFalse("$p 는 무시하면 안 됨", VideoAppClassifier.isTransientSystemPackage(p))
    }

    // ---------- 2. 5분 lookback 이벤트 해석 ----------

    @Test
    fun systemuiAfterXplayer_doesNotOverwriteXplayer() {
        val events = listOf(
            ForegroundPackageResolver.EVENT_ACTIVITY_RESUMED to xplayer,
            ForegroundPackageResolver.EVENT_ACTIVITY_RESUMED to "com.android.systemui"
        )
        assertEquals(xplayer, ForegroundPackageResolver.resolveLastResumed(events, null))
    }

    @Test
    fun smartcaptureAfterXplayer_keepsXplayer() {
        val events = listOf(
            ForegroundPackageResolver.EVENT_ACTIVITY_RESUMED to xplayer,
            ForegroundPackageResolver.EVENT_ACTIVITY_RESUMED to "com.samsung.android.app.smartcapture",
            ForegroundPackageResolver.EVENT_ACTIVITY_RESUMED to "com.samsung.android.honeyboard"
        )
        assertEquals(xplayer, ForegroundPackageResolver.resolveLastResumed(events, null))
    }

    @Test
    fun pausedEvent_isIgnored() {
        val events = listOf(
            ForegroundPackageResolver.EVENT_ACTIVITY_RESUMED to xplayer,
            ForegroundPackageResolver.EVENT_ACTIVITY_PAUSED to xplayer
        )
        assertEquals(xplayer, ForegroundPackageResolver.resolveLastResumed(events, null))
    }

    @Test
    fun noEvents_keepsPrevious() {
        assertEquals(xplayer, ForegroundPackageResolver.resolveLastResumed(emptyList(), xplayer))
        assertNull(ForegroundPackageResolver.resolveLastResumed(emptyList(), null))
    }

    @Test
    fun onlyIgnoredEvents_withNoPrevious_isNull() {
        val events = listOf(
            ForegroundPackageResolver.EVENT_ACTIVITY_RESUMED to "com.android.systemui",
            ForegroundPackageResolver.EVENT_ACTIVITY_RESUMED to "android"
        )
        assertNull(ForegroundPackageResolver.resolveLastResumed(events, null))
    }

    @Test
    fun launcherAfterXplayer_switchesToLauncher() {
        val events = listOf(
            ForegroundPackageResolver.EVENT_ACTIVITY_RESUMED to xplayer,
            ForegroundPackageResolver.EVENT_ACTIVITY_RESUMED to "com.sec.android.app.launcher"
        )
        assertEquals(
            "com.sec.android.app.launcher",
            ForegroundPackageResolver.resolveLastResumed(events, xplayer)
        )
    }

    // ---------- 3. queryUsageStats 폴백 ----------

    @Test
    fun usageStatsFallback_picksMostRecentNonIgnoredNonSelf() {
        val stats = listOf(
            1_000L to "com.android.systemui",
            9_000L to selfPkg,
            5_000L to "com.sec.android.app.camera",
            8_000L to xplayer,
            0L to "com.netflix.mediaclient"
        )
        assertEquals(xplayer, ForegroundPackageResolver.pickFromUsageStats(stats, selfPkg))
    }

    @Test
    fun usageStatsFallback_emptyWhenOnlySelfIgnoredOrZero() {
        val stats = listOf(
            9_000L to selfPkg,
            8_000L to "com.android.systemui",
            0L to xplayer
        )
        assertNull(ForegroundPackageResolver.pickFromUsageStats(stats, selfPkg))
        assertNull(ForegroundPackageResolver.pickFromUsageStats(emptyList(), selfPkg))
    }

    // ---------- 4. XPlayer - Video Player HD 변형 분류 ----------

    @Test
    fun xplayerVariants_areVideoOnly() {
        val variants = listOf(
            "video.player.videoplayer",
            "video.player.videoplayer.hd",
            "video.player.hd",
            "video.player",
            "com.inshot.xplayer",
            "com.inshot.video.player",
            "hd.video.player",
            "com.video.player",
            "com.xplayer.hd",
            "com.xplayer.pro",
            "com.hd.videoplayer"
        )
        for (p in variants) {
            assertEquals("$p → VIDEO_ONLY", VideoAppKind.VIDEO_ONLY, VideoAppClassifier.classify(p, null))
        }
    }

    @Test
    fun xplayerLabelWithUnknownPackage_isVideoOnly() {
        assertEquals(VideoAppKind.VIDEO_ONLY, VideoAppClassifier.classify("com.some.vendor.app", xplayerLabel))
        assertEquals(VideoAppKind.VIDEO_ONLY, VideoAppClassifier.classify("com.some.xp", "XPlayer"))
    }

    @Test
    fun musicWhitelistStillWinsOverXplayerKeywords() {
        assertEquals(VideoAppKind.MUSIC_ONLY, VideoAppClassifier.classify("com.spotify.music", "Spotify"))
        assertEquals(VideoAppKind.MUSIC_ONLY, VideoAppClassifier.classify("com.example.player", "Music Player"))
        assertEquals(VideoAppKind.MUSIC_ONLY, VideoAppClassifier.classify("com.example.hdplayer", "Audio HD Player"))
    }

    // ---------- 5. framelessIdle → Mode.HIDDEN 전환 정책 ----------

    @Test
    fun hiddenPlan_fromFrameless_clearsCharacter_hidesAndFades() {
        val plan = IslandVisibilityPolicy.planHidden(framelessIdle = true)
        assertTrue(plan.clearCharacter)
        assertTrue(plan.framelessFade)
        assertTrue(plan.hideRootView)
        assertTrue(plan.shrinkWindow)
    }

    @Test
    fun hiddenPlan_fromCard_clearsCharacter_hidesWithoutFramelessFade() {
        val plan = IslandVisibilityPolicy.planHidden(framelessIdle = false)
        assertTrue(plan.clearCharacter)
        assertFalse(plan.framelessFade)
        assertTrue(plan.hideRootView)
        assertTrue(plan.shrinkWindow)
    }

    @Test
    fun animationEndFinalizes_whenNotVisible_evenIfCancelled() {
        assertTrue(IslandVisibilityPolicy.shouldFinalizeHiddenAfterAnimationEnd(visible = false, cancelled = false))
        assertTrue(IslandVisibilityPolicy.shouldFinalizeHiddenAfterAnimationEnd(visible = false, cancelled = true))
        // 취소 후 새 상태가 등장 중(visible=true)이면 정리하지 않음
        assertFalse(IslandVisibilityPolicy.shouldFinalizeHiddenAfterAnimationEnd(visible = true, cancelled = true))
        assertFalse(IslandVisibilityPolicy.shouldFinalizeHiddenAfterAnimationEnd(visible = true, cancelled = false))
    }

    // ---------- 6. 실제 스크린샷 상황(세로·음소거·XPlayer 포그라운드) ----------

    @Test
    fun xplayerForeground_mutedPortrait_isHidden_andTransientDoesNotUnhide() {
        val kind = VideoAppClassifier.classify(xplayer, xplayerLabel)
        val hidden = VideoPlaybackPolicy.videoHideActive(
            autoHideInVideo = true,
            autoHideInLandscape = true,
            landscape = false,
            videoPlaying = false,
            musicOnlyPlaying = false,
            foregroundKind = kind
        )
        assertTrue(hidden)

        // 스크린샷/키보드 이벤트가 끼어도 마지막 유효 패키지는 XPlayer 유지 → 계속 숨김
        val resolved = ForegroundPackageResolver.resolveLastResumed(
            listOf(
                ForegroundPackageResolver.EVENT_ACTIVITY_RESUMED to xplayer,
                ForegroundPackageResolver.EVENT_ACTIVITY_RESUMED to "com.samsung.android.app.smartcapture"
            ),
            null
        )
        assertEquals(xplayer, resolved)
        assertTrue(VideoPlaybackPolicy.videoHideActive(true, true, false, false, false, VideoAppClassifier.classify(resolved, xplayerLabel)))
    }
}
