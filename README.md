# Dynamic Android · 아이폰 다이나믹 아일랜드 스타일 안드로이드 앱

안드로이드 폰 상단 **카메라 펀치홀 주변에 검은색 알약**을 띄워, 음악·알림·충전 상태를 아이폰 다이나믹 아일랜드처럼 보여 주는 앱입니다.
(패키지 `com.jihoon.dynamicisland` · 지원 Android 13(API 33) 이상 · targetSdk 35 · 현재 버전 **1.2.0** / versionCode 4)

- 최신 APK 바로 받기: [releases/DynamicAndroid-app-debug.apk](https://github.com/reachman08/Dynamic-Android/raw/main/releases/DynamicAndroid-app-debug.apk)
- 빌드: GitHub Actions (Java 17 + Gradle 8.10.2) → `gradle assembleDebug` → `app-debug.apk`
- 다국어: 한국어(`values-ko`), 영어(`values`), 일본어(`values-ja`) — 모든 문자열 키 100% 동기화

---

## 주요 기능

### 1) 상단 카메라 펀치홀 알약 오버레이 (`DynamicIslandService.kt`)
- `TYPE_APPLICATION_OVERLAY` + `LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES` + `FLAG_LAYOUT_IN_SCREEN` / `FLAG_NOT_FOCUSABLE`
  으로 상태바·카메라 구멍 위까지 알약이 올라갑니다.
- `IslandMorphLayout` + `ValueAnimator` 모프 애니메이션으로
  **작은 알약(Compact Pill) ↔ 넓은 카드(Expanded Card)** 를 60/120Hz 에서도 끊김 없이 오갑니다.
- 터치는 알약/카드가 그려진 영역에서만 받고, 나머지 화면 터치는 아래 앱으로 그대로 통과합니다.
- 알약 위치·크기는 `IslandPrefs.kt` 에 저장되며, 슬라이더를 움직이면 화면에 즉시 반영됩니다.
  - 좌우 위치(X) `-80 ~ +80 dp`, 위아래 위치(Y) `0 ~ 80 dp`
  - 기본 너비 `72 ~ 220 dp` (기본 132dp), 기본 높이 `24 ~ 64 dp` (기본 36dp)
  - 대기 중에는 숨기기 on/off

### 2) 음악·유튜브 실시간 연동 (`IslandNotificationListener.kt` + `MediaSessionManager`)
- 알림 접근 권한(`NotificationListenerService`)으로 `MediaSessionManager.getActiveSessions(ComponentName)` 을 구독합니다.
- 유튜브, 유튜브 뮤직, 스포티파이, 삼성 뮤직 등 **재생 중인 앱**의 곡명·아티스트·앨범 아트·재생 상태를 표시합니다.
- **접힌 알약**: 왼쪽 미니 앨범 아트(원형) + 오른쪽 움직이는 파형(`WaveformView`).
- **펼친 카드**(알약을 톡 누르면 펼쳐짐): 큰 앨범 아트 + 제목/아티스트 + 재생 진행 바 +
  **이전 곡 / 재생·일시정지 / 다음 곡** (`MediaController.TransportControls` 로 실제 제어).
- 카드를 다시 누르면 접히고, 음악이 멈추면 알약이 사라집니다(대기 중 숨기기 설정 시).

### 3) 카톡·LINE·문자·이메일·인스타그램·AI 앱 **모든 앱 알림** (`IslandNotificationListener.onNotificationPosted`)
- 카카오톡, LINE, 문자, 이메일(Gmail·Outlook·네이버 메일·야후 메일 등), 인스타그램, **Pickle·Muse·Gemini·ChatGPT·Claude·Perplexity·YouTube·X·WhatsApp·Telegram·Discord·Slack·LINE WORKS**를 포함한
  **모든 실제 앱 알림**이 알약에서 부드럽게 넓어지며 발신자·내용 미리보기를 약 **4.5초** 표시합니다.
- 알림 카드를 누르면 해당 알림의 `PendingIntent`(`contentIntent`)를 실행해 바로 그 앱으로 이동합니다.
- **제외되는 알림**: 자기 자신(`com.jihoon.dynamicisland`)의 포그라운드 서비스 알림,
  시스템 상주/진행률 알림(`FLAG_ONGOING_EVENT`, `FLAG_FOREGROUND_SERVICE`, 그룹 요약, `android`, `com.android.systemui` 등),
  MediaSession 이 이미 표시 중인 미디어 플레이어 알림, `VISIBILITY_SECRET` 알림.
  (`VISIBILITY_PUBLIC` / `VISIBILITY_PRIVATE` 알림은 그대로 표시합니다.)
- **스크린샷·화면 녹화 알림 차단 (v1.1.1)**: 삼성 `smartcapture`·`scrollcapture`·`screenrecorder` 등 캡처·녹화 도구 패키지, 패키지 이름에 `smartcapture`·`scrollcapture`·`screenrecord`·`screencapture`·`screenshot` 이 들어간 앱,
  채널 ID·태그에 스크린샷/녹화 단어(`screenshot`, `screen_capture`, `screen_record`, `스크린샷`, `화면 캡처`, `화면 녹화`, `スクリーンショット`, `画面収録`, `画面録画` 등)가 있는 알림은 아일랜드에 절대 뜨지 않습니다.
  카톡·LINE·Gmail·인스타그램처럼 대화 본문에 "screenshot" 이라는 말이 있는 일반 알림은 그대로 표시됩니다(본문은 판단에 쓰지 않음).
- **MessagingStyle 파싱**: `EXTRA_MESSAGES`, `EXTRA_CONVERSATION_TITLE`, `EXTRA_BIG_TEXT`, `EXTRA_TEXT` 를 읽어
  1:1 톡과 단톡방 모두에서 **보낸 사람 이름 + 메시지 내용**을 깔끔하게 추출합니다.
  사진/스티커만 보내 내용이 비어 있으면 기본 안내 문구를 표시합니다.
- **앱별 포인트 색 배지 + 테두리 + 앱 아이콘** (`IslandModels.kt` / `NotifBrands`):
  - LINE `#06C755`, 카카오톡 `#FEE500`, 인스타그램 `#E1306C`, 이메일 `#EA4335`, 기본 `#4DA3FF`
  - Pickle `#34C759`, Muse `#8B5CF6`, Gemini `#4285F4` (패키지/라벨에 `pickle`·`muse`·`gemini` 가 들어 있으면 인식)
  - ChatGPT `#10A37F`, Claude `#D97757`, Perplexity `#20B2AA`, YouTube `#FF0000`, X `#1DA1F2`
  - WhatsApp `#25D366`, Telegram `#26A5E4`, Discord `#5865F2`, Slack `#4A154B`, LINE WORKS(`com.worksmobile.*`) `#00C73C`
  - `PackageManager.getApplicationIcon` (없으면 `notification.smallIcon`)으로 앱 아이콘을 읽어
    앱 색 둥근 배지에 넣고, 알림 카드 테두리도 같은 색으로 강조합니다.
- **알림 받을 앱 관리 (v1.1.0)**: 메인 화면 **④ 알림 받을 앱 → 알림 받을 앱 관리**에서
  - `모든 일반 앱 알림 받기` 스위치(기본 ON),
  - 빠른 선택 칩(`Pickle` · `Muse` · `Gemini` · `카톡` · `LINE` · `메일` · `인스타`),
  - 앱 이름 검색 + 설치된 앱 체크박스로 앱별 알림을 켜고 끌 수 있습니다.
  - 끈 앱은 `SharedPreferences`(`excluded_notif_pkgs`)에 저장되며, 기본값은 모든 일반 앱 ON입니다.
  - Android 11+ 패키지 가시성은 `AndroidManifest.xml` 의 `<queries>`(LAUNCHER) 로 처리해 별도 권한(`QUERY_ALL_PACKAGES`)이 필요 없습니다.

### 4) 충전·배터리 (`BatteryReceiver.kt`)
- `ACTION_POWER_CONNECTED` / `ACTION_BATTERY_CHANGED` 를 감지하면 알약에
  **초록색 번개(맥박 애니메이션) + 배터리 % 카운트업 애니메이션**을 약 3.4초 표시합니다.
- 충전을 뽑으면 즉시 사라집니다.

### 5) 초보자용 메인 화면 (`MainActivity.kt`)
- ① 권한 버튼 2개: **다른 앱 위에 표시**, **알림 접근 허용** (상태 표시: 허용됨 / 권한 필요)
- ② **위치·크기 슬라이더**: X, Y, 기본 너비, 기본 높이 + 대기 중 숨기기 스위치
- ③ **즉시 테스트 버튼**:
  - **카톡/LINE 알림 테스트** → 카카오톡 / LINE / 일반 앱 알림 중 골라서 미리보기
  - **충전 테스트** → 초록 번개 + % 애니메이션
  - **펼치기 테스트** → 미디어 카드 펼침/접힘 애니메이션 (재생 중이 아니면 미리보기 카드)
- ④ **알림 받을 앱 관리**: 설치된 앱 목록에서 알림을 켜고 끌 수 있는 화면 (v1.1.0)
- ⑤ **스크린샷 · 화면 녹화**: 스크린샷·녹화 알림 차단과 녹화 중 자동 숨김은 항상 동작하고, 선택 스위치 **"스크린샷·녹화에서 아일랜드 가리기"**(기본 OFF, v1.1.1)로 오버레이 창에 `FLAG_SECURE` 를 붙일 수 있습니다.
  폰/ROM 에 따라 캡처에 검은 네모가 찍히거나 캡처가 막힐 수 있어, 그럴 때는 스위치를 끄면 됩니다.

### 6) 부드러운 120Hz 애니메이션 (v1.2.0)
- **매 프레임 `requestLayout()` 제거**: v1.1.1 은 애니메이션 프레임마다 `hostView` 의 `LayoutParams.width/height` 를 바꿔
  전체 오버레이 뷰 계층의 measure/layout 을 60~120회/초 일으켰습니다.
  v1.2.0 은 전용 `IslandMorphLayout` 이 알약/카드의 크기·모서리 반경·위치·테두리를 float 로 들고
  `dispatchDraw()` 에서 직접 안티앨리어싱 채우기 + 둥근 Path 클리핑 + 테두리를 그립니다.
  애니메이션 중에는 `setMorph()` → `invalidate()` 만 호출하고 `requestLayout()`·`updateViewLayout()` 은 0회입니다.
  자식 내용 뷰들은 전환 시작 전에 각자의 최종 크기로 한 번만 고정 레이아웃됩니다.
  충전 퍼센트 텍스트도 고정 높이(20dp)로 바꿔 숫자가 바뀌어도 재레이아웃이 없습니다.
- **펼침/접힘 곡선**: 펼침은 살짝 스프링(오버슈트) ~380ms, 접힘은 부드러운 감속(PathInterpolator) ~320ms.
  나가는 내용(0~35%)은 살짝 작아지며(1.0→0.94) 사라지고, 들어오는 내용(35~100%)은 살짝 커지며(0.94→1.0) 나타납니다.
- **진짜 카메라 펀치홀 속으로 빨려 들어가는 숨김/등장**:
  숨길 때는 카메라 렌즈 위치·크기(`DisplayCutout.boundingRects`, 없으면 알약 중앙 + 24dp 원)를 계산해
  둥근 알약이 **진짜 원형(지름 ~24dp)** 으로 수축하며 렌즈 중심으로 이동합니다.
  글자·아이콘은 0~30% 구간에서 안쪽으로 살짝 오므라들며(1.0→0.72) 먼저 사라지고,
  검은 알약은 마지막 20%에서만 살짝 어두워지며 실제 검은 카메라 구멍에 삼켜진 것처럼 보입니다(수축 곡선 `PathInterpolator(0.45, 0, 0.85, 0.25)`, ~280ms).
  다시 나타날 때는 같은 카메라 렌즈 원에서 출발해 `PathInterpolator(0.2, 0.9, 0.25, 1.0)` 약 340ms 로 피어나며,
  내용은 0.28~0.95 구간에서 0.88→1.0 으로 살짝 커지며 나타납니다.
  숨김/등장 중에는 창 크기를 건드리지 않고, 숨김이 끝난 뒤에만 창을 1×1 px 로 한 번 줄입니다.

### 7) 스크린샷 · 화면 녹화 방해 방지 (v1.1.1, `IslandNotificationListener.kt` + `DynamicIslandService.kt`)
- **캡처·녹화 알림 완전 차단**: `CAPTURE_PACKAGES`(삼성 `com.samsung.android.app.smartcapture`·`scrollcapture`·`screenrecorder`·`capture`, `com.miui.screenrecorder`, `com.oneplus.screenrecord`, `com.coloros.screenrecorder`, `com.oplus.screenrecorder`, `com.huawei.screenrecorder`, `com.asus.screenrecorder`, `com.sonymobile.screenrecording`, `com.lge.screenrecord` 등)와 패키지·채널·태그 키워드로 스크린샷/녹화 알림을 걸러 아일랜드에 표시하지 않습니다.
- **화면 녹화 중 자동 숨김**: 녹화 앱·시스템 UI(`com.android.systemui`)의 ongoing 알림이나 `screen_record` 채널·`화면 녹화`·`画面収録`·`Screen recording` 같은 문구로 녹화 중을 감지하면(`onNotificationPosted` / `onNotificationRemoved` / `onListenerConnected` 의 `activeNotifications`),
  `DynamicIslandService.setScreenRecordingActive(true)` 로 알약을 **애니메이션 없이 즉시** 숨깁니다. 녹화가 끝나면 원래 상태(음악·알림·충전)로 자동 복귀합니다. 새로 시작된 서비스도 `IslandNotificationListener.isScreenRecordingActive` 를 이어받습니다.
- **캡처에서 가리기 스위치(`hide_in_capture`, 기본 OFF)**: 켜면 오버레이 창에 `WindowManager.LayoutParams.FLAG_SECURE` 를 붙여(런타임에 바로 반영) 지원되는 기기에서 스크린샷·녹화에 알약이 찍히지 않게 합니다.

---

## 설치 및 사용 방법

1. [releases/DynamicAndroid-app-debug.apk](https://github.com/reachman08/Dynamic-Android/raw/main/releases/DynamicAndroid-app-debug.apk) 를 폰에서 내려받아 설치합니다.
   (출처를 알 수 없는 앱 설치 허용이 필요할 수 있어요.)
2. **Dynamic Android** 앱을 엽니다.
3. **① 권한 허용**
   - **다른 앱 위에 표시** 를 눌러 허용
   - **알림 접근 허용** 을 눌러 목록에서 **Dynamic Android** 를 켜 주세요
4. **Dynamic Android 켜기** 버튼을 누르면 상단 카메라 구멍 주변에 검은 알약이 나타납니다.
5. **② 위치·크기 조절** 슬라이더로 알약을 카메라 구멍에 딱 맞게 옮기고 크기를 조절하세요.
6. **③ 바로 테스트** 로 알림·충전·펼치기 애니메이션을 바로 확인해 보세요.

> 알림이 잘 보이도록 하려면 폰 설정에서 Dynamic Android 의 배터리 최적화를 '제한 없음'으로 두는 것이 좋습니다.

---

## 프로젝트 구조

```
android-dynamic-island/
├─ .github/workflows/build-apk.yml     # GitHub Actions: Java 17 + Gradle 8.10.2 → assembleDebug → APK 업로드
├─ build.gradle.kts / settings.gradle.kts / gradle.properties
└─ app/
   ├─ build.gradle.kts                  # com.jihoon.dynamicisland, minSdk 33, targetSdk 35, versionName 1.2.0 (versionCode 4)
   └─ src/main/
      ├─ AndroidManifest.xml
      ├─ java/com/jihoon/dynamicisland/
      │  ├─ DynamicIslandService.kt     # 오버레이 알약/카드 + 모프 애니메이션 + 녹화 중 숨김 + FLAG_SECURE
      │  ├─ IslandMorphLayout.kt       # v1.2.0: requestLayout 없는 모프 그리기 + 둥근 클리핑 + 테두리
      │  ├─ IslandNotificationListener.kt # MediaSession + 모든 알림 파싱 + 앱별 배지 + 캡처·녹화 알림 차단
      │  ├─ IslandPrefs.kt              # X/Y/너비/높이/대기 중 숨김/캡처에서 가리기 SharedPreferences
      │  ├─ BatteryReceiver.kt          # 충전·배터리 브로드캐스트
      │  ├─ MainActivity.kt             # 권한·슬라이더·테스트 버튼
      │  ├─ WaveformView.kt             # 접힌 알약의 애니메이션 파형
      │  ├─ IslandModels.kt             # MediaInfo, NotifInfo, IslandColors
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
# GitHub Actions (자동)
# main 브랜치에 push 하면 .github/workflows/build-apk.yml 이 실행되어
# DynamicAndroid-debug-apk 아티팩트와 app/build/outputs/apk/debug/app-debug.apk 가 만들어집니다.

# 로컬에서 직접 빌드하려면 (Java 17 + Gradle 8.10.2)
gradle assembleDebug
```
