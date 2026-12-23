# Dynamic Android · 아이폰 다이나믹 아일랜드 스타일 안드로이드 앱

안드로이드 폰 화면에 **다이나믹 아일랜드 스타일 알약**을 띄워, 음악·알림·충전·통화·전송·타이머 같은 상태를 보여 주는 앱입니다.
**카메라 펀치홀 고정을 탈피해 화면 어디든 자유롭게 배치**할 수 있고, **영상 시청 중에는 자동으로 숨겨** 시야를 가리지 않습니다.
(패키지 `com.jihoon.dynamicisland` · 지원 Android 13(API 33) 이상 · targetSdk 35 · 현재 버전 **1.3.9** / versionCode 14)

- 최신 APK 바로 받기: [releases/DynamicAndroid-app-debug.apk](https://github.com/reachman08/Dynamic-Android/raw/main/releases/DynamicAndroid-app-debug.apk)
- 빌드: GitHub Actions (Java 17 + Gradle 8.10.2) → `gradle assembleDebug` → `app-debug.apk`
- 다국어: APK 내장 8개 언어 — 한국어(`values-ko`), 영어(`values`), 일본어(`values-ja`), Filipino(`values-fil`), မြန်မာ(`values-my`), Tiếng Việt(`values-vi`), Русский(`values-ru`), Español(`values-es`) + 시스템 자동. 모든 문자열 키(324개) 100% 동기화. GitHub 원격 언어 팩(`releases/languages.json`)으로 중국어(`zh`) 등 언어 추가·번역 갱신 가능

---

## v1.3.9 주요 변경 — 🎵 음악 플레이어 슬림 조절 + 🌐 인앱 언어 선택 + GitHub 원격 언어 팩 + 진행률 게이지 단일 링

사용자 요청(2026-12-23): "음악 플레이어는 다른 알림창과 사이즈가 같지 않고 더 두꺼워 다른 알림창 처럼 사이즈 컨트롤 가능하게 만들어" · "설정 언어도 넣어" · "언어 추가는 github에서 업데이트로 할 수 있게 해줘" · "초록색이 이중이다"
(3자 의논: Noah · Gemini · GroqCloud, `handoffs/🎵-dynamic-android-v1-3-9-음악플레이어-슬림조절/discussion.md`)

- **음악 플레이어 카드가 알림창과 같은 크기·모양**: `MEDIA_EXPANDED`·`DEMO_EXPANDED`의 높이(`notif_card_height_dp` 52~112, 기본 80)·폭(`notif_card_width_pct` 68~96%, 기본 92%)·모서리(`corner_radius_pct`, 말풍선 포함)·테두리(`pill_border_width_dp` 1:1)를 확장 알림창과 완전히 동일하게 연동. **초슬림(58) / 기본(80) / 큼직(98)** 프리셋을 누르면 음악 카드도 같은 높이·폭·테두리로 변합니다.
- **반응형 내부 레이아웃 (잘림·겹침 0)** — 순수 Kotlin `MediaCardBook`:
  - **높이 ≤86dp (초슬림 58 · 기본 80 → 1줄 가로 미니 플레이어)**: `[앨범아트] 제목·아티스트(가변폭, ellipsize) [⏮] [⏸] [⏭]`. 버튼 터치 영역 36~40dp 정사각, 패딩·아트·아이콘 자동 축소, 진행바 숨김.
  - **높이 > 86dp (큼직 98~112 → 2줄 카드)**: 위 줄 아트+제목/아티스트(+진행바) / 아래 줄 ⏮ ⏸ ⏭ 유지, 높이에 맞춰 패딩·간격 정돈. 공간이 부족하면 글자 sp만 이진 탐색으로 축소(0.6~1.0배), 배율 0.75 미만이면 진행바 먼저 숨김.
  - 좁은 폭(<260dp)은 아트·버튼·패딩을 자동 축소해 가로 넘침 방지.
- **설정 ⑧ '음악 미리보기' 버튼**: 슬라이더/프리셋으로 바꾼 설정 그대로 샘플 음악 카드를 4.5초 미리보기(다시 누르면 시간 리셋, 카드 탭 시 즉시 접힘).
- **🌐 인앱 언어 선택 (설정 맨 위 카드)**: 드롭다운 버튼 `🌐 언어: 한국어 ▾` → 10개(시스템 자동 + 내장 8개 언어 + 원격 팩 언어) 선택 다이얼로그. `app_language` 저장 즉시 Activity 재생성 + 실행 중 서비스 재시작으로 오버레이 문자열·알림 채널·미리보기 문구까지 반영(AppCompat 없이 `attachBaseContext` 로케일 래핑). 변경 시 서비스 재시작으로 포그라운드 알림·채널 이름 갱신.
- **GitHub 원격 언어 팩 (`RemoteLanguageManager.kt` + `releases/languages.json` v1)**: `언어 목록 업데이트` 버튼으로 `raw.githubusercontent.com/reachman08/Dynamic-Android/main/releases/languages.json`을 받아 `filesDir/languages.json`에 캐시. 팩에 선택 언어 코드가 있으면 원격 번역을, 없으면 내장 `strings.xml`을 폴백으로 사용. **APK 내장에는 중국어(zh)가 없지만 GitHub 원격 팩에는 zh(中文)가 포함**되어 버튼 한 번으로 중국어를 선택·사용할 수 있습니다. 새 언어는 JSON에 `{code,name,version,strings}` 항목을 추가하기만 하면 됩니다.
- **진행률 게이지 단일 초록 링**: `IslandMorphLayout`에서 `ringProgress >= 0`(진행률 표시 중)일 때 외곽 `strokePaint` 테두리를 겹쳐 그리지 않고, 같은 프레임 경로 1개 위에 어두운 얇은 트랙(`#33FFFFFF`) + 선명한 진행률 아크(`ringColor`) 한 줄만 그립니다(이중 초록 테두리 제거).
- **JVM 단위 테스트 102개**: 기존 79개 + `MediaCardBookTest` 17개(≤86dp 1줄/>86dp 2줄 경계, 52/58/80/98/112dp + fontScale 1.0/1.3/1.6 잘림 없음, 알림창과 높이·폭·모서리·테두리 1:1, 프리셋 매핑, narrow 폭, 진행바 규칙) + `AppLocaleBookTest` 6개(내장 9태그=system+8개 언어, zh는 내장 아님·원격 코드로 유지, 태그 정규화, Locale 매핑).
- **문자열** en/ko/ja/fil/my/vi/ru/es 8개 로케일 324키 100% 동기화(원격 팩 `releases/languages.json`은 ko/en/ja/fil/my/vi/ru/es/zh 9개 언어 324키). 기존 기능(v1.3.8 Auto-Peek, v1.3.7 알림창 슬라이더, v1.3.6 모양·애니메이션, 캐릭터팩 v3, 인앱 업데이트 등)은 그대로입니다. `releases/characters.json` v3 무변경.

---

## v1.3.8 주요 변경 — 📡 스마트 감지 센서 (Auto-Peek) 모드

사용자 확정: "음악재생시에는 당신 아이디어 대로 하고 충전시에는 내 휴대폰 완충이 95%이니까 위 아이디어 대로 하고 타이머는 우선 계속 띄우게 만들어 그리고 사용해보면서 더 좋은 방법으로 찾자" (3자 의논: Noah · Gemini · GroqCloud, `discussion.md`)

- **평소엔 완전히 숨김**: `auto_peek_enabled`(기본 ON)을 켜면 대기 중에는 화면에서 사라지고, 아래 감지 순간에만 **N초(기본 5초, 3~10초 슬라이더)** 쏙 등장한 뒤 조용히 숨습니다. 끄면 이전의 항상 표시 모드로 돌아갑니다.
- **① 🔔 알림 감지**: 알림이 오면 등장 → 터치하거나 확장해 보는 동안 숨김 타이머 **일시정지** → 손을 떼면 **N초를 새로 세어** 자동 숨김. (auto-peek에서는 비고정 알림의 4.5초 제거 타이머를 걸지 않고 peek 만료가 정리합니다.)
- **② 📱 앱 전환 감지** (`auto_peek_on_app_switch`, 기본 ON): `ForegroundAppMonitor`(사용 정보 접근)에서 **새 앱으로 전환된 순간** N초 등장. 자기 앱·기본 홈 런처·일시 시스템 패키지는 제외, **영상 앱은 기존대로 완전 숨김 우선**.
- **③ 🎵 음악 감지** (`auto_peek_music_events`, 기본 ON): **재생 시작 또는 곡/트랙 변경**(패키지|제목|아티스트 키 변경) 시에만 N초 등장. 같은 곡을 듣는 동안 변화가 없으면 숨김 유지. 미디어 카드를 펼쳐 조작하는 동안엔 타이머 정지, 접으면 N초 새로.
- **④ ⚡ 충전 감지** (`auto_peek_charge_events` 기본 ON, `full_charge_pct` **80~100% 기본 95%**): **충전기 꽂을 때**, **10% 단위(10/20/…/90%, 급속 충전으로 건너뛰어도 경계 포함)**, **95% 완충 기준 첫 도달** 시 N초 등장. 배터리 **20% 이하 저전력 경고**는 `max(8, N+3)`초 표시(기본 8초), 1회성·충전 시 해제. 충전 해제 시 완충 알림 flag 리셋.
- **⑤ ⏱️ 타이머 감지** (`auto_peek_timer_always_show`, 기본 ON): 타이머 진행 중에는 **숨기지 않고 계속 표시**. 끄면 시작할 때만 N초 보여 주는 이벤트 방식(같은 알림 갱신으로는 다시 띄우지 않음). **통화(CALL)는 안전을 위해 항상 고정 표시**. 내비 안내·전송 진행률은 갱신될 때마다 N초씩 다시 등장.
- **⑥ 👆 조작 유지 & 투명 깨우기 존** (`auto_peek_wake_zone`, 기본 ON): 터치하거나 카드를 펼친 동안 숨김 타이머 정지. 숨겨져 있을 때 **아일랜드 자리의 투명한 얇은 영역(최소 96×24dp, 별도 오버레이 창)**을 살짝 탭하면 즉시 N초 소환(가벼운 진동). `videoHideActive()==true`(영상 재생·영상 앱·가로 모드)면 깨우기 존·Auto-Peek 모두 숨김 우선이며, 화면이 꺼지면 peek·깨우기 존을 즉시 정리합니다.
- **설정 ⑨ `📡 스마트 감지 센서 (Auto-Peek)` 카드**: 마스터 스위치 · 노출 시간(3~10초) 슬라이더 · 완충 기준(80~100%) 슬라이더 · 개별 스위치 5개(앱 전환/음악 이벤트/충전 이벤트/타이머 계속 표시/투명 깨우기 존) · '사용 정보 접근' 상태 한 줄(없으면 눌러서 허용).
- **JVM 단위 테스트 79개**: 기존 63개 + 신규 `AutoPeekPolicyTest` 16개(클램프·기본값, 저전력 max(8,N+3), 10% 다단계 경계, 95% 완충 첫 도달·중복 방지, plug+full, 저전력 1회성, 음악 키 정규화, 음악 START/TRACK_CHANGE만, pinned(타이머 alwaysShow·통화), autoPeekHidden, 깨우기 존 사각형(카메라/자유/엣지/클램프/최소 96×24dp)).
- **문자열** en/ko/ja 3언어 303키 100% 동기화. 기존 기능(v1.3.7 알림창 높이/폭/테두리 1:1/프리셋/실시간 미리보기, v1.3.6 XPlayer 완전 숨김·진단, 확장 애니메이션 5종, 모양 프리셋 6종(말풍선 포함), 캐릭터팩 v3, 충전 알약 정중앙, 자유 배치, 엣지 슬라이더, 13종 모프, AI 알림, 캡처 차단, 인앱 업데이트)은 그대로입니다. `releases/characters.json` v3 무변경.

---

## v1.3.7 주요 변경 — 노란 알림창(강조 테두리) 1.8배 부풀림 제거 + 알림창 두께·크기 자유 조절 + 실시간 미리보기

사용자 요청: "노란 알림창이 두꺼워 더 얇게 할 수 있는 자유 컨트롤 만들어줘 누구나 쉽게 스스로 컨트롤 저절로 할 수 있게"

- **강조 테두리 1.8배 제거**: `PillBorderBook.strokeDp()`가 카카오톡 노란 테두리 같은 강조 테두리에만 `×1.8`을 곱해 1.1dp 설정이 1.98dp로 그려지던 문제를 고쳤습니다. 이제 모든 테두리가 사용자가 고른 두께 그대로(1:1) 그려지고, 기본값도 1.0dp로 맞췄습니다. 슬라이더는 `0.0~6.0dp`(0.1dp 단위, 0이면 테두리 완전히 숨김)입니다.
- **알림창 높이 자유 조절 (`notif_card_height_dp`, 52~112dp, 기본 80dp)**: 모든 확장 알림창(카톡·LINE·문자·알람 등)의 세로 높이를 슬라이더로 자유롭게 바꿉니다. 기존엔 프로필 고정값(112dp 등)뿐이라 줄일 방법이 없었습니다. 반지름은 높이의 절반을 넘지 않게 자동 클램프합니다.
- **알림창 폭 자유 조절 (`notif_card_width_pct`, 68~96%, 기본 92%)**: 화면 폭 대비 비율로 폭을 조절합니다. 기존 좌우 12dp 여백·자유 배치 여유·엣지 330dp 상한을 넘지 않도록 `min()`으로만 제한해 안전합니다.
- **초슬림 자동 축소 (`높이 ≤ 64dp`)**: 높이 64dp 이하면 자동으로 컴팩트 모드 — 앱 배지·시간을 숨기고, 아이콘 28dp·패딩 6dp·제목 12sp 1줄·본문 11sp 1줄로 축소해 글자 잘림·겹침을 막습니다. 65dp 이상은 밴드(보통 65~95 / 큼직 96~106 / 최대 107~112dp)별 메트릭을 적용하고, 시스템 글자 크기(fontScale)가 커지면 본문을 1줄로 낮추고 그래도 넘치면 글자만 비례 축소합니다(순수 Kotlin `NotifCardBook`).
- **원탭 프리셋 3종** (설정 ⑧ `알림창 두께 · 크기 자유 조절` 카드 맨 위): **초슬림**(58dp · 88% · 0.8dp) / **기본**(80dp · 92% · 1.0dp) / **큼직**(98dp · 95% · 2.0dp). 누르는 즉시 높이·폭·테두리가 함께 적용되고 샘플 알림창이 바로 떠서 보여 줍니다. 현재 값과 정확히 일치하는 프리셋 칩이 강조되며, 슬라이더로 바꾸면 자동으로 직접 조절 상태가 됩니다.
- **실시간 미리보기**: 카드 ⑧의 알림창 높이·폭·테두리·모서리 슬라이더를 움직이면 120ms 쓰로틀(최대 ~8회/초)로 샘플 KakaoTalk 알림창이 자동으로 떠서 눈으로 보며 맞출 수 있습니다. 같은 고정 key(`__preview_kakao__`)로 다시 보내므로 이미 열려 있으면 다시 확장하지 않고 크기만 즉시 갱신하며, 손을 떼면 즉시 한 번 더 갱신해 4.5초 타이머를 다시 채웁니다.
- **JVM 단위 테스트 63개**: 기존 50개 + 신규 `NotifCardControlsTest` 13개(높이·폭 클램프, 컴팩트 ≤64 판정, 밴드 경계 52/64/65/76/77/95/96/106/107/112dp, fontScale 1.15/1.3/1.5에서 잘림 없음 자동검증, 테두리 1:1, 프리셋 3종 매핑·매칭, 폭 계산, 반지름 클램프).
- **문자열** en/ko/ja 3언어 284키 100% 동기화. 기존 기능(프레임리스, 캐릭터팩 v3, 충전 알약 정중앙, 자유 배치, 엣지 슬라이더, 13종 모프, AI 알림 관리, 캡처 차단, 인앱 업데이트, XPlayer 숨김, 모양 프리셋·말풍선, 확장 애니메이션 5종)은 그대로입니다. `releases/characters.json` v3 무변경.

---

## v1.3.6 주요 변경 — XPlayer '정밀 감지(사용 정보 접근)' 허용 후에도 아이콘이 남던 버그 수정

사용자 보고: "사라지지 않았다 Xplayer-Video player HD앱에서는" (`v1.3.5` + 정밀 감지 스위치 ON + 시스템 '사용 정보 접근' 허용 후에도 프레임리스 리모컨 아이콘이 XPlayer 세로·음소거 화면에 그대로 남음)

- **원인 1 — 권한 판정**: `hasUsageAccess()`가 `AppOpsManager.unsafeCheckOpNoThrow == MODE_ALLOWED`만 허용으로 봐서, 일부 OEM은 권한을 켜도 `MODE_DEFAULT`를 돌려줘 포그라운드 감지가 한 번도 켜지지 않았습니다. 이제 `MODE_ALLOWED`가 아니어도 `queryUsageStats`가 실제로 비어 있지 않으면 허용으로 인정합니다(5초 캐시, 설정 카드 상태 표시도 같은 판정 공유).
- **원인 2 — 30초 lookback + 시스템 패키지 덮어쓰기 + 폴백 부재**: 조회 창을 **5분**으로 넓히고, 스크린샷(`com.samsung.android.app.smartcapture`)·`com.android.systemui`·키보드·권한 컨트롤러·`android` 등 일시 시스템 오버레이 패키지는 건너뛰어 이전 영상 앱을 덮어쓰지 않습니다. 이벤트가 없으면 `queryUsageStats(INTERVAL_DAILY, 최근 1시간)`의 `lastTimeUsed` 최대(무시 목록·자기 앱 제외)로 폴백합니다. 홈 런처·설정·전화·카메라·GMS는 무시하지 않아 홈/다른 앱으로 가면 바로 풀립니다.
- **원인 3 — 프레임리스 → HIDDEN 전환 방어**: 프레임리스 아이콘을 숨길 때 애니메이터가 취소돼도 `visible == false`면 반드시 `setCharacter(false)` + `View.INVISIBLE` + 창 1×1 축소를 수행하도록 보강(정책은 `IslandVisibilityPolicy`로 분리). 이미 숨김 상태로 다시 들어올 때도 캐릭터를 반드시 제거합니다.
- **분류기 보강**: XPlayer - Video Player HD 변형 패키지(`video.player.hd`, `com.inshot.xplayer`, `hd.video.player`, `com.xplayer.hd` 등)와 키워드 `xplayer`·`hdvideo`·`hdplayer` 추가(음악 화이트리스트 최우선 유지).
- **설정 ⑥ 카드 진단 1줄**: `감지 상태: <앱 이름 (패키지)> · 분류: <VIDEO_ONLY/OTHER/…> · 숨김: <ON/OFF> · 권한: <OK/OFF>` — 앱을 열었다 돌아오면 마지막에 감지된 앱·분류·숨김 여부·권한을 1초마다 바로 확인할 수 있습니다(en/ko/ja).
- **알림 확장 애니메이션 5종 선택**(설정 ⑧ 카드): `스프링`(기본, 기존 탄성) · `슬라이드`(오버슈트 없는 매끈한 감속) · `바운스`(강한 오버슈트) · `아코디언`(높이 먼저 → 가로가 좌우로 펼쳐짐) · `글로우 줌`(0.90→1.0 스케일 + 테두리 빛 번짐). 120Hz `IslandMorphLayout` 모프 위에서 보간·스케일·글로우 커브만 달리하며 `requestLayout` 0회, `expand_anim_style` 로 저장(프리셋 슬롯 포함). **미리보기** 버튼을 누르면 선택한 스타일로 샘플 알림 카드가 바로 펼쳐집니다.
- **모양 프리셋 + 모서리 둥글기 + 테두리 두께**(설정 ⑧ 카드): `타원형 알약`(100%) · `둥근 사각형`(55%) · `직사각형`(0%) · `소프트 카드`(35%) · `말풍선`(45%, 알약/카드 아래 여백에 삼각 꼬리를 배경·테두리와 같은 닫힌 `Path`로 그림). 슬라이더로 모서리 둥글기(%)를 직접 바꾸면 자동으로 `CUSTOM` 전환되며 가로 알약·확장 알림창·세로 엣지에 공통 적용됩니다. 테두리 두께는 `0.0~6.0dp`(기본 1.1dp, `pill_border_width_dp`, 강조 테두리는 1.8배) 실시간 조절.
- **JVM 단위 테스트 50개**(기존 22 + 신규 17 `ForegroundDetectionTest` + 신규 11 `IslandStyleOptionsTest`): 무시 패키지, 5분 이벤트 해석, `queryUsageStats` 폴백, XPlayer 변형 분류, 음악 화이트리스트, 프레임리스→HIDDEN 전환 계획·취소 정리 조건, 모양 프리셋·말풍선 꼬리 기하·테두리 두께·확장 애니메이션 5종 커브.
- 기존 기능(프레임리스 단일 아이콘, 캐릭터팩 v3, 충전 알약 정중앙, 자유 배치, 엣지 슬라이더, 13종 모프, AI 알림 관리, 캡처 차단, 인앱 업데이트)은 그대로입니다. `releases/characters.json` v3 무변경.

---

## v1.3.5 주요 변경 — 가로·세로·음소거 상관없이 모든 영상 앱(XPlayer 포함) 자동 숨김

사용자 요청: "가로영상 재생이던 세로 영상 재생이던 아일랜드가 사라져야하는데 내 휴대폰에 있는 Xplayer- video 앱에서는 사라지지 않았네. 어떤 영상이던 영상 플레이 앱이던 영상을 볼 때는 아일랜드가 사라지게 만들어"

- **원인**: 영상 앱이 정적 화이트리스트(약 40개)뿐이어서 XPlayer(`video.player.videoplayer`)가 빠져 있었고, 세로 재생이라 가로 모드 조건에도 걸리지 않았으며, 음소거·로컬 플레이어를 잡을 다층 감지가 없었습니다.
- **L1 정적 목록 확장**: XPlayer, nPlayer, MPV, Kodi, Nova, KMPlayer, 삼성/제조사 비디오, 갤러리 동영상 등 추가.
- **L2 키워드 휴리스틱**: 패키지명·앱 라벨에 `video/player/movie/cinema/film/vod/tube/gallery/동영상·비디오·영상·動画·映画` 가 있으면 자동 감지(음악·회의·편집·녹화 키워드는 제외). 갤러리·SNS는 재생 신호가 있을 때만 숨김.
- **L3 MediaSession**: `PLAYING/BUFFERING` 이면 볼륨(음소거)·화면 방향(세로)과 무관하게 숨김. 일시정지하면 즉시 복귀.
- **L4 알림 보조 감지**: MediaSession을 등록하지 않는 로컬 플레이어를 위해 활성 알림의 `EXTRA_MEDIA_SESSION` 토큰으로 `MediaController` 재생 상태를 읽거나, 재생류 알림 + `Pause/일시정지/一時停止` 액션일 때 재생 중으로 인정.
- **L7 선택(opt-in) 정밀 감지**: 설정 ⑥ 카드의 **정밀 감지 (사용 정보 접근)** 스위치를 켜고 시스템 설정에서 '사용 정보 접근'을 허용하면, 화면에 떠 있는 영상 전용 앱은 음소거·세로여도 확실히 숨김. 권한이 없으면 L1~L4 + 가로 모드로 자동 폴백.
- **숨김 앱 직접 관리**: 설정 ⑥ 카드에서 검색 가능한 앱 목록으로 **항상 숨김 / 숨김 제외(항상 표시)** 를 체크해 저장(SharedPreferences). 항상 표시가 최우선.
- **음악 전용 앱 보호**: Spotify·YouTube Music·Apple Music·Samsung Music·Melon·FLO·Poweramp·AIMP·SoundCloud·Podcast 등은 어떤 조건에서도 숨기지 않음.
- **JVM 단위 테스트 22개**: `VideoAppClassifierTest`(11) · `VideoPlaybackPolicyTest`(11) — XPlayer·MX·VLC·YouTube·Netflix·TikTok·갤러리 → HIDDEN, 음악 앱 → VISIBLE, 음소거 세로 영상 → HIDDEN, 갤러리 사진 → VISIBLE.
- 기존 기능(프레임리스 단일 아이콘, 캐릭터팩 v3, 충전 알약 정중앙, 자유 배치, 엣지 슬라이더, 13종 모프, AI 알림 관리, 캡처 차단, 인앱 업데이트)은 그대로입니다. `releases/characters.json` v3 무변경.

---

## v1.3.4 주요 변경 — 가로 충전 알약 ⚡ 63% 정중앙 정렬

사용자 요청: "배터리 숫자와 퍼센트가 정중앙이 아니다" (자유 배치 → 화면 중앙에서 충전 알약 표시 시)

- **원인 1 (위로 붙음)**: `compactContent` 크기를 사용자 알약 크기(예: 99×20dp)로 잡았는데, 충전(BATTERY) 알약 프레임은 프로필 사양 **98×32dp** 이라 내용 박스가 프레임 위쪽에 붙어 있었습니다. 이제 내용 박스 크기를 실제 그려지는 프레임 사양(`compactWidthDp × compactHeightDp`)과 일치시켜 세로 정중앙에 놓입니다. 내비게이션(168×28dp)·타이머(64×64dp)·전송(60×60dp)·시스템 이벤트(56×56dp) 등 사양 크기를 쓰는 다른 컴팩트 프로필과, 세로 엣지의 원형(전송·타이머)·정사각(시스템 이벤트) 프레임 높이도 함께 바로잡았습니다.
- **원인 2 (오른쪽 치우침)**: `compactLabel` 이 `INVISIBLE`(가중치 1) 상태라 빈 공간을 차지하며 `compactChargingGroup` 을 오른쪽 끝(`paddingEnd 7dp`)으로 밀었고, `compactPercent` 는 40dp 고정폭에 왼쪽 정렬이라 숫자 길이에 따라 시각적 중심이 달라졌습니다. 충전 모드에서는 라벨을 `GONE` 으로, 내용 박스 좌우 패딩 0dp, `compactChargingGroup` 을 `match_parent` + `gravity="center"`, `compactPercent` 를 `wrap_content` + `gravity="center"` + `includeFontPadding="false"` 로 바꿔 `⚡ 63%` 가 프레임의 정확한 정중앙에 놓입니다.

---

## v1.3.3 주요 변경 — 배경 없는 단일 아이콘 플로팅 (프레임리스 대기 모드)

사용자 요청: "알약안에 캐릭터가 있는데 캐릭터 단일 아이콘으로 만들어 알약안에 캐릭터가 있으니까 촌스러워"

### 1) 배경 없이 캐릭터 아이콘만 단독으로 (`idle_frameless_icon`, 기본 ON)
- 대기(IDLE) 중에는 검정 알약 배경(채움·테두리·글로우·진행률 링)을 완전히 숨기고 **선택한 캐릭터 아이콘만 화면에 떠 있습니다.** 클래식 알약(`PILL`)을 고르면 예전처럼 검정 알약 그대로 유지됩니다.
- `IslandMorphLayout.setMorph(...)` 에 `frameAlpha`(배경 0~1)·`charAlpha`(캐릭터 0~1)를 추가해 모든 전환을 float 보간 + `invalidate()` 만으로 처리(`requestLayout` 0회, 120Hz 유지).
- **밝은 배경용 그림자(`idle_icon_shadow`, 기본 ON)**: 하드웨어 가속에서도 확실히 동작하는 `RadialGradient` 검정 헤일로(반지름 = 아이콘/2 + 7dp, 중심 알파 약 35%, 아래 1.5dp 오프셋)를 아이콘 뒤에 1회 그립니다. 밝은 배경화면의 흰색 아이콘도 또렷하고 어두운 배경에서는 거의 보이지 않습니다.
- 설정 ⑧ "캐릭터 · 대기 모양" 카드에 **배경 없이 아이콘만 표시** 스위치, **아이콘 단독 크기** 슬라이더(**22~56dp**, 기본 **34dp**), **밝은 배경용 그림자** 스위치를 추가했습니다.

### 2) 터치 히트박스 · 위치
- 아이콘이 작아도 손가락으로 쉽게 누르고 0.38초 길게 눌러 옮길 수 있게 **투명 정사각 히트박스 `max(44dp, 아이콘 크기 + 8dp)`** 를 유지합니다(기본 34dp → 44dp).
- 자유 배치는 `(posX, posY)`를 아이콘 중심으로, 좌우 엣지는 화면 가장자리, 카메라는 상단 펀치홀 중앙·`offsetY`에 놓아 이벤트 카드가 떠도 중심이 튀지 않습니다.
- 프레임리스 아이콘을 톡 누르면 블랙 카드가 솟아오르고(미디어가 있으면 미디어 카드), 잠시 후 또는 다시 누르면 다시 접혀 단일 아이콘으로 돌아옵니다.

### 3) 아이콘 ⇄ 블랙 카드 120Hz 모프
- 아이콘 → 카드: 0~35% 구간에서 배경 알파 0→1 로 블랙 카드가 아이콘 위치에서 솟아오르며 크기·라운드가 모프, 캐릭터는 0~30% 구간에 페이드아웃.
- 카드 → 아이콘: 55~100% 구간에서 배경 알파 1→0 으로 "스르륵" 사라지며 캐릭터가 0→1 로 나타납니다. `hideWhenIdle` 숨김/등장도 아이콘이 살짝 작아지며 사라지고 나타납니다.
- 모프 사각형은 창 박스 안에서 `top = (boxH − h)/2` 로 세로 중심을 잡아 아이콘 중심에 머뭅니다(가장자리 근처 자유 배치는 확장 방향으로만 펼침).

### 4) GitHub 캐릭터 팩 v3 (모노크롬 24종 교체·30종)
- `releases/characters.json` **version 3** — 모노크롬 스타일 30종(스마트폰·폴더폰·태블릿·노트북·스마트워치·스마트 안경·옛날 전화기·무전기·카메라·손전등·헤드폰·게임패드·공책·연필·만년필·카세트·모래시계·열쇠·커피·우산·전구·마술봉·에너지 손·로켓·불꽃·왕관·음표·방패·번개·나침반). 앱 ⑧ 카드의 "GitHub에서 캐릭터 업데이트"로 받거나 새 설치 시 자동 캐시됩니다.

---

## v1.3.2 주요 변경 — 대기 캐릭터 16종 · 파란 점 제거 · GitHub 업데이트

### 1) 거슬리는 파란 점 제거 (`show_idle_dot`, 기본 OFF)
- 대기(IDLE) 상태에서 가운데에 떠 있던 파란 점(`vStatusDot`)은 이제 **기본으로 숨김** — 가로 알약은 순수 블랙, 세로 엣지는 깔끔한 검정 바로 남습니다.
- 설정 ⑧ 카드의 **대기 상태 점 표시** 스위치를 켜면 예전처럼 점이 보입니다. 이벤트(음악·배터리·전송·타이머·알림) 화면의 점 표시는 그대로 유지됩니다.

### 2) 대기 캐릭터 · 모양 16종 (순수 Canvas 오리지널, 4×4 그리드 미리보기 선택)
- **PILL**(클래식 알약·순수 블랙), **CAT**, **DOG**, **BUNNY**, **BEAR**, **PANDA**, **OWL**, **PENGUIN**, **BLOB**(젤리), **GHOST**, **ROBOT**, **ALIEN**, **CLOUD**, **STAR**, **MOON**, **HEART** — 외부 리소스·저작권 없는 순수 벡터 드로잉(`IslandCharacters.kt`).
- 설정 ⑧ 카드에서 각 캐릭터를 **실제 Canvas 미리보기 타일**로 한눈에 보고 터치 한 번으로 선택(선택 타일은 강조 테두리 + 미리보기 애니메이션). 선택 즉시 오버레이에 반영됩니다.
- 고유 모션: 고양이 귀·수염 까딱, 강아지 처진 귀·코, 토끼 귀 쫑긋, 곰 숨쉬기, 판다 느린 눈감김, 부엉이 눈동자 좌우, 펭귄 뒤뚱, 젤리 말랑, 유령 둥실, 로봇 바이저 스캔, 외계인 더듬이, 구름 떠다님, 별 반짝, 초승달 흔들림, 하트 두근박동 + 공통 숨쉬기·눈 깜빡임.
- 이벤트(음악·충전·알림 등)가 뜨면 기존 모프 카드/배터리 게이지가 우선하며, 캐릭터는 220ms 페이드로 등장합니다.

### 3) 캐릭터 커스터마이징
- **색상 8색**: 화이트 `#FFFFFF`, 에메랄드 `#10B981`, 스카이블루 `#4DA3FF`, 핑크 `#EC4899`, 옐로 `#F59E0B`, 민트 `#14B8A6`, 라벤더 `#A78BFA`, 레드 `#FF6B6B` (`character_accent`).
- **애니메이션 토글** `character_anim`(기본 ON), **속도** 느리게(0.7×)/보통(1×)/빠르게(1.4×), **저전력 15fps** 옵션(`character_low_power`).
- 성능: 별도 뷰 없이 `IslandMorphLayout.dispatchDraw()` 안에서 직접 드로잉(`requestLayout` 0회). 애니메이션 루프는 IDLE+캐릭터 표시+애니메이션 ON일 때만 30fps(저전력 15fps)로 돌고 이벤트/숨김 시 즉시 중단합니다.

### 4) GitHub 원격 캐릭터 팩 업데이트 (`RemoteCharacterManager.kt`)
- `releases/characters.json` 에서 새 캐릭터를 받아 `filesDir/characters.json` 에 캐시. ⑧ 카드의 **GitHub에서 캐릭터 업데이트** 버튼 + 팩 버전/시각 표시.
- 원격 캐릭터는 SVG `pathData` + 간단 도형(`shapes`)로 정의되고 앱 내장 안전 SVG 파서(`SvgPathParser`)로 렌더링 → 내장 캐릭터와 같은 4열 그리드에 합쳐져 선택·색상·애니메이션이 동일하게 동작합니다.
- 기본 포함 보너스 원격 캐릭터 4종: **COFFEE**(커피잔), **FIRE**(불꽃), **CROWN**(왕관), **MUSIC_NOTE**(음표). 오프라인/오류 시 내장 16종 + 마지막 캐시로 안전 동작.

### 5) GitHub 인앱 앱 업데이트 (`AppUpdateManager.kt`)
- `releases/update.json`(latestVersionCode·latestVersionName·apkUrl·sha256·releasedAt·notes ko/en/ja)을 확인하고, **다운로드 · 설치** 버튼으로 APK를 받아 SHA-256 검증 후 시스템 설치기에 전달합니다.
- `REQUEST_INSTALL_PACKAGES` 권한 + 자체 FileProvider(`UpdateFileProvider`, `res/xml/file_paths.xml` 의 `cacheDir/apk/` 만 노출) 사용. 설치 권한이 없으면 설정 화면으로 안내합니다. 앱 시작 시에도 새 버전이 있을 때만 조용히 1회 확인합니다.

### 6) 확장 방향 자동(중앙 대칭) · 세로 엣지 링 정원 모핑
- 위치 X 비율(posX)에 따라 확장 anchor 자동 결정: `posX < 0.30` 왼쪽 고정(오른쪽으로 펼침) / `posX > 0.70` 오른쪽 고정(왼쪽으로 펼침) / 중앙(0.30~0.70)은 **캐릭터·알약 중심으로 좌우 대칭 확장**(창 x = centerX − 확장폭/2, 좌우 안전 여백 8dp clamp). 세로 엣지 패널을 중앙 근처에 자유 배치한 경우도 동일.
- 세로 엣지에서 `TRANSFER`/`TIMER` 진행 링은 바깥 컨테이너가 **정원(w = h, radius = w/2)** 으로 모핑해 위아래 빈 공간 없이 딱 맞고, `SYSTEM_EVENT` 완료 체크는 정사각 스쿼클로 정리됩니다.

---

## v1.3.1 주요 변경 — 세로 엣지 패널 완전 자유 조절 + 자율성

### 1) 세로 엣지 패널 고정값 해제 (설정 ⑦ "엣지 패널 자유 조절" 카드)
| 항목 | 이전 (v1.3.0 고정/제한) | v1.3.1 자유 조절 |
|---|---|---|
| 엣지 폭(두께) `edge_width_dp` | 상수 **24dp 고정** | **12~56dp** (기본 24dp) 슬라이더 |
| 엣지 길이 `edge_height_dp` | 상수 **104dp** · `max(88dp, 104×scale)` | **60~260dp** (기본 104dp) 슬라이더, 화면 높이 안으로 clamp |
| 가장자리 여백 `edge_margin_dp` | **0dp 고정** | **0~24dp** (기본 0dp) |
| 모서리 둥글기 `corner_radius_pct` | 항상 완전 알약(폭/2) | **0~100%** (기본 100% 알약 ↔ 0% 직각) — 가로 알약·엣지·확장 카드 모두 적용 |
| 투명도 `pill_alpha_pct` | **100% 고정** | **35~100%** (기본 100%) |
- 모든 슬라이더는 바꾸는 즉시 오버레이에 실시간 반영(같은 카테고리면 `setMorph()`+`invalidate()`만). **기본값 복원** 버튼 포함.
- 폭이 아주 얇아도 터치 영역은 화면 안쪽으로 최소 36dp 확보.
- **반응형 내부 요소**: 폭 ≥30dp 전체 표시(`70%`) · 20~29dp `%` 생략·초소형 폰트(`70`) · <20dp 숫자·재생 버튼 숨김(점·축소 아트·축소 파형만).
- **이벤트 모프 확장**: 세로 엣지 패널에서 배터리·전송·타이머·알림 같은 이벤트가 표시되면 폭이 +12dp(최소 36dp)로 **탄성 있게 살짝 두꺼워졌다가**(`IslandMorphLayout` 120Hz 모프, `requestLayout` 없음) 이벤트가 끝나면 원래 슬림 두께로 매끄럽게 수축합니다.

### 2) 5칸 세로 배터리 게이지 + 배터리 상태 카드 (실제 휴대폰 배터리와 1:1)
- **세로 엣지 패널 `BATTERY`**: 흰색 아웃라인 세로 배터리(상단 단자 캡) 안에 5개의 라운드 가로 칸이 아래→위로 채워지고, 바로 아래에 퍼센트 숫자(`73%`)가 표시됩니다. 잔량은 `BatteryManager`/`BatteryReceiver`의 실제 휴대폰 배터리 퍼센트와 항상 같습니다. 21% 이상 초록 `#22C55E`, 20% 이하 빨강 `#EF4444`. 충전 중에는 칸이 물결 펄스로 차오릅니다.
- **배터리 상태 알약을 터치하면 확장**: 큰 배터리 카드(`BatteryCardView`)에 가로형 흰색 아웃라인 배터리(오른쪽 단자 캡) + 왼쪽→오른쪽으로 채워지는 세로 칸 10개(실제 잔량에 1:1 비례, 부분 칸 포함) + 큰 퍼센트 + 충전 상태(충전 중/사용 중/완충)가 표시됩니다. 저전력은 빨간 칸, 충전 중에는 다음 칸이 부드럽게 점멸합니다.
- 모프 프로필 미리보기의 배터리 단계도 더미 값 대신 **실제 현재 배터리 퍼센트**를 사용합니다.

### 3) 진행률 링/보더 버그 수정
- v1.3.0에서 세로 엣지 패널(`w ≠ h`)에도 `drawRoundRect` 진행 스윕을 그려 **세로로 늘어난 긴 타원/가운데 가로지름 선**이 보이던 버그를 수정했습니다.
  - 세로로 긴 엣지 패널(`h > w×1.25`): `min(w,h)` 지름의 **정사각형 정원 링**(`drawArc`)을 중앙에 그림 → `TIMER`·`TRANSFER`의 원형 링이 왜곡 없이 유지됩니다.
  - 가로 알약·정사각 스쿼클: 둥근 사각형 `Path`를 `PathMeasure.getSegment`로 progress 비율만큼 잘라 **외곽을 따라 도는 border progress**로 표시합니다.
  - 배터리는 5칸 게이지가 진행률을 담당하므로 외곽 링을 끕니다.
- 배터리 % 텍스트가 패널 폭 밖으로 잘리던 문제도 고정 폭 + 폭 구간별 `%` 생략/폰트 축소로 해결했습니다.

### 4) 추가 자율성 (3자 의논 채택 3종)
- **유휴 자동 반투명 `idle_auto_dim`** (기본 OFF): 5초 무조작 시 설정 투명도의 45%로 흐려지고, 터치·알림·재생 변화 시 즉시 복귀.
- **나만의 프리셋 슬롯 1·2**: 현재 배치·폭·길이·여백·모서리·투명도·두께·스케일·방향을 슬롯에 저장/불러오기.
- **테두리 글로우 강조 `border_glow`** (기본 OFF): 알약·엣지 외곽을 프로필 강조색으로 은은하게 발광.
- (3자 의논에서 엣지 스와이프는 롱프레스 드래그와의 터치 충돌 위험으로 v1.3.1 보류)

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
   ├─ build.gradle.kts                  # com.jihoon.dynamicisland, minSdk 33, targetSdk 35, versionName 1.3.2 (versionCode 7)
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
      │  ├─ BatteryGaugeView.kt         # v1.3.1: 세로 엣지 패널 5칸 배터리 게이지
      │  ├─ BatteryCardView.kt          # v1.3.1: 배터리 터치 확장 카드 (가로 10칸 + % + 상태)
│  ├─ IslandCharacters.kt         # v1.3.2: 내장 16종 Canvas 캐릭터·8색 팔레트·SVG path 파서·미리보기 뷰
│  ├─ RemoteCharacterManager.kt   # v1.3.2: GitHub characters.json 원격 캐릭터 팩·캐시
│  ├─ RemoteLanguageManager.kt    # v1.3.9: GitHub languages.json 원격 언어 팩·캐시·tr() 폴백
│  ├─ AppLocalePolicy.kt / AppLocale.kt # v1.3.9: 인앱 언어 정책(system+8개 언어)·attachBaseContext 래핑
│  ├─ MediaCardPolicy.kt          # v1.3.9: 음악 카드 1줄/2줄 반응형 메트릭(MediaCardBook)
│  ├─ AppUpdateManager.kt         # v1.3.2: GitHub update.json 인앱 업데이트·APK 다운로드·SHA-256
│  ├─ UpdateFileProvider.kt       # v1.3.2: 외부 라이브러리 없는 최소 FileProvider (cacheDir/apk/)
      │  ├─ IslandModels.kt             # MediaInfo, NotifInfo, IslandColors, NotifBrand
      │  └─ Utils.kt                    # dp 변환, Drawable→Bitmap
      └─ res/
         ├─ layout/activity_main.xml, island_overlay.xml
         ├─ drawable/… (아이콘·버튼·카드 배경)
         ├─ xml/file_paths.xml          # v1.3.2: 업데이트 APK 노출 경로
         ├─ values/strings.xml          # 영어(기본)
         ├─ values-ko/strings.xml       # 한국어
         ├─ values-ja/strings.xml       # 일본어
         ├─ values-fil|my|vi|ru|es/strings.xml # v1.3.9: Filipino·버마어·베트남어·러시아어·스페인어
```

## 빌드 방법

```bash
# GitHub Actions (자동): main 브랜치에 push 하면 .github/workflows/build-apk.yml 이 실행됩니다.
# 로컬에서 직접 빌드하려면 (Java 17 + Gradle 8.10.2)
gradle assembleDebug
```
