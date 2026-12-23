# Dynamic Android · 아이폰 다이나믹 아일랜드 스타일 안드로이드 앱

안드로이드 폰 화면에 **다이나믹 아일랜드 스타일 알약**을 띄워, 음악·알림·충전·통화·전송·타이머 같은 상태를 보여 주는 앱입니다.
**카메라 펀치홀 고정을 탈피해 화면 어디든 자유롭게 배치**할 수 있고, **영상 시청 중에는 자동으로 숨겨** 시야를 가리지 않습니다.
(패키지 `com.jihoon.dynamicisland` · 지원 Android 13(API 33) 이상 · targetSdk 35 · 현재 버전 **1.3.0** / versionCode 5)

- 최신 APK 바로 받기: [releases/DynamicAndroid-app-debug.apk](https://github.com/reachman08/Dynamic-Android/raw/main/releases/DynamicAndroid-app-debug.apk)
- 빌드: GitHub Actions (Java 17 + Gradle 8.10.2) → `gradle assembleDebug` → `app-debug.apk`
- 다국어: 한국어(`values-ko`), 영어(`values`), 일본어(`values-ja`) — 모든 문자열 키 100% 동기화

---

## v1.3.0 주요 변경

### 1) 영상 재생 시 자동 숨김 (`auto_hide_in_video`, 기본 ON)
- 알림 접근(`NotificationListenerService`)으로 `MediaSessionManager.getActiveSessions()`를 구독해 **주요 영상 앱이 실제 재생 중(PLAYING/BUFFERING)** 이면 알약을 자동으로 숨깁니다.
  - YouTube, YouTube Shorts, Netflix, Disney+, Prime Video, TikTok, Instagram Reels/영상, Twitch, Coupang Play, Wavve, Tving, Watcha, Abema, U-NEXT, VLC, MX Player, Samsung Video, Plex, Google TV 등.
- **가로 모드 자동 숨김**(`auto_hide_in_landscape`, 기본 ON): 폰이 가로로 돌아가면(전체화면 영상·게임) 숨깁니다.
- **음악 전용 앱 예외**: Spotify, YouTube Music, Melon, Apple Music, Amazon Music, AWA, LINE MUSIC 등만 재생 중이면 세로·가로 모두 숨기지 않습니다.
- **알림 숨김 정책**(`video_hide_notifications`, 기본 ON): 영상 중에는 전화·문자·카톡 알림까지 모두 숨김. 끄면 영상 중에도 알림 카드는 표시됩니다.
- 추가 위험 권한(`PACKAGE_USAGE_STATS` 등) 없이 기존 알림 접근 + MediaSession + 화면 회전만 사용합니다. 일시정지하거나 영상 앱을 나오면 자연스럽게 복귀합니다.

### 2) 자유 배치 컨트롤 & 세로 엣지 패널
- **원터치 프리셋 6종** (설정 ② 카드):
  1. 상단 중앙 (카메라 펀치홀)
  2. 화면 중앙 `(0.5, 0.50)`
  3. 중앙 약간 아래 `(0.5, 0.62)` — 한 손 조작 추천
  4. 최하단 중앙 `(0.5, 0.90)`
  5. 왼쪽 엣지 (세로 패널)
  6. 오른쪽 엣지 (세로 패널)
- **길게 눌러 드래그 이동**(`drag_to_move`, 기본 ON): 알약을 약 0.4초 길게 누른 뒤 손가락으로 화면 어디든 끌어 옮깁니다. 손을 떼면 화면 비율(X 0.0~1.0, Y 0.0~1.0)로 자동 저장. **가장자리 스냅**(`snap_to_edge`)을 켜면 좌우 가장자리 7% 안에서 세로 패널로 붙습니다.
- **방향 모드**(자동/가로 알약/세로 엣지 패널): 가장자리 배치일 때는 **24dp 슬림 세로 바**로 아이콘·상태점·세로 파형·배터리 %·미니 재생 버튼이 세로로 쌓이고, 탭하면 화면 안쪽(중앙 방향)으로 카드가 펼쳐집니다.
- **슬림화 + 두께 슬라이더**: 컴팩트 가로 알약 기본 두께 **36dp → 27dp**(범위 20~64dp), 크기(너비) 스케일 70~150%, X/Y 위치 0~100% 슬라이더.
- 회전·멀티윈도우에서도 비율 기반으로 위치가 유지됩니다.

### 3) 앱/이벤트 카테고리별 고유 모프 프로필 (`IslandMorphProfile`, 13종)
참고 영상처럼 앱·이벤트에 따라 아일랜드의 모양·색·글로우·애니메이션이 달라집니다. 모두 `IslandMorphLayout`의 `dispatchDraw(Canvas)` 위에서 `requestLayout()` 없이 그립니다.

| # | 프로필 | 감지 | 컴팩트 모양 | 펼침 |
|---|--------|------|-------------|------|
| 1 | `MUSIC` | MediaSession 재생 | 얇은 알약(앨범아트+파형) | 대형 플레이어 카드(앨범아트·제목·진행바·이전/재생/다음) |
| 2 | `NAVIGATION` | 내비 알림(`CATEGORY_NAVIGATION`, 지도 앱 ongoing) | 방향 아이콘+거리/도로명 | 넓은 안내 배너(느린 슬라이드 모프) |
| 3 | `MESSAGING` | 카톡·LINE·문자·SNS 등 | – | 브랜드 글로우 테두리 말풍선 스쿼클(탄성 오버슈트 1.05) |
| 4 | `AI_APP` | Pickle·Muse·Gemini·ChatGPT·Claude·Perplexity | (글로우 점) | 에메랄드 **숨쉬는 네온 글로우 펄스**(1.5초 주기) 카드 |
| 5 | `TIMER` | 시계·타이머 앱/스푼워치 알림 | 주황 진행 링 스쿼클 + 라벨 | 카드 / **미디어와 동시 활동 시 메인 알약 + 분리 원형 타이머 버블** |
| 6 | `BATTERY` | 충전 / 20% 이하 저전력 | 충전: 에메랄드 링+% 캡슐 · 저전력: `Low Battery` 레드 % **와이드 슬림 바** | – |
| 7 | `SYSTEM_EVENT` | 상태/완료/인증 알림, 전송 완료 | 56dp 스쿼클 + 초록 **체크마크 펄스** | 체크 아이콘 카드 |
| 8 | `CALL` | `CATEGORY_CALL` 통화 알림 | 통화 중: 초록 전화 아이콘 + 미니 타이머(00:00) + 음성 파형 | 수신: 좌우로 넓게 펼쳐지는 통화 배너(펄스) |
| 9 | `TRANSFER` | `EXTRA_PROGRESS`/`EXTRA_PROGRESS_MAX` | 60dp 스쿼클 + **초록 진행 링 스윕** + % | 완료 시 체크마크 모프 후 자동 숨김 |
| 10 | `RINGER_MODE` | `RINGER_MODE_CHANGED_ACTION` | 종 아이콘 슬림 캡슐(소리/진동/무음) | – |
| 11 | `BLUETOOTH` | `AudioManager.registerAudioDeviceCallback` | 펄스 블루투스 아이콘 + 기기명/연결됨 캡슐 | – |
| 12 | `ALARM_CALENDAR` | `CATEGORY_ALARM/REMINDER/EVENT`·캘린더 앱 | 종/달력 아이콘 + 시계/일정명 슬림 배너 | – |
| 13 | `POWER_SAVE` | `ACTION_POWER_SAVE_MODE_CHANGED` | 노란 배지 캡슐(켜짐/꺼짐) | – |

- 세로 엣지 패널에서도 각 프로필의 색·아이콘·글로우/링이 유지되며 탭하면 안쪽으로 카드가 펼쳐집니다.
- 통화·블루투스·벨소리·절전 감지 모두 **추가 위험 권한 없이** 기존 알림 접근 + 시스템 브로드캐스트 + 오디오 기기 콜백만으로 동작합니다.
- 설정 ③ 카드의 **모프 프로필 미리보기** 버튼으로 14단계(13종+저전력)를 누를 때마다 차례로 확인할 수 있습니다.

### 4) 기존 기능 유지 (v1.1.x·v1.2.0)
- **v1.2.0 120Hz `IslandMorphLayout`**: `setMorph()`는 `invalidate()`만 호출, 애니메이션 중 `requestLayout()`·`updateViewLayout()` 0회.
  - 앵커 규칙: 카메라 모드 = 펀치홀(`DisplayCutout`), 자유 배치 = 현재 알약 중심, 엣지 = 가장자리 중심. 숨김/등장은 항상 **현재 앵커의 24dp 점**으로 수축/팽창.
  - 글자가 내용과 함께 오므라들며 사라지고, 검은 알약은 마지막 20%에서만 페이드.
- **v1.1.1 스크린샷·화면 녹화**: 캡처/녹화 알림 차단, 녹화 중 즉시 숨김, `hide_in_capture`(`FLAG_SECURE`) 스위치.
- **v1.1.0 알림 받을 앱 관리·브랜드 색**: Pickle·Muse·Gemini·ChatGPT·Claude·Perplexity·YouTube·X·WhatsApp·Telegram·Discord·Slack·LINE WORKS 등 브랜드 색 배지·테두리·아이콘, 앱별 알림 켜기/끄기.
- 메시지 파싱(`MessagingStyle`), 충전 애니메이션, 3개 언어(`en`/`ko`/`ja`).

---

## 설치 및 사용 방법

1. [releases/DynamicAndroid-app-debug.apk](https://github.com/reachman08/Dynamic-Android/raw/main/releases/DynamicAndroid-app-debug.apk) 를 폰에서 내려받아 설치합니다.
2. **Dynamic Android** 앱을 엽니다.
3. **① 권한 허용** — **다른 앱 위에 표시**, **알림 접근 허용**.
4. **Dynamic Android 켜기** 버튼을 누릅니다.
5. **② 위치 · 크기 · 자유 배치** 에서 프리셋을 누르거나, 알약을 길게 눌러 화면 어디든 옮겨 보세요. 두께(높이)·크기·X/Y 슬라이더로 미세 조정할 수 있습니다.
6. **③ 바로 테스트** 로 알림·충전·펼치기와 **모프 프로필 미리보기**를 확인해 보세요.
7. **⑥ 영상 시청 중 자동 숨김** 에서 영상 재생 중 숨김·가로 모드 숨김·영상 중 알림 숨김을 켜고 끌 수 있습니다.

> 알림이 잘 보이도록 폰 설정에서 Dynamic Android 의 배터리 최적화를 '제한 없음'으로 두는 것이 좋습니다.

---

## 프로젝트 구조

```
android-dynamic-island/
├─ .github/workflows/build-apk.yml     # GitHub Actions: Java 17 + Gradle 8.10.2 → assembleDebug → APK 업로드
├─ build.gradle.kts / settings.gradle.kts / gradle.properties
└─ app/
   ├─ build.gradle.kts                  # com.jihoon.dynamicisland, minSdk 33, targetSdk 35, versionName 1.3.0 (versionCode 5)
   └─ src/main/
      ├─ AndroidManifest.xml
      ├─ java/com/jihoon/dynamicisland/
      │  ├─ DynamicIslandService.kt     # 오버레이 + 자유배치/드래그/엣지패널 + 영상 자동 숨김 + 13종 프로필
      │  ├─ IslandMorphLayout.kt        # requestLayout 없는 120Hz 모프 + 글로우/링/체크/보조 버블 드로잉
      │  ├─ IslandProfiles.kt           # v1.3.0: 카테고리·모프 사양·영상/음악/지도/통화 패키지 목록
      │  ├─ IslandNotificationListener.kt # MediaSession + 모든 알림 파싱 + 카테고리 분류 + 캡처·녹화 차단
      │  ├─ IslandPrefs.kt              # 위치·크기·두께·자유배치 비율·영상 숨김 설정
      │  ├─ BatteryReceiver.kt          # 충전·배터리 브로드캐스트
      │  ├─ MainActivity.kt             # 권한·프리셋·슬라이더·스위치·테스트 버튼
      │  ├─ WaveformView.kt             # 가로/세로 애니메이션 파형
      │  ├─ IslandModels.kt             # MediaInfo, NotifInfo, IslandColors, NotifBrand
      │  └─ Utils.kt                    # dp 변환, Drawable→Bitmap
      └─ res/
         ├─ layout/activity_main.xml, island_overlay.xml
         ├─ drawable/… (아이콘·버튼·카드 배경)
         ├─ values/strings.xml          # 영어(기본)
         ├─ values-ko/strings.xml       # 한국어
         └─ values-ja/strings.xml       # 일본어
```

## 빌드 방법

```bash
# GitHub Actions (자동): main 브랜치에 push 하면 .github/workflows/build-apk.yml 이 실행됩니다.
# 로컬에서 직접 빌드하려면 (Java 17 + Gradle 8.10.2)
gradle assembleDebug
```
