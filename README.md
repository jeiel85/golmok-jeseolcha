<img src="docs/icon.webp" width="112" align="right" alt="골목 제설차 아이콘">

# 골목 제설차 — 제설차 액션 게임

제설차를 몰아 마을 길에 쌓인 눈을 밀어내는 게임입니다. 눈은 그림이 아니라 진짜로 밀리고, 삽날 앞에 쌓이고, 옆으로 흘러 둑이 됩니다. 붉은 눈금까지 치우면 마을버스가 그 길로 지나갑니다.

**[소개 페이지](https://jeiel85.github.io/golmok-jeseolcha/)** · [Play 비공개 테스트 참여](https://play.google.com/apps/testing/com.jeiel85.nungil)([테스터 그룹](https://groups.google.com/g/sitdory-tester) 가입 후) · [개인정보처리방침](https://jeiel85.github.io/nungil/privacy.html)

| 영어 이름 | 장르 | 기기 | 기술 | 상태 |
|---|---|---|---|---|
| Alley Snowplow | 제설차 액션 게임 | Android 8.0 이상 | Kotlin · libGDX | Google Play 비공개 테스트 |

- 패키지: `com.jeiel85.nungil` (디버그는 `.debug`). Google Play 비공개 테스트에 올립니다([docs/PLAY_RELEASE.md](docs/PLAY_RELEASE.md)). GitHub에는 소스만 있고 APK는 내지 않습니다.
- 이름은 0.3.2까지 "눈길"이었습니다(같은 이름의 앱 상표가 있어 0.3.3에서 바꿈). 저장소 이름도 `nungil`에서 `golmok-jeseolcha`로 맞췄고, 패키지 이름만 그대로입니다.
- 0.2.1까지는 통나무를 밀어 썰매를 내보내는 퍼즐이었습니다. 0.3.0에서 규칙·그림·소리·엔진을 모두 새로 만들었습니다([docs/DECISIONS.md](docs/DECISIONS.md)).

![화면](docs/screens.jpg)

## 놀이

- **끌면 달립니다**: 화면 아무 데나 누르고 가고 싶은 쪽으로 끕니다. 차는 멈추지 않고, 손을 떼어도 가던 쪽으로 갑니다. 첫 손길 전에는 시계가 서 있습니다.
- **눈은 어디론가 갑니다**: 삽날에 쌓이면 무거워 느려지고, 옆으로 흘러 둑이 됩니다. 마당·물·화면 끝으로 털어 내면 가벼워집니다. 길 위로 되밀면 다시 치워야 합니다.
- **버스**: 길의 눈을 목표만큼 치우면 버스를 보낼 수 있습니다. 바로 보내면 남은 시간이 점수가 되고, 더 치우면 그만큼 점수가 붙습니다.
- **끊지 않고 밀면** 점수가 다섯 곱절까지 뛰고, 치운 만큼 터보가 차서 몇 초 동안 넓고 빠르게 휩씁니다.
- **부품 12가지**: 골목을 뚫을 때마다 셋 가운데 하나를 답니다. 넓은 삽날, 옆에서 따라오는 꼬마 제설차, 눈을 먹는 눈덩이, 불대포….
- **길에 있는 것**: 받으면 엽전과 시간이 나오는 눈사람, 밀려나는 세워 둔 차, 미끄러운 빙판, 눈 밑의 엽전.
- **날씨**: 넷째 골목부터 눈보라, 꽁꽁 언 골목, 출근길, 눈사람 잔치가 섞여 옵니다. 다음 골목의 날씨는 부품을 고를 때 미리 보입니다.
- 뒤 골목일수록 눈이 깊고 목표가 높습니다. 시간이 다하면 끝나며, 광고를 보고(광고를 없앤 사람은 바로) 한 번 15초를 더 밀 수 있습니다.
- **차고**에서 엽전으로 탈것 6대를 사고, 정비 5종을 올립니다.
- **과제** 30개가 셋씩 걸립니다. 놀던 중에 끝내면 바로 보상을 받고, 새 과제는 그 판이 끝난 뒤에 옵니다.

## 구조

규칙과 화면을 나눈 두 층입니다. 화면은 규칙(`Run`)이 내놓는 사건(`Event`)과 눈의 높이만 읽어 그림·소리·진동으로 보여 줍니다. 규칙은 화면 없이 시험하고, 봇이 화면 없이 수백 번 몰 수 있습니다. 안드로이드에 관한 것은 `Host`·`Trade` 인터페이스 너머에 있어, 같은 게임이 PC 창에서도 그대로 돌고 그 창에서 화면을 찍습니다.

| 모듈 / 꾸러미 | 책임 |
| --- | --- |
| `game` `core/Rules.kt` | 균형을 정하는 숫자, 부품과 골목 지도의 목록 |
| `game` `core/Street.kt` | 골목 하나: 84×140칸의 눈 높이, 밀기·녹이기·무너지기, 버스가 갈 길 |
| `game` `core/Run.kt` | 한 번 몰기: 차의 움직임, 부품, 부딪힘, 점수와 터보, 버스와 끝 |
| `game` `core/Save.kt`, `Breaks.kt` | 몬 뒤에 남는 것(기록·엽전·정비·탈것) / 전면 광고 간격 |
| `game` `core/Goals.kt` | 과제 목록과 세는 법, 놀이를 지켜보며 세기(`Watch`) |
| `game` `core/Bots.kt` | 솜씨가 다른 손 셋으로 균형 재기 |
| `game` `view/Game.kt` | 어느 화면이 떠 있는지와 그 단추들, 저장 |
| `game` `view/Town.kt`, `Bits.kt` | 골목의 모습과 손맛(차·집·버스, 멈춤·흔들림·엔진 소리), 튀는 눈과 조각과 글자 |
| `assets/shader/snow.frag` | 눈 높이를 뜯어 겹친 종이처럼 칠하기(층, 찢긴 가장자리, 그림자) |
| `game` `view/Tasks.kt` | 과제 줄과, 끝냈을 때 내려오는 알림 |
| `game` `view/Ui.kt`, `Kit.kt`, `Ears.kt`, `Words.kt` | 단추와 판 / 그림·글자·도형 / 소리와 음악 / 이름과 설명 |
| `app` | 안드로이드 껍데기, 광고(`shop/Ads.kt`)와 결제(`shop/Shop.kt`) |
| `desktop` | PC 창, 스스로 모는 모습과 모든 화면을 찍는 도구 |

저장(`plow` SharedPreferences)은 `save`(`2;최고 점수;최고 골목;몬 횟수;엽전;정비…;탈것…;타는 차`), `run`(하던 판), `goals`(`1;끝냈는지…;걸린 셋;얼마나 했는지`), `sound`, `music`, `feel`입니다. 광고를 없앴는지는 전부터 쓰던 `play`의 `noads`에 그대로 있습니다. 0.2.1까지의 눈길 기록은 규칙이 달라 이어 쓰지 않습니다.

## 만들고 확인하기

```powershell
.\gradlew.bat :game:test                       # 규칙과 저장, 솜씨 순서(아무 데나 < 조금 봄 < 잘 봄)
.\gradlew.bat :desktop:play                    # PC 창에서 해 보기
.\gradlew.bat :app:assembleDebug
```

- `tools/film.sh <seed> <부터> <까지> <간격> [몇째 골목]`, `tools/film.sh pages`: 창 없이 찍어 `build/film/sheet.jpg`로 모읍니다. 먼저 `:desktop:path`를 빌드합니다.
- `.\gradlew.bat :desktop:play --args="monkey <seed> <분>"`: 창 없이 아무 단추나 누르고 아무 데나 끌며 그만큼 논 뒤, 멈추거나 없는 소리를 찾거나 누를 것이 없어지면 마지막에 한 일과 함께 오류로 끝납니다.
- `tools/play.py`: 에뮬레이터에서 처음부터 끝까지 눌러 봅니다. GitHub Actions `check`가 디버그판과 배포판을 나눠 돌립니다. adb로 끄는 손은 너무 느려, 핸들이 듣는지 본 뒤에는 디버그판에 스스로 몰라고 시킵니다(`--ez drive true`).
- 그림: `art/STYLE.md`가 기준이고 `art/new/`가 원본입니다(이미지 생성 도구로 그림). `tools/art.py`가 오려 `assets/gfx`에 넣고, `tools/paper.py`가 단추·판의 종이와 눈 결, 종이로 오린 제목을 만듭니다.
- 소리: `tools/sound.py`가 전부 합성합니다(눈, 엔진, 삽날, 경적, 아코디언·튜바·클라리넷. 녹음이나 외부 음원 없음).
- 글꼴: Black Han Sans, Pretendard의 일부(SIL OFL 1.1, `assets/fonts/OFL-*.txt`).

광고는 Google의 시험용 ID라 수익이 없고, `remove_ads` 상품은 아직 등록하지 않았습니다. 진짜로 켜기 전에 할 일은 [BACKLOG.md](BACKLOG.md)에 있습니다.
