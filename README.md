# 퀵서치 (KskSearch)

성국님 전용 **초고속 통합 검색** 안드로이드 앱입니다.
앱을 열면 **검색창에 커서가 잡히고 키보드가 바로 올라오며**, 글자를 칠 때마다
**메모리에 상주하는 색인**을 단 1회 패스로 훑어 **1~5ms** 안에 결과를 보여 줍니다.

> **v1.1.2 (versionCode 4)** — 인메모리 검색 엔진 · 한글 초성 검색 · 하단 검색창 · 결과 구분 아이콘 · 크롬 구글 검색 버튼 · 연락처 카카오톡 버튼

한 곳에서 찾는 것:

| 섹션 | 내용 |
|---|---|
| 전화·문자 | 숫자를 입력하면 연락처 · 통화기록 · 문자를 먼저 보여 주고, 카드에서 바로 **전화 / 문자 / 카톡** |
| 노션 | Integration에 공유된 페이지 제목 (최근성 + 조회수 점수로 상위 3개, `전체 보기 (N건)`으로 확장) |
| 드라이브 | 구글 드라이브 파일 이름 · 링크 (로컬 캐시라 로컬 파일과 같은 속도) |
| 파일 | 기기 안 모든 파일 이름 · 경로 (탭하면 바로 열기) |
| 연락처/문자/통화 | 일반 낱말 검색에서도 함께 검색 |

### v1.1.2에서 달라진 점

1. **연락처 카톡 버튼** — 연락처 결과 카드의 전화 · 문자 버튼 오른쪽에 노란 말풍선(카톡) 버튼을 달았습니다.
   - 카톡에 연동된 친구는 **해당 친구와의 채팅방이 바로 열립니다.**
     (색인할 때 `ContactsContract.Data`의 카톡 MIMETYPE 행을 찾아 그 data URI를 함께 저장해 둡니다.)
   - 카톡에 연동되지 않은 연락처는 **이름을 클립보드에 복사하고 카카오톡을 실행**합니다.
     "'김성국' 복사됨 · 카톡에서 붙여넣으세요" 안내가 뜨고, 카톡 친구 검색창에 붙여넣으면 됩니다.
2. **업그레이드 직후 자동 재색인** — v1.1.1까지의 연락처 색인에는 카톡 연동 정보가 없어서,
   앱을 처음 열 때 기기 색인을 **한 번만** 다시 돌려 카톡 연동 URI를 채웁니다.

### v1.1.1에서 달라진 점

1. **초성 검색 버그 수정** — 검색어 파서가 NFKC 정규화를 하면서 호환 자모 `ㄱ`(U+3131)을 조합용 자모 `ᄀ`(U+1100)으로 바꿔 버려, 색인의 초성 문자열(`ㄱㅅㄱ`)과 한 글자도 맞지 않아 초성 검색이 전혀 되지 않았습니다.
   `Chosung.toChosung()` 이 조합용 자모를 호환 자모로 통일하도록 고쳐 `ㄱㅅㄱ`·`김ㅅㄱ`·`ㄱ ㅅㄱ` 모두 정상 동작합니다.
2. **크롬 구글 검색 버튼** — 검색바 오른쪽 `G` 버튼을 누르면 입력한 검색어로 구글을 엽니다(크롬 우선, 없으면 기본 브라우저).
   검색어가 있으면 오렌지 원으로 강조되고, 비어 있으면 흐리게 표시되며 안내만 뜹니다.

### v1.1에서 달라진 점

1. **인메모리 검색 엔진** — 앱 시작 시(그리고 색인이 바뀔 때) `entries`+`stats`를 백그라운드로 메모리에 올려 두고,
   검색은 그 배열을 **한 번만** 훑습니다. kind마다 따로 DB를 조회하던 12회 질의가 사라졌습니다. SQLite는 WAL 모드로 엽니다.
2. **초성 검색** — 연락처 이름 · 노션 제목 · 드라이브 파일명에 초성 문자열을 함께 보관해 `ㄱㅅㄱ`·`김ㅅㄱ` 모두 즉시 찾힙니다.
3. **검색창 하단 배치** — 검색창이 키보드 바로 위에 붙고, 키보드를 내리면 화면 최하단으로 내려갑니다.
4. **첫 화면 정리** — 검색어가 비면 색인 현황·최근 검색 없이 다크 배경과 검색창만 보입니다(색인·동기화는 설정에서).
5. **결과 구분 아이콘** — 노션 / 드라이브 / 연락처 / 파일 / 문자 / 통화를 섹션 머리와 카드 왼쪽 아이콘으로 구분합니다.
6. **글자 크기 4~5sp 축소** — 한 화면에 더 많은 결과가 들어갑니다(최소 10sp 유지).


