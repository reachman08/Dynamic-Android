package com.jihoon.dynamicisland

import android.app.Notification
import android.app.Person
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import java.util.Collections

/**
 * 알림 접근 권한(NotificationListenerService)을 이용해
 * 1) 재생 중인 음악·유튜브 미디어 세션(MediaSessionManager)을 구독하고
 * 2) 카카오톡·LINE·문자·이메일·인스타그램을 포함한 모든 실제 앱 알림을 받아
 * 다이나믹 아일랜드(DynamicIslandService)로 전달합니다.
 */
class IslandNotificationListener : NotificationListenerService() {

    // v1.3.9: 인앱 언어 선택 — 리스너가 만드는 자리표시자·앱 이름 문자열에도 적용
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLocale.wrap(base))
    }

    /** 언어 변경 후에도 이미 떠 있는 리스너가 최신 설정 언어로 문자열을 읽도록 합니다. */
    private fun locString(resId: Int): String = try {
        RemoteLanguageManager.tr(this, resId)
    } catch (_: Exception) {
        getString(resId)
    }

    companion object {
        private const val TAG = "IslandNotifListener"

        @Volatile
        var instance: IslandNotificationListener? = null
            private set

        val KAKAO_PACKAGES = setOf("com.kakao.talk")
        val LINE_PACKAGES = setOf("jp.naver.line.android", "jp.naver.line.android.lite")
        val INSTAGRAM_PACKAGES = setOf("com.instagram.android", "com.instagram.lite", "com.instagram.barcelona")
        val SMS_PACKAGES = setOf(
            "com.google.android.apps.messaging",
            "com.samsung.android.messaging",
            "com.android.mms",
            "com.kakao.talk" // (카카오톡은 별도 처리)
        )
        val EMAIL_PACKAGES = setOf(
            "com.google.android.gm",
            "com.microsoft.office.outlook",
            "com.nhn.android.mail",
            "com.yahoo.mobile.client.android.mail",
            "com.samsung.android.email.provider",
            "com.android.email"
        )

        /** 안드로이드 시스템이 계속 띄우는 방해용 알림 패키지 */
        private val SYSTEM_SKIP_PACKAGES = setOf(
            "android",
            "com.android.systemui",
            "com.android.providers.downloads"
        )

        /** 시스템 UI 패키지 (스크린샷·화면 녹화 문구 판별에만 사용) */
        private val SYSTEM_UI_PACKAGES = setOf("android", "com.android.systemui")

        /**
         * 스크린샷·화면 녹화 도구 패키지 (v1.1.1)
         * 이 앱들의 알림은 아일랜드에 절대 표시하지 않고, 계속 떠 있는(ongoing) 알림은
         * 화면 녹화 진행 중으로 판단해 알약을 자동으로 숨깁니다.
         */
        val CAPTURE_PACKAGES = setOf(
            "com.samsung.android.app.smartcapture",
            "com.samsung.android.app.scrollcapture",
            "com.samsung.android.app.screenrecorder",
            "com.samsung.android.app.capture",
            "com.samsung.android.screenrecorder",
            "com.sec.android.app.screencapture",
            "com.sec.android.app.smartcapture",
            "com.miui.screenrecorder",
            "com.oneplus.screenrecord",
            "com.coloros.screenrecorder",
            "com.oplus.screenrecorder",
            "com.huawei.screenrecorder",
            "com.asus.screenrecorder",
            "com.sonymobile.screenrecording",
            "com.lge.screenrecord",
            "com.google.android.apps.screenshots"
        )

        /** 패키지 이름(소문자, 구분자 제거)에 들어 있으면 캡처·녹화 도구로 보는 조각들 */
        private val CAPTURE_PKG_KEYWORDS = listOf(
            "smartcapture", "scrollcapture", "screenrecord", "screencapture", "screenshot"
        )

        /** 채널 ID·태그 등에 있으면 스크린샷/녹화 알림으로 보는 단어들 (소문자, 구분자 제거 후) */
        private val CAPTURE_TEXT_KEYWORDS = listOf(
            "screenshot", "screencapture", "screenrecord", "smartcapture", "scrollcapture",
            "스크린샷", "화면캡처", "화면캡쳐", "화면녹화", "화면기록",
            "スクリーンショット", "画面収録", "画面録画", "画面キャプチャ"
        )

        /** 화면 녹화 '관련' 알림을 뜻하는 단어들 (진행 중 판단에 사용) */
        private val RECORDING_WORDS = listOf(
            "screenrecord", "화면녹화", "녹화중", "화면기록",
            "画面収録", "画面録画", "収録中", "録画中"
        )

        /** 알림 문구가 '녹화 중'임을 분명히 말할 때의 표현들 */
        private val RECORDING_IN_PROGRESS_WORDS = listOf(
            "inprogress", "nowrecording", "isrecording", "recordingnow",
            "recordingstarted", "startedrecording",
            "녹화중", "録画中", "収録中"
        )

        /**
         * 화면 녹화가 진행 중인지 (v1.1.1).
         * DynamicIslandService 가 새로 시작될 때도 이 값을 그대로 이어받아 바로 숨김 상태로 시작합니다.
         */
        @Volatile
        var isScreenRecordingActive: Boolean = false

        /** 소문자로 바꾸고 구분자(_ - . : 공백)를 모두 지워 비교하기 쉽게 만듭니다. */
        private fun normalizeMeta(s: String?): String {
            if (s.isNullOrEmpty()) return ""
            val sb = StringBuilder(s.length)
            for (ch in s) {
                if (ch == '_' || ch == '-' || ch == ' ' || ch == '.' || ch == ':' || ch == '\n') continue
                sb.append(ch.lowercaseChar())
            }
            return sb.toString()
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { IslandPrefs(this) }
    private val controllers = LinkedHashMap<MediaSession.Token, MediaController>()
    private val callbacks = HashMap<MediaSession.Token, MediaController.Callback>()
    private var componentName: ComponentName? = null
    private var mediaManager: MediaSessionManager? = null
    private var bound = false

    private var artCacheKey: String? = null
    private var artCache: Bitmap? = null

    // v1.3.11: 세션별 마지막 상태/메타데이터 변경 시각(elapsedRealtime)과 현재 활성 목록 순서
    private val lastChangeAt = HashMap<MediaSession.Token, Long>()
    private var activeOrder: List<MediaSession.Token> = emptyList()
    private var lastMediaPackage: String = ""
    private var lastMediaNeedsArt: Boolean = false

    /** 현재 떠 있는 '화면 녹화 중' 알림들의 키(pkg|id|tag) 모음 (v1.1.1) */
    private val recordingKeys = HashSet<String>()

    // v1.3.10: LINE 한국어 우선 — 일본어 원문은 1.5초 보류, 번역봇 한국어는 즉시 표시
    private val lineGate = LineKoreanPriorityGate()
    private val pendingLineRunnables = HashMap<String, Runnable>()
    private val pendingLineInfos = HashMap<String, NotifInfo>()

    private val activeSessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { list -> updateControllers(list) }

    // ---------------------------------------------------------------- lifecycle

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        bound = true
        val cn = ComponentName(this, IslandNotificationListener::class.java)
        componentName = cn
        val msm = getSystemService(MediaSessionManager::class.java)
        mediaManager = msm
        try {
            msm.addOnActiveSessionsChangedListener(activeSessionsListener, cn)
            updateControllers(msm.getActiveSessions(cn))
        } catch (e: SecurityException) {
            Log.w(TAG, "Media session access not granted yet", e)
        }
        // (v1.1.1) 이미 화면 녹화가 진행 중이었다면 바로 숨김 상태로 이어 갑니다.
        rebuildRecordingState()
    }

    override fun onListenerDisconnected() {
        bound = false
        try {
            componentName?.let { mediaManager?.removeOnActiveSessionsChangedListener(activeSessionsListener) }
        } catch (_: Exception) {
        }
        releaseControllers()
        clearRecordingState()
        cancelAllPendingLine()
        if (instance === this) instance = null
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        bound = false
        try {
            componentName?.let { mediaManager?.removeOnActiveSessionsChangedListener(activeSessionsListener) }
        } catch (_: Exception) {
        }
        releaseControllers()
        clearRecordingState()
        cancelAllPendingLine()
        if (instance === this) instance = null
        super.onDestroy()
    }

    // ------------------------------------------------- LINE 한국어 우선 (v1.3.10)

    private fun cancelAllPendingLine() {
        for (r in pendingLineRunnables.values) handler.removeCallbacks(r)
        pendingLineRunnables.clear()
        pendingLineInfos.clear()
        lineGate.clear()
    }

    private fun lineRoomOf(extras: Bundle, info: NotifInfo): String {
        val conv = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim().orEmpty()
        return conv.ifEmpty { info.headline.trim().ifEmpty { info.appName } }
    }

    /**
     * LINE 알림을 한국어 우선 규칙으로 처리합니다 (v1.3.10 → v1.3.14).
     * ① 일본어 알림 → 보류 (봇 없는 방 1500ms, 방 제목에 번역봇이 있는 방 3000ms)
     * ② 보류 중 같은 방에 번역봇/한국어 알림 → 타이머 취소, 한국어 즉시 표시
     * ③ 보류 만료 → 보류해 둔 일본어 원문 표시
     * ④ 한국어가 대기 없이 먼저 와도 항상 즉시 표시 (이미 떠 있는 일본어 알림은 같은 키로 교체됨)
     * v1.3.14: 방 제목('ひとみ,LINE韓国語通訳')만으로 TRANSLATION 판정하지 않도록 보낸 사람을 함께 넘긴다.
     */
    private fun dispatchLineNotification(info: NotifInfo, extras: Bundle) {
        val now = SystemClock.uptimeMillis()
        val room = lineRoomOf(extras, info)
        val kind = LineKoreanBook.classify(info.headline, info.body, info.sender.ifEmpty { null })
        val decision = lineGate.evaluate(room, info.key, kind, now)
        if (decision.suppress) return
        if (decision.cancelAllPending) cancelPendingLineRunnables()
        if (decision.hold) {
            val jobKey = info.key.ifEmpty { room }
            pendingLineRunnables.remove(jobKey)?.let { handler.removeCallbacks(it) }
            pendingLineInfos[jobKey] = info
            val runnable = object : Runnable {
                override fun run() {
                    if (pendingLineRunnables[jobKey] === this) {
                        pendingLineRunnables.remove(jobKey)
                        pendingLineInfos.remove(jobKey)
                    }
                    lineGate.onTimeout(room, info.key, SystemClock.uptimeMillis()) ?: return
                    DynamicIslandService.instance?.onNotificationReceived(info)
                }
            }
            pendingLineRunnables[jobKey] = runnable
            val holdMs = decision.holdMs.takeIf { it > 0L } ?: LineKoreanBook.holdFor(room)
            handler.postDelayed(runnable, holdMs)
            return
        }
        // 한국어·번역봇·기타 메시지는 대기 없이 즉시 표시 (기존 일본어 알림이 떠 있으면 교체)
        DynamicIslandService.instance?.onNotificationReceived(info)
    }

    /** 보류 중인 타이머만 취소합니다 (게이트 상태는 evaluate 가 이미 정리함). */
    private fun cancelPendingLineRunnables() {
        for (r in pendingLineRunnables.values) handler.removeCallbacks(r)
        pendingLineRunnables.clear()
        pendingLineInfos.clear()
    }

    /** 서비스가 시작될 때 현재 미디어 상태를 즉시 다시 읽어 달라고 요청합니다. */
    fun refreshNow() {
        if (!bound) return
        val cn = componentName ?: return
        try {
            val msm = getSystemService(MediaSessionManager::class.java)
            updateControllers(msm.getActiveSessions(cn))
        } catch (_: SecurityException) {
        } catch (_: Exception) {
        }
    }

    // ------------------------------------------------------------ media session

    private fun releaseControllers() {
        for ((token, cb) in callbacks) {
            try {
                controllers[token]?.unregisterCallback(cb)
            } catch (_: Exception) {
            }
        }
        callbacks.clear()
        controllers.clear()
        lastChangeAt.clear()
        activeOrder = emptyList()
    }

    private fun touchSession(token: MediaSession.Token) {
        lastChangeAt[token] = SystemClock.elapsedRealtime()
    }

    private fun updateControllers(list: List<MediaController>?) {
        val newList = list ?: emptyList()
        val newTokens = newList.map { it.sessionToken }.toSet()

        for (token in controllers.keys.toList()) {
            if (token !in newTokens) {
                callbacks.remove(token)?.let { cb ->
                    try {
                        controllers[token]?.unregisterCallback(cb)
                    } catch (_: Exception) {
                    }
                }
                controllers.remove(token)
                lastChangeAt.remove(token)
            }
        }

        for (c in newList) {
            val token = c.sessionToken
            // v1.3.11: 같은 세션(token)은 이미 콜백이 등록된 기존 컨트롤러를 그대로 유지합니다.
            // (이전 코드는 새 MediaController 인스턴스로 교체하면서 콜백을 다시 등록하지 않아
            //  onMetadataChanged/onPlaybackStateChanged 가 끊기고 곡·재생 상태가 고착됐습니다.)
            if (controllers.containsKey(token)) continue
            val cb = object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) {
                    touchSession(token)
                    publishCurrentMedia()
                }
                override fun onPlaybackStateChanged(state: PlaybackState?) {
                    touchSession(token)
                    publishCurrentMedia()
                }
                override fun onSessionDestroyed() {
                    lastChangeAt.remove(token)
                    handler.post { refreshNow() }
                }
            }
            try {
                c.registerCallback(cb, handler)
            } catch (_: Exception) {
            }
            callbacks[token] = cb
            controllers[token] = c
            touchSession(token)
        }
        // getActiveSessions 는 가장 최근 활성 세션이 앞에 옵니다 — 이 순서를 선택 우선순위의 마지막 기준으로 씁니다.
        activeOrder = newList.map { it.sessionToken }.filter { controllers.containsKey(it) }
        publishCurrentMedia()
    }

    private fun titleOf(md: MediaMetadata?): String =
        (md?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE))?.trim().orEmpty()

    private fun artistOf(md: MediaMetadata?): String =
        (md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM)
            ?: "").trim()

    private fun hasInlineArtwork(md: MediaMetadata?): Boolean {
        if (md == null) return false
        return try {
            md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) != null ||
                md.getBitmap(MediaMetadata.METADATA_KEY_ART) != null ||
                md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON) != null
        } catch (_: Exception) {
            false
        }
    }

    private fun publishCurrentMedia() {
        publishPlaybackPresence()

        // v1.3.11: 순수 MediaSessionPolicy 로 세션을 고릅니다.
        // 상태 우선순위(PLAYING > BUFFERING > PAUSED > ... > STOPPED > NONE) → 마지막 변경 시각(최신)
        // → 활성 목록 순서(최근 활성 세션이 앞) → 아트 유무.
        val ordered: List<MediaSession.Token> = activeOrder.filter { controllers.containsKey(it) }
            .ifEmpty { controllers.keys.toList() }
        val entries = ArrayList<MediaController>()
        val candidates = ArrayList<MediaSessionCandidate>()
        val now = SystemClock.elapsedRealtime()
        for ((idx, token) in ordered.withIndex()) {
            val c = controllers[token] ?: continue
            val md = try {
                c.metadata
            } catch (_: Exception) {
                null
            }
            val state = try {
                c.playbackState?.state
            } catch (_: Exception) {
                null
            }
            if (!lastChangeAt.containsKey(token)) lastChangeAt[token] = now
            entries.add(c)
            candidates.add(
                MediaSessionCandidate(
                    tokenKey = try {
                        token.toString()
                    } catch (_: Exception) {
                        idx.toString()
                    },
                    packageName = try {
                        c.packageName ?: ""
                    } catch (_: Exception) {
                        ""
                    },
                    title = titleOf(md),
                    artist = artistOf(md),
                    state = state,
                    listIndex = idx,
                    lastChangedAtMs = lastChangeAt[token] ?: 0L,
                    hasArtwork = hasInlineArtwork(md)
                )
            )
        }

        val best = MediaSessionPolicy.selectBest(candidates)
        val bestIndex = if (best == null) -1 else candidates.indexOf(best)
        val c: MediaController? = if (bestIndex in entries.indices) entries[bestIndex] else null
        if (c == null) {
            lastMediaPackage = ""
            lastMediaNeedsArt = false
            artCacheKey = null
            artCache = null
            DynamicIslandService.instance?.onMediaChanged(null)
            return
        }

        val pkg = try {
            c.packageName ?: ""
        } catch (_: Exception) {
            ""
        }
        val md = try {
            c.metadata
        } catch (_: Exception) {
            null
        }
        val title = titleOf(md)
        if (title.isEmpty()) {
            DynamicIslandService.instance?.onMediaChanged(null)
            return
        }
        val artist = artistOf(md)
        val duration = md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val state = try {
            c.playbackState?.state
        } catch (_: Exception) {
            null
        }
        val playing = MediaSessionPolicy.isPlayingState(state)

        val albumArtUri = md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
        val artUri = md?.getString(MediaMetadata.METADATA_KEY_ART_URI)
        val iconUri = md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)
        val artKey = MediaSessionPolicy.artKey(
            pkg, title, artist, albumArtUri, artUri, iconUri, hasInlineArtwork(md)
        )
        // v1.3.11: 아트가 없던 결과는 캐시하지 않고(알림 큰 아이콘이 늦게 올 수 있음) 다음에 다시 시도합니다.
        val art: Bitmap? = if (MediaSessionPolicy.canReuseArtwork(artCacheKey, artKey, artCache != null)) {
            artCache
        } else {
            val loaded = loadArtwork(md) ?: notificationArtwork(c)
            if (loaded != null) {
                artCacheKey = artKey
                artCache = loaded
            } else {
                artCacheKey = null
                artCache = null
            }
            loaded
        }
        lastMediaPackage = pkg
        lastMediaNeedsArt = art == null

        val appName = getAppLabel(pkg)
        val info = MediaInfo(
            packageName = pkg,
            appName = appName,
            title = title,
            artist = artist.ifEmpty { appName },
            artwork = art,
            isPlaying = playing,
            controller = c,
            duration = duration
        )
        DynamicIslandService.instance?.onMediaChanged(info)
    }

    /**
     * v1.3.5: 영상 재생 자동 숨김 판단용 재생 상태 요약.
     *
     * 다층 감지:
     *  L3 — 활성 MediaSession 중 PLAYING/BUFFERING 세션의 패키지를 [VideoAppClassifier]로 분류
     *       (정적 목록 + 키워드 휴리스틱 + 사용자 지정). MediaSession 상태는 볼륨(음소거)·화면 방향과 무관하므로
     *       음소거된 세로 영상(XPlayer 등)도 잡힙니다.
     *  L4 — MediaSession 을 등록하지 않는 로컬 플레이어를 위해, 활성 알림의 EXTRA_MEDIA_SESSION 토큰으로
     *       MediaController 를 만들거나 재생류 알림 + Pause 류 액션 제목으로 재생 중을 확인합니다.
     */
    private fun publishPlaybackPresence() {
        val overrides = videoOverrides()
        val kindOf: (String) -> VideoAppKind = { pkg ->
            VideoAppClassifier.classify(pkg, getAppLabel(pkg), overrides)
        }
        val sessions = ArrayList<VideoSession>()
        for (c in controllers.values.toList()) {
            val pkg = try {
                c.packageName
            } catch (_: Exception) {
                null
            } ?: continue
            val state = try {
                c.playbackState?.state
            } catch (_: Exception) {
                null
            }
            val playing = state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
            sessions.add(VideoSession(pkg, playing))
        }
        val notifPlaying = notificationPlayingVideoPackages(kindOf)
        val presence = VideoPlaybackPolicy.computePresence(sessions, notifPlaying, kindOf)
        try {
            DynamicIslandService.instance?.onPlaybackPresence(presence.videoPlaying, presence.musicOnlyPlaying)
        } catch (_: Exception) {
        }
    }

    private fun videoOverrides(): VideoAppOverrides = VideoAppOverrides(
        forceHide = prefs.videoHideForcePackages,
        forceShow = prefs.videoHideExcludePackages
    )

    /**
     * L4: 지금 떠 있는 알림 중 "영상 앱이 재생 중"임을 보여 주는 패키지 집합.
     * - EXTRA_MEDIA_SESSION 토큰이 있으면 MediaController 로 실제 재생 상태를 읽습니다(정확).
     * - 토큰이 없거나 상태를 못 읽으면, 재생류 알림(ongoing/transport/media)이면서 액션 제목이 Pause 류일 때만 인정합니다.
     *   일시정지 중 남아 있는 알림은 액션이 Play 류이므로 거짓으로 처리됩니다.
     */
    private fun notificationPlayingVideoPackages(kindOf: (String) -> VideoAppKind): Set<String> {
        val list = try {
            activeNotifications
        } catch (_: Exception) {
            null
        } ?: return emptySet()
        val out = HashSet<String>()
        for (sbn in list) {
            try {
                if (sbn == null) continue
                val pkg = sbn.packageName ?: continue
                if (pkg == packageName) continue
                if (!VideoAppClassifier.isVideoEvidenceKind(kindOf(pkg))) continue
                val n = sbn.notification ?: continue
                if (notificationShowsPlaying(n)) out.add(pkg)
            } catch (_: Exception) {
            }
        }
        return out
    }

    private fun notificationShowsPlaying(n: Notification): Boolean {
        val extras = n.extras ?: Bundle()
        val token = try {
            extras.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java)
        } catch (_: Exception) {
            null
        }
        if (token != null) {
            val state = try {
                MediaController(this, token).playbackState?.state
            } catch (_: Exception) {
                null
            }
            if (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING) return true
            if (state == PlaybackState.STATE_PAUSED || state == PlaybackState.STATE_STOPPED) return false
        }
        if (!looksLikePlaybackNotification(n, extras, token != null)) return false
        val actions = n.actions
        if (actions != null && actions.any { isPauseLikeTitle(it.title) }) return true
        return false
    }

    private fun looksLikePlaybackNotification(n: Notification, extras: Bundle, hasToken: Boolean): Boolean {
        if (hasToken) return true
        if (n.category == Notification.CATEGORY_TRANSPORT) return true
        if (extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return true
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return true
        return false
    }

    private fun isPauseLikeTitle(title: CharSequence?): Boolean {
        val t = normalizeMeta(title?.toString())
        if (t.isEmpty()) return false
        return PAUSE_WORDS.any { t.contains(it) }
    }

    private val PAUSE_WORDS = listOf(
        "pause", "pausa", "pausar", "일시정지", "一時停止", "暂停", "пауза"
    )

    private fun loadArtwork(md: MediaMetadata?): Bitmap? {
        if (md == null) return null
        val direct = try {
            md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        } catch (_: Exception) {
            null
        }
        if (direct != null) return direct.scaledDown(320)

        val uriKeys = listOf(
            MediaMetadata.METADATA_KEY_ALBUM_ART_URI,
            MediaMetadata.METADATA_KEY_ART_URI,
            MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI
        )
        for (key in uriKeys) {
            try {
                val bmp = decodeArtworkUri(md.getString(key))
                if (bmp != null) return bmp.scaledDown(320)
            } catch (_: Exception) {
            }
        }
        return null
    }

    private fun decodeArtworkUri(raw: String?): Bitmap? {
        if (raw.isNullOrBlank()) return null
        return try {
            val uri = Uri.parse(raw)
            when (uri.scheme) {
                "content", "android.resource", "file" -> contentResolver.openInputStream(uri)?.use { input ->
                    BitmapFactory.decodeStream(input)
                }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * v1.3.11: 세션 메타데이터에 앨범아트가 없을 때 같은 세션(또는 같은 패키지)의 MediaStyle 알림
     * 큰 아이콘(EXTRA_LARGE_ICON_BIG / EXTRA_LARGE_ICON / EXTRA_PICTURE)에서 앨범아트를 가져옵니다.
     */
    private fun notificationArtwork(c: MediaController): Bitmap? {
        val list = try {
            activeNotifications
        } catch (_: Exception) {
            null
        } ?: return null
        val token = try {
            c.sessionToken
        } catch (_: Exception) {
            null
        }
        val pkg = try {
            c.packageName
        } catch (_: Exception) {
            null
        }
        var samePkgFallback: Bitmap? = null
        for (sbn in list) {
            try {
                if (sbn == null) continue
                val n = sbn.notification ?: continue
                val ex = n.extras ?: continue
                val nToken = try {
                    ex.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java)
                } catch (_: Exception) {
                    null
                }
                val matchesToken = token != null && nToken != null && nToken == token
                val sameSession = nToken == null || token == null || nToken == token
                val matchesPkg = pkg != null && sbn.packageName == pkg && sameSession
                if (!matchesToken && !matchesPkg) continue
                val bmp = largeArtOf(n, ex) ?: continue
                if (matchesToken) return bmp.scaledDown(320)
                if (samePkgFallback == null) samePkgFallback = bmp.scaledDown(320)
            } catch (_: Exception) {
            }
        }
        return samePkgFallback
    }

    private fun largeArtOf(n: Notification, ex: Bundle): Bitmap? {
        val direct = try {
            ex.getParcelable(Notification.EXTRA_LARGE_ICON_BIG, Bitmap::class.java)
                ?: ex.getParcelable(Notification.EXTRA_LARGE_ICON, Bitmap::class.java)
                ?: ex.getParcelable(Notification.EXTRA_PICTURE, Bitmap::class.java)
        } catch (_: Exception) {
            null
        }
        if (direct != null) return direct
        return try {
            drawableToBitmap(n.getLargeIcon()?.loadDrawable(this), dp(192))
        } catch (_: Exception) {
            null
        }
    }

    // ------------------------------------------------------------- notifications

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val sb = sbn ?: return
        try {
            val n = sb.notification ?: return
            val pkg = sb.packageName ?: return

            // 0) (v1.1.1) 화면 녹화 추적은 다른 필터보다 먼저 합니다.
            trackRecordingNotification(sb, n)
            // v1.3.5: 알림 기반 영상 재생 신호(L4) 갱신 — 시스템의 activeNotifications 가 갱신된 뒤 읽도록 잠시 뒤에 실행
            // v1.3.11: 아트가 없던 미디어 앱 알림이 새로 뜨면(앨범아트 큰 아이콘) 미디어 정보를 다시 읽습니다.
            handler.post {
                try {
                    publishPlaybackPresence()
                } catch (_: Exception) {
                }
                try {
                    if (lastMediaNeedsArt && pkg == lastMediaPackage) publishCurrentMedia()
                } catch (_: Exception) {
                }
            }

            // 1) 자기 자신의 포그라운드 서비스 알림은 무시
            if (pkg == packageName) return

            // 1-a) (v1.1.1) 스크린샷·화면 녹화 알림은 아일랜드에 절대 표시하지 않습니다.
            //      채팅·메일 앱은 패키지/채널/태그만 보고 판단하므로 본문에 'screenshot' 이 있어도 그대로 표시됩니다.
            if (isCaptureNotification(sb, n)) return

            // 1-b) '알림 받을 앱 관리'에서 끈 앱(또는 '모든 일반 앱 알림 받기'가 꺼진 경우)은 무시
            //      기본값은 모두 ON(제외 목록 비어 있음)이라 기존 동작 그대로입니다.
            if (!prefs.isNotificationAllowed(pkg)) return

            // 2) 시스템 상주/진행률/그룹 요약 알림, 미디어 플레이어 알림은 제외
            if (pkg in SYSTEM_SKIP_PACKAGES) return
            // VISIBILITY_PUBLIC / VISIBILITY_PRIVATE 알림은 그대로 보여 주고, VISIBILITY_SECRET 만 건너뜁니다.
            if (n.visibility == Notification.VISIBILITY_SECRET) return
            // 그룹 요약 알림 제외
            if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

            val extras: Bundle = n.extras ?: return

            // MediaSession 이 이미 표시 중인 미디어 플레이어 알림 제외
            if (isMediaNotification(pkg, n, extras)) return

            val rawLabel = getAppLabel(pkg)
            val brand = NotifBrands.match(pkg, rawLabel)

            // v1.3.0: 앱/이벤트 카테고리별 모프 프로필 분류 + 진행률 + 고정 알림
            val profile = classifyProfile(sb, n, extras, brand)
            val stickyProfile = profile == IslandProfileType.CALL || profile == IslandProfileType.TRANSFER ||
                profile == IslandProfileType.NAVIGATION || profile == IslandProfileType.TIMER
            val ongoing = isOngoingNotification(sb, n)
            // 고정 프로필(통화·전송·내비·타이머)이 아니면 기존처럼 상주 알림은 무시
            if (ongoing && !stickyProfile) return

            var progress = -1
            if (profile == IslandProfileType.TRANSFER) {
                val pmax = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
                val pcur = extras.getInt(Notification.EXTRA_PROGRESS, -1)
                if (pmax > 0 && pcur >= 0) {
                    progress = ((pcur.toLong() * 100L) / pmax.toLong()).toInt().coerceIn(0, 100)
                }
            }

            // 3) 모든 실제 앱 알림 표시 (카톡·LINE·문자·이메일·인스타그램·Pickle·Muse·Gemini 등)
            val isLine = pkg in LINE_PACKAGES
            val isKakao = pkg in KAKAO_PACKAGES
            val parsed = parseText(sb, n, extras, isLine, isKakao) ?: return

            if (brand != null) {
                // AI 비서 브랜드 알림은 앱·제목만 짧게 디버그 로그로 남깁니다 (내용은 기록하지 않음).
                Log.d(TAG, "brand notification: ${brand.name} pkg=$pkg vis=${n.visibility} title=${parsed.headline}")
            }
            val icon = loadNotificationIcon(pkg, n)
            val accent = accentForProfile(pkg, n.category, brand, profile)
            val info = NotifInfo(
                packageName = pkg,
                appName = appLabelFor(pkg, n.category, brand),
                headline = parsed.headline,
                body = parsed.body,
                accentColor = accent,
                icon = icon,
                pendingIntent = n.contentIntent,
                postedAt = sb.postTime.takeIf { it > 0 } ?: System.currentTimeMillis(),
                isKakao = isKakao,
                isLine = isLine,
                profile = profile,
                progress = progress,
                sticky = stickyProfile,
                key = notificationKey(sb),
                sender = parsed.sender
            )
            if (isLine) {
                dispatchLineNotification(info, extras)
            } else {
                DynamicIslandService.instance?.onNotificationReceived(info)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to handle notification", e)
        }
    }

    private val CALL_META_WORDS = listOf("call", "통화", "전화", "着信", "通話")
    private val TIMER_WORDS = listOf("timer", "stopwatch", "타이머", "스톱워치", "タイマー", "ストップウォッチ")
    private val SYSTEM_WORDS = listOf(
        "완료", "확인됨", "인증", "보안", "登録完了", "設定完了", "認証", "verified", "verification",
        "complete", "completed", "success", "security", "passkey"
    )

    /**
     * v1.3.0: 알림 하나를 앱/이벤트 카테고리(모프 프로필)로 분류합니다.
     * 우선순위: 통화 → 전송(진행률) → 내비게이션 → 알람/캘린더 → 타이머 → AI 앱 → 시스템 이벤트 → 메시지.
     */
    private fun classifyProfile(
        sbn: StatusBarNotification,
        n: Notification,
        extras: Bundle,
        brand: NotifBrand?
    ): IslandProfileType {
        val pkg = sbn.packageName ?: ""
        val ongoing = isOngoingNotification(sbn, n)
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT))?.toString().orEmpty()
        val norm = normalizeMeta("$title $text ${n.channelId ?: ""} ${sbn.tag ?: ""}")

        if (isCallNotification(sbn, n)) return IslandProfileType.CALL

        val pmax = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val pcur = extras.getInt(Notification.EXTRA_PROGRESS, -1)
        if (pmax > 0 && pcur >= 0) return IslandProfileType.TRANSFER

        if (n.category == Notification.CATEGORY_NAVIGATION) return IslandProfileType.NAVIGATION
        if (IslandProfiles.isNavPackage(pkg) && (ongoing || n.category == null)) return IslandProfileType.NAVIGATION

        if (n.category == Notification.CATEGORY_ALARM || n.category == Notification.CATEGORY_REMINDER ||
            n.category == Notification.CATEGORY_EVENT || IslandProfiles.isCalendarPackage(pkg)
        ) return IslandProfileType.ALARM_CALENDAR

        if (IslandProfiles.isTimerPackage(pkg) &&
            (n.category == Notification.CATEGORY_STOPWATCH || ongoing || TIMER_WORDS.any { norm.contains(it) })
        ) return IslandProfileType.TIMER

        if (brand != null && brand in IslandProfiles.AI_BRANDS) return IslandProfileType.AI_APP

        if (n.category == Notification.CATEGORY_STATUS) return IslandProfileType.SYSTEM_EVENT
        if (IslandProfiles.isSystemPackage(pkg) && SYSTEM_WORDS.any { norm.contains(it) }) {
            return IslandProfileType.SYSTEM_EVENT
        }
        return IslandProfileType.MESSAGING
    }

    private fun isCallNotification(sbn: StatusBarNotification, n: Notification): Boolean {
        val pkg = sbn.packageName ?: ""
        if (n.category == Notification.CATEGORY_CALL) return true
        if (!IslandProfiles.isCallPackage(pkg)) return false
        if (n.fullScreenIntent != null) return true
        val meta = normalizeMeta("${sbn.tag ?: ""} ${n.channelId ?: ""}")
        return CALL_META_WORDS.any { meta.contains(it) }
    }

    private fun accentForProfile(pkg: String, category: String?, brand: NotifBrand?, profile: IslandProfileType): Int? {
        return when (profile) {
            IslandProfileType.MESSAGING -> accentFor(pkg, category, brand)
            IslandProfileType.AI_APP -> brand?.accent ?: IslandColors.PICKLE
            IslandProfileType.CALL -> IslandMorphProfiles.spec(IslandProfileType.CALL).accent
            IslandProfileType.TRANSFER -> IslandMorphProfiles.spec(IslandProfileType.TRANSFER).accent
            IslandProfileType.NAVIGATION -> IslandMorphProfiles.spec(IslandProfileType.NAVIGATION).accent
            IslandProfileType.TIMER -> IslandMorphProfiles.spec(IslandProfileType.TIMER).accent
            IslandProfileType.ALARM_CALENDAR -> IslandMorphProfiles.spec(IslandProfileType.ALARM_CALENDAR).accent
            IslandProfileType.SYSTEM_EVENT -> IslandMorphProfiles.spec(IslandProfileType.SYSTEM_EVENT).accent
            else -> accentFor(pkg, category, brand)
        }
    }

    private fun isMediaNotification(pkg: String, n: Notification, extras: Bundle): Boolean {
        if (extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return true
        if (n.category == Notification.CATEGORY_TRANSPORT) return true
        // 재생 중인 미디어 앱이 띄운 미디어 토큰 없는 알림(일부 구형 플레이어)도 걸러 냅니다.
        if (pkg in activeMediaPackages() && n.category == null && extras.containsKey("android.actions")) return true
        return false
    }

    // ------------------------------------------------- screenshot / recording (v1.1.1)

    /** 알림을 구분하는 키. 같은 알림이 갱신되면 키도 같습니다. */
    private fun notificationKey(sbn: StatusBarNotification): String =
        "${sbn.packageName}|${sbn.id}|${sbn.tag ?: ""}"

    private fun packageLooksLikeCapture(pkg: String): Boolean {
        if (pkg in CAPTURE_PACKAGES) return true
        val p = normalizeMeta(pkg)
        return CAPTURE_PKG_KEYWORDS.any { p.contains(it) }
    }

    /**
     * 스크린샷·화면 녹화 알림인지 판단합니다.
     * - 패키지가 알려진 캡처·녹화 도구이거나 패키지 이름에 캡처/녹화 단어가 들어 있을 때
     * - 채널 ID 나 태그에 스크린샷/녹화 단어가 있을 때
     * - 시스템 UI(com.android.systemui 등)가 띄운 알림은 제목·본문 문구까지 보고 판단
     * 일반 채팅·메일·SNS 앱의 '메시지 본문'은 절대 보지 않습니다.
     */
    private fun isCaptureNotification(sbn: StatusBarNotification, n: Notification): Boolean {
        val pkg = sbn.packageName ?: return false
        if (packageLooksLikeCapture(pkg)) return true

        val meta = normalizeMeta("${sbn.tag ?: ""} ${n.channelId ?: ""}")
        if (CAPTURE_TEXT_KEYWORDS.any { meta.contains(it) }) return true

        if (pkg in SYSTEM_UI_PACKAGES) {
            val extras = n.extras
            val full = normalizeMeta(buildString {
                append(meta).append(' ')
                append(extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "")
                append(' ')
                append(extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: "")
                append(' ')
                append(extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString() ?: "")
            })
            if (CAPTURE_TEXT_KEYWORDS.any { full.contains(it) }) return true
        }
        return false
    }

    private fun isOngoingNotification(sbn: StatusBarNotification, n: Notification): Boolean {
        if (sbn.isOngoing) return true
        val flags = n.flags
        if (flags and Notification.FLAG_ONGOING_EVENT != 0) return true
        if (flags and Notification.FLAG_FOREGROUND_SERVICE != 0) return true
        return false
    }

    /**
     * 지금 떠 있는 알림이 '화면 녹화 진행 중'을 뜻하는지 판단합니다.
     * 예) com.samsung.android.app.screenrecorder / smartcapture 의 ongoing 알림,
     *     com.android.systemui 의 screen_record 채널·태그·문구, 녹화 전용 패키지의 ongoing 알림.
     */
    private fun isRecordingNotification(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification ?: return false
        val pkg = sbn.packageName ?: return false
        if (pkg == packageName) return false

        val ongoing = isOngoingNotification(sbn, n)
        val pkgNorm = normalizeMeta(pkg)
        val pkgIsRecorder = pkgNorm.contains("screenrecord")
        val pkgIsCapture = packageLooksLikeCapture(pkg)
        val extras = n.extras
        val meta = normalizeMeta(buildString {
            append(sbn.tag ?: "").append(' ')
            append(n.channelId ?: "").append(' ')
            append(extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: "").append(' ')
            append(extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: "").append(' ')
            append(extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString() ?: "")
        })
        val channelTag = normalizeMeta("${sbn.tag ?: ""} ${n.channelId ?: ""}")
        val saysRecording = RECORDING_WORDS.any { meta.contains(it) }
        val saysInProgress = RECORDING_IN_PROGRESS_WORDS.any { meta.contains(it) }

        // 1) 화면 녹화 전용 앱의 계속 떠 있는 알림 (또는 '녹화 중' 문구)
        if (pkgIsRecorder && (ongoing || saysInProgress)) return true
        // 2) 스마트 캡처 같은 캡처 도구의 ongoing 알림 (일반 스크린샷 알림은 보통 ongoing 이 아닙니다)
        if (pkgIsCapture && ongoing) return true
        // 3) 시스템 UI 의 녹화 채널·태그·문구
        if (pkg in SYSTEM_UI_PACKAGES && saysRecording && (ongoing || saysInProgress)) return true
        // 4) 녹화 관련 문구가 있는 진행 중 알림
        if (ongoing && saysRecording) return true
        // 5) 어느 앱이든 ongoing 알림의 채널 ID·태그가 명확히 녹화 채널이면
        if (ongoing && RECORDING_WORDS.any { channelTag.contains(it) }) return true
        // 6) 녹화 도구·시스템 앱의 '녹화 중' 문구
        if (saysInProgress && (pkgIsRecorder || pkgIsCapture || pkg in SYSTEM_UI_PACKAGES)) return true
        return false
    }

    /** 새로 뜨거나 갱신된 알림을 보고 화면 녹화 상태를 갱신합니다. */
    private fun trackRecordingNotification(sbn: StatusBarNotification, n: Notification) {
        val key = notificationKey(sbn)
        val recording = isRecordingNotification(sbn)
        val changed = synchronized(recordingKeys) {
            if (recording) recordingKeys.add(key) else recordingKeys.remove(key)
        }
        if (changed) refreshRecordingState()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val sb = sbn ?: return
        try {
            val key = notificationKey(sb)
            val removed = synchronized(recordingKeys) { recordingKeys.remove(key) }
            if (removed) refreshRecordingState()
            // v1.3.5: 알림이 사라지면 알림 기반 영상 재생 신호도 다시 계산합니다.
            handler.post { try { publishPlaybackPresence() } catch (_: Exception) {} }
            // v1.3.10: 보류 중이던 LINE 일본어 알림이 사라지면 보류도 취소합니다.
            try {
                if (lineGate.onRemoved(key)) {
                    pendingLineRunnables.remove(key)?.let { handler.removeCallbacks(it) }
                    pendingLineInfos.remove(key)
                }
            } catch (_: Exception) {
            }
            // v1.3.0: 고정 알림(통화·타이머·내비·전송)이 사라지면 서비스에 알립니다.
            try {
                DynamicIslandService.instance?.onNotificationRemovedByKey(key)
            } catch (_: Exception) {
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to handle removed notification", e)
        }
    }

    /** 리스너가 다시 연결되면 지금 떠 있는 알림들을 훑어 녹화 상태를 다시 계산합니다. */
    private fun rebuildRecordingState() {
        val current = try {
            activeNotifications
        } catch (_: Exception) {
            null
        }
        synchronized(recordingKeys) {
            recordingKeys.clear()
            if (current != null) {
                for (sbn in current) {
                    try {
                        if (sbn != null && sbn.notification != null && isRecordingNotification(sbn)) {
                            recordingKeys.add(notificationKey(sbn))
                        }
                    } catch (_: Exception) {
                    }
                }
            }
        }
        refreshRecordingState()
    }

    private fun clearRecordingState() {
        val changed = synchronized(recordingKeys) {
            if (recordingKeys.isEmpty()) false else {
                recordingKeys.clear()
                true
            }
        }
        if (changed || isScreenRecordingActive) refreshRecordingState()
    }

    private fun refreshRecordingState() {
        val active = synchronized(recordingKeys) { recordingKeys.isNotEmpty() }
        isScreenRecordingActive = active
        try {
            DynamicIslandService.instance?.setScreenRecordingActive(active)
        } catch (_: Exception) {
        }
    }

    private fun activeMediaPackages(): Set<String> =
        try {
            controllers.values.mapNotNull { it.packageName }.toSet()
        } catch (_: Exception) {
            emptySet()
        }

    /** v1.3.14: parseText 결과 — 제목·본문에 더해 LINE 번역봇 판별용 보낸 사람까지 */
    private data class ParsedText(val headline: String, val body: String, val sender: String)

    /**
     * 알림에서 보낸 사람(headline)과 내용(body)을 뽑아냅니다.
     * MessagingStyle(EXTRA_MESSAGES, EXTRA_CONVERSATION_TITLE) → EXTRA_TEXT → EXTRA_BIG_TEXT 순서로 읽고
     * 사진/스티커만 보낸 경우에는 기본 안내 문구를 사용합니다.
     * v1.3.14: LINE 은 MessagingStyle 메시지를 최신부터 거꾸로 읽어(LatestBundledLine) 가장 최신 줄을 고르고,
     * 일본어 원문 바로 뒤에 번역봇의 한국어 번역이 묶여 들어온 경우에는 한국어 줄을 그대로 고릅니다.
     * 보낸 사람은 NotifInfo.sender 로 넘겨 classify 가 방 제목 대신 보낸 사람으로 봇을 판별하게 합니다.
     */
    private fun parseText(
        sbn: StatusBarNotification,
        n: Notification,
        extras: Bundle,
        isLine: Boolean,
        isKakao: Boolean
    ): ParsedText? {
        val convTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()?.trim().orEmpty()
        val extraTitle = (extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString())?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val summary = extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString()?.trim().orEmpty()

        var msgSender: String? = null
        var msgText: String? = null

        val raw = try {
            extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        } catch (_: Exception) {
            null
        }
        if (raw != null && raw.isNotEmpty()) {
            if (isLine) {
                // v1.3.14: LINE 은 최신 줄을 고른다. 봇 번역이 뒤에 묶여 있으면 그 한국어 줄이 선택된다.
                val lines = ArrayList<LineKoreanBook.ChatLine>(raw.size)
                for (b in raw) {
                    val bb = b as? Bundle ?: continue
                    val t = bb.getCharSequence("text")?.toString()?.trim().orEmpty()
                    lines.add(LineKoreanBook.ChatLine(senderFromBundle(bb), t))
                }
                val latest = LineKoreanBook.latestBundledLine(lines)
                if (latest != null) {
                    msgText = latest.text
                    msgSender = latest.sender
                } else {
                    val last = lines.lastOrNull { it.sender != null }
                    if (last != null) msgSender = last.sender
                }
            } else {
                for (i in raw.indices.reversed()) {
                    val b = raw[i] as? Bundle ?: continue
                    val t = b.getCharSequence("text")?.toString()?.trim().orEmpty()
                    if (t.isEmpty()) continue
                    msgText = t
                    msgSender = senderFromBundle(b)
                    break
                }
                if (msgText == null) {
                    // 사진/스티커처럼 텍스트가 비어 있는 마지막 메시지에서 보낸 사람만이라도 읽기
                    val last = raw.lastOrNull() as? Bundle
                    if (last != null) msgSender = senderFromBundle(last)
                }
            }
        }

        val rawBody = msgText?.takeIf { it.isNotEmpty() }
            ?: text.takeIf { it.isNotEmpty() }
            ?: bigText.takeIf { it.isNotEmpty() }
            ?: summary.takeIf { it.isNotEmpty() && msgSender != null }

        var body = rawBody ?: ""
        if (body.isEmpty()) {
            body = when {
                isLine -> locString(R.string.notif_line_media_placeholder)
                isKakao -> locString(R.string.notif_kakao_media_placeholder)
                else -> locString(R.string.notif_generic_placeholder)
            }
        }

        val senderName = msgSender?.trim()?.takeIf { it.isNotEmpty() && it != extraTitle }

        val headline: String
        val finalBody: String
        if (convTitle.isNotEmpty() && convTitle != extraTitle) {
            // 단체 채팅방: 방 이름을 제목으로, "보낸 사람: 내용"을 본문으로
            headline = convTitle
            finalBody = if (senderName != null) "$senderName: $body" else body
        } else {
            // 1:1 채팅 등: 보낸 사람(알림 제목) + 내용
            headline = extraTitle.ifEmpty { senderName ?: getAppLabel(sbn.packageName ?: "") }
            finalBody = if (senderName != null && senderName != headline) "$senderName: $body" else body
        }

        if (headline.isBlank() && finalBody.isBlank()) return null
        return ParsedText(
            headline = headline.ifBlank { getAppLabel(sbn.packageName ?: "") },
            body = finalBody,
            sender = msgSender?.trim().orEmpty()
        )
    }

    private fun senderFromBundle(b: Bundle): String? {
        try {
            val person: Person? = b.getParcelable("sender_person", Person::class.java)
            val pName = person?.name?.toString()?.trim()
            if (!pName.isNullOrEmpty()) return pName
        } catch (_: Exception) {
        }
        return b.getCharSequence("sender")?.toString()?.trim()
    }

    private fun accentFor(pkg: String, category: String?, brand: NotifBrand?): Int? = when {
        pkg in LINE_PACKAGES -> IslandColors.LINE
        pkg in KAKAO_PACKAGES -> IslandColors.KAKAO
        pkg in INSTAGRAM_PACKAGES -> IslandColors.INSTAGRAM
        pkg in EMAIL_PACKAGES -> IslandColors.EMAIL
        brand != null -> brand.accent
        category == Notification.CATEGORY_EMAIL -> IslandColors.EMAIL
        else -> null // 서비스에서 기본 포인트 색(#4DA3FF) 사용
    }

    private fun appLabelFor(pkg: String, category: String?, brand: NotifBrand?): String = when {
        pkg in LINE_PACKAGES -> locString(R.string.app_name_line)
        pkg in KAKAO_PACKAGES -> locString(R.string.app_name_kakao)
        pkg in INSTAGRAM_PACKAGES -> locString(R.string.app_name_instagram)
        pkg == "com.google.android.gm" -> locString(R.string.app_name_gmail)
        pkg == "com.microsoft.office.outlook" -> locString(R.string.app_name_outlook)
        pkg == "com.nhn.android.mail" -> locString(R.string.app_name_naver_mail)
        pkg == "com.yahoo.mobile.client.android.mail" -> locString(R.string.app_name_yahoo_mail)
        pkg in SMS_PACKAGES -> locString(R.string.app_name_sms)
        pkg in EMAIL_PACKAGES -> locString(R.string.app_name_email)
        brand != null -> locString(brand.labelRes)
        category == Notification.CATEGORY_EMAIL -> locString(R.string.app_name_email)
        else -> getAppLabel(pkg)
    }

    private fun getAppLabel(pkg: String): String {
        if (pkg.isEmpty()) return ""
        if (pkg in LINE_PACKAGES) return locString(R.string.app_name_line)
        if (pkg in KAKAO_PACKAGES) return locString(R.string.app_name_kakao)
        return try {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(ai).toString()
        } catch (_: Exception) {
            pkg
        }
    }

    private fun loadNotificationIcon(pkg: String, n: Notification): Bitmap? {
        try {
            val d = packageManager.getApplicationIcon(pkg)
            drawableToBitmap(d, dp(96))?.let { return it }
        } catch (_: Exception) {
        }
        try {
            val icon = n.smallIcon
            if (icon != null) {
                val d = icon.loadDrawable(this)
                drawableToBitmap(d, dp(96))?.let { return it }
            }
        } catch (_: Exception) {
        }
        return null
    }
}