---

## 1. APK 만들기 — PC에 안드로이드 스튜디오 없이

이 폴더를 그대로 GitHub 저장소에 올리면, GitHub 서버가 APK를 만들어 줍니다.

1. GitHub에서 새 저장소를 만듭니다 (Public / Private 모두 가능).
2. 이 폴더 **안의 내용 전체**(`app/`, `gradle/`, `.github/`, `gradlew`, `build.gradle.kts` …)를 저장소 루트에 올립니다.
   - 웹에서 올릴 때: `Add file → Upload files` 로 폴더째 끌어다 놓으면 됩니다.
   - `.github` 폴더가 빠지면 자동 빌드가 돌지 않으니 꼭 포함하세요. (숨김 폴더라 업로드가 안 되면 GitHub Desktop 사용)
3. `main` 브랜치에 올리는 순간 **Actions** 탭에서 `Build APK` 가 자동으로 시작됩니다.
   (자동이 안 되면 Actions → Build APK → `Run workflow`)
4. 5~10분 뒤 Actions 실행 화면 아래 **Artifacts** 에서 `app-debug-apk` 를 내려받습니다.
   압축을 풀면 `app-debug.apk` 가 나옵니다.
5. 휴대폰으로 옮겨 설치합니다. 처음에는 "출처를 알 수 없는 앱 설치 허용"을 켜야 합니다.

> 빌드 설정: JDK 17 · Android SDK 34 · Gradle 8.7 · AGP 8.5.2 · Kotlin 2.0.21 · Compose BOM 2024.09.02
> `./gradlew assembleDebug` 로 만들어지고, 산출물은 `app/build/outputs/apk/debug/app-debug.apk` 입니다.

로컬(안드로이드 스튜디오가 있는 PC)에서 빌드하려면:

```bash
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

---

## 2. 설치 후 첫 설정 (3분)

앱 왼쪽 위 **톱니바퀴(설정)** 에서 순서대로:

1. **모든 파일 접근** → `설정 열기` → 퀵서치 → "모든 파일 관리 허용" 켜기
2. **연락처 · 통화기록 · 문자** → `권한 요청` → 모두 허용
3. 검색 화면으로 돌아와 **기기 색인 / 파일** 칩을 차례로 누릅니다.
   - 파일이 많으면 처음 한 번은 10~60초 걸립니다. 이후에는 바뀐 것만 다시 읽습니다.
4. (선택) **노션** 토큰, **드라이브** 토큰을 넣고 동기화합니다.

설정 → **색인 현황** 에 종류별 건수와 마지막 동기화 시각이 표시됩니다.

---

## 3. 실행 진입 4가지

### ① 앱 아이콘
홈 화면/앱 서랍의 **퀵서치** 아이콘.

### ② 홈 화면 1×1 위젯
홈 화면 빈 곳 길게 누르기 → **위젯** → 퀵서치 → `검색` 위젯을 끌어다 놓기.
누르면 곧바로 검색창 + 키보드가 뜹니다.

### ③ 상단 퀵 세팅 타일
화면 위에서 두 번 내리기 → 연필(편집) → **초고속 검색** 타일을 끌어다 놓기.
타일을 누르면 검색이 열립니다.

### ④ 갤럭시 One Hand Operation+ 제스처 (가장 빠름)
1. **One Hand Operation+** 앱 실행 → 사용할 핸들(왼쪽/오른쪽) 선택 → **제스처 추가**
2. 동작 목록에서 **앱 실행** 을 고르고 **퀵서치** 를 선택
   - 앱 목록에 안 보이면 **바로가기(Shortcuts)** 목록에서 **빠른 검색** 을 고르세요.
     (`res/xml/shortcuts.xml` 에 정적 바로가기로 등록돼 있습니다)
3. 이제 화면 어디서든 핸들을 밀면 투명 오버레이처럼 검색창이 올라옵니다.
   - 배경이 비치는 오버레이 테마(`Theme.KskSearch.Overlay`) + `stateAlwaysVisible|adjustResize` 라서
     앱을 닫지 않고 그 위에서 바로 검색합니다.

다른 제스처 앱(Edge Gestures, Gesture Control 등)에서도 **액티비티 직접 실행** 대상으로
`com.ksk.quicksearch/.SearchActivity` 를 지정하면 동일하게 동작합니다.

---

## 4. 노션 연동

1. <https://www.notion.so/my-integrations> → **New integration** → 이름/워크스페이스 선택 → **Save**
2. **Internal Integration Secret** (`secret_…` 또는 `ntn_…`) 복사
3. 노션에서 검색하고 싶은 페이지(또는 상위 페이지) → `•••` → **Connections / 연결** → 방금 만든 integration 추가
   - 상위 페이지에 연결하면 그 아래 하위 페이지도 검색 API에 포함됩니다.
4. 앱 설정 → **노션** 에 토큰 붙여 넣기 → `저장 후 동기화`

검색 결과 상위 3개는 다음 점수로 정렬합니다.

```
score = 0.6 × 최근성(마지막 수정 후 14일 반감) + 0.4 × 조회빈도(10회에서 1.0)
```

조회빈도는 결과 카드를 눌러 열 때마다 로컬 DB에 쌓입니다(재동기화해도 유지).

## 5. 구글 드라이브 연동

가장 간단한 방법은 **access token**(1시간 유효)을 넣는 것이고,
계속 쓰려면 **refresh token + Client ID/Secret** 을 넣어 두면 앱이 자동으로 갱신합니다.

1. <https://console.cloud.google.com> → 프로젝트 만들기 → **API 및 서비스 → 라이브러리** → *Google Drive API* 사용 설정
2. **사용자 인증 정보 → 사용자 인증 정보 만들기 → OAuth 클라이언트 ID**
   - 유형: **데스크톱 앱** → 생성 후 **클라이언트 ID / 보안 비밀** 복사
3. OAuth 동의 화면에서 본인 계정을 **테스트 사용자**로 추가
4. <https://developers.google.com/oauthplayground> 접속
   - 오른쪽 위 톱니바퀴 → `Use your own OAuth credentials` 체크 → Client ID/Secret 입력
   - 왼쪽에서 `Drive API v3` → `https://www.googleapis.com/auth/drive.readonly` 선택 → **Authorize APIs**
   - 로그인 후 **Exchange authorization code for tokens** → `refresh_token` 복사
5. 앱 설정 → **구글 드라이브** 에 refresh token · Client ID · Client Secret 입력 → `저장 후 드라이브 동기화`

> 드라이브는 **파일 이름·종류·수정일·링크만** 받아 로컬 FTS에 저장합니다(본문은 받지 않음).
> 내 드라이브 + 공유 드라이브를 함께 가져옵니다. 항목을 누르면 브라우저/드라이브 앱으로 열립니다.

---

## 6. 디자인 기준

`raw_ref_43398.jpg`(뉴스 카드 UI)의 색을 그대로 옮겼습니다.

| 요소 | 값 |
|---|---|
| 배경 | `#121212` |
| 카드 | `#1E1E1E`, 모서리 `18dp`, 여유 있는 패딩 |
| 보조 버튼/칩 | `#2C2C2C` |
| 포인트(오렌지) | `#D84315` — 섹션 소제목, `•` 머리기호, `전체 보기` 필 버튼 |
| 본문 | `#F2F2F2`, 15~16sp, 줄간격 1.5 |
| 보조 메타 | `#9E9E9E`, 12~13sp |
| 폰트 | **페이퍼로지 Regular(400) 1종** 내장 (`app/src/main/res/font/paperlogy_regular.ttf`) |

폰트는 공식 배포본(Freesentation / fonts-archive)의 `Paperlogy-4Regular.ttf` 원본 TTF이며,
SIL Open Font License 1.1 로 배포됩니다. 전문은 `licenses/Paperlogy-OFL.txt` 참고.

---

## 7. 구조

```
app/src/main/java/com/ksk/quicksearch/
├── QuickSearchApp.kt          앱 시작: DB 예열 + 6시간 주기 동기화 예약
├── SearchActivity.kt          검색 화면(투명 오버레이), 포커스+키보드 자동
├── SettingsActivity.kt        설정
├── core/
│   ├── Kind.kt                종류 상수/라벨
│   ├── Formatters.kt          날짜·용량·MIME 표기
│   ├── Permissions.kt         권한 확인/설정 이동
│   ├── Openers.kt             전화·문자·URL·파일 열기(FileProvider) · 크롬 구글 검색
│   └── Prefs.kt               DataStore(토큰 저장)
├── data/
│   ├── Sql.kt                 스키마·쿼리 전문
│   ├── SearchDatabase.kt      FTS5/FTS4 + 트리거 + 통계
│   └── Hit.kt                 결과/섹션 모델
├── search/
│   ├── SearchQueryParser.kt   토큰화 · 특수문자 이스케이프 · 전화 감지
│   ├── QueryMatcher.kt        검색어 토큰 → 초성 변환 · 색인 대조 규칙
│   └── SearchEngine.kt        섹션 조합 · 노션 점수
├── index/
│   ├── DeviceIndexer.kt       연락처 · 통화기록 · 문자
│   └── FileIndexer.kt         MediaStore + 저장소 직접 탐색
├── net/
│   ├── HttpJson.kt            HttpURLConnection + org.json
│   ├── NotionClient.kt        노션 검색 API(페이지 목록)
│   └── DriveClient.kt         드라이브 files.list + 토큰 갱신
├── sync/
│   ├── SyncEngine.kt          동기화 실행(공용)
│   ├── Workers.kt             WorkManager 주기 작업
│   └── BootReceiver.kt        재부팅 후 재예약
├── widget/SearchWidgetProvider.kt   1×1 위젯
├── tile/SearchTileService.kt        퀵세팅 타일
└── ui/                        Compose 화면(검색/설정/컴포넌트/테마)
```

### 검색이 빠른 이유

- **앱 시작 시 DB 예열** — `Application.onCreate` 에서 DB를 미리 열어 첫 입력 지연을 없앱니다.
- **FTS5 역색인 + 접두어 AND 검색** — `MATCH '토큰1* AND 토큰2*'`. 모든 토큰이 들어간 항목만 남습니다.
- **메모리 프리로드** — 최근 검색 결과 24개를 LRU로 메모리에 유지(한 글자 지웠다 다시 치면 0ms대), 색인이 갱신되면 캐시를 즉시 비웁니다. `Cursor`는 바로 `List`로 읽고 섹션별 60건까지만 조회합니다.
- **한 번의 입력 = 한 번의 스레드 작업** — 입력이 바뀌면 이전 작업은 `LaunchedEffect`가 취소합니다(15ms 코얼레싱).
- **네트워크 없음** — 노션·드라이브도 로컬 캐시를 조회합니다. 검색 중 네트워크를 타지 않습니다.
- **결과 하단에 `FTS5 · 12ms · 색인 12,345건`** 표시로 실제 속도를 확인할 수 있습니다.

### 데이터베이스

- `entries` : kind + source_key 유일, 제목/부제/본문/참조
- `search_index` : FTS5(`unicode61`), 없으면 자동으로 FTS4로 대체
- `stats` : 클릭/조회 횟수 · 마지막 사용 (재색인에도 유지)
- `meta` : 엔진 종류, 마지막 동기화 시각, 건수

트리거(`entries_ai/ad/au`)가 `entries` 변경을 FTS에 자동 반영합니다.
부분일치가 필요할 때(예: "안내"로 "입주안내" 찾기)는 FTS 결과가 비었을 때만 `LIKE`로 한 번 더 조회합니다.

---

## 8. 알아 둘 점 / 한계

- **문자**는 기기에 저장된 SMS만 검색합니다(통신사 서버·카카오톡 등은 아님).
- **모든 파일 접근**은 Google Play 정책상 스토어 배포가 제한되는 권한입니다. 이 앱은 사이드로딩 전용입니다.
- 노션은 **Integration에 공유된 페이지만** 나옵니다. 공유하지 않은 페이지는 API 자체가 볼 수 없습니다.
- 드라이브 access token은 1시간이면 만료됩니다. 계속 쓰려면 refresh token을 넣어 두세요.
- 파일 색인은 최대 8만 건까지 잡습니다(그 이상은 `FileIndexer.MAX_FILES` 조정).
- 6시간마다 노션·드라이브·기기 색인을 자동 갱신합니다. **파일 전체 스캔은 배터리 때문에 수동**입니다.
- 앱 안 어디에도 검색어·본문을 외부로 보내지 않습니다. 노션/드라이브 요청은 제목·링크 목록만 받아옵니다.

## 9. 문제 해결

| 증상 | 확인 |
|---|---|
| Actions에서 빌드 실패 | Actions 로그의 첫 `error:` 확인. `.github` 폴더가 저장소에 올라갔는지, `gradle/wrapper/gradle-wrapper.jar` 가 포함됐는지 확인 |
| 키보드가 안 올라옴 | 설정 → 앱 → 퀵서치 → 기본 설정에서 "키보드 자동 표시" 관련 옵션 확인. 일부 제스처 앱은 액티비티를 백그라운드로 띄워 키보드가 막힐 수 있습니다(그때는 타일/아이콘 사용) |
| 파일이 안 나옴 | 설정에서 "모든 파일 관리 허용"이 켜져 있는지 → 검색 화면 "파일" 칩으로 재색인 |
| 노션 0건 | 토큰 오타, Integration에 페이지 **Connect** 누락, 워크스페이스 불일치 확인 |
| 드라이브 401 | access token 만료 → refresh token 방식으로 바꾸기 |

## 10. 라이선스

- 앱 코드: 성국님 개인용 (자유롭게 수정)
- 페이퍼로지 폰트: SIL Open Font License 1.1 (`licenses/Paperlogy-OFL.txt`)
