# Universal Timer

카운트다운과 스톱워치를 모두, 팀, 플레이어 한 명에게 보여주는 Fabric 모드 (Minecraft 1.21.1)

![HUD](docs/hud.png)

![타이머 창](docs/window.png)

[Universal Config](https://github.com/playverse-studio/universal-config), [Universal Nickname](https://github.com/playverse-studio/universal-nickname), Fabric Language Kotlin이 필요합니다.

| 함께 설치하면 | 생기는 기능 |
|---|---|
| [Universal Window](https://github.com/playverse-studio/universal-window) | 타이머 창 (`J` 키나 `/timers`) |
| [Universal Team](https://github.com/playverse-studio/universal-team) | 팀 타이머. 팀 색으로 보이고, 팀을 삭제하면 같이 사라짐 |
| [Universal Mission](https://github.com/playverse-studio/universal-mission) | 미션 보상으로 시간을 늘리거나 줄이는 `TIMER` |

- 타이머는 실제 시간으로 흐릅니다. 서버가 느려져도 늦어지지 않고, 싱글플레이를 일시정지하면 멈춥니다.
- 월드에 저장되고, 서버를 다시 켜면 멈췄던 시간부터 이어집니다.
- HUD에는 시작한 타이머만 보입니다. 끝나기 직전 몇 초는 화면 가운데에 크게 나옵니다.

## 명령어

`/timers` 대신 `/타이머`도 쓸 수 있습니다.

| 명령어 | 설명 |
|---|---|
| `/timers` | 타이머 창 열기. 창을 쓸 수 없으면 목록 |
| `/timers list` | 목록 |

관리자(권한 레벨 2) 전용

| 명령어 | 설명 |
|---|---|
| `/timers create <ID> <시간> <이름>` | 카운트다운 만들기. 시간은 `90`, `5m`, `1m30s`, `1h`처럼 씀 |
| `/timers stopwatch <ID> <이름>` | 스톱워치 만들기 |
| `/timers start\|pause\|reset\|restart\|remove <ID>` | 시작(이어서 시작), 일시정지, 초기화, 처음부터 시작, 삭제 |
| `/timers add <ID> <시간>` | 시간 추가. `-30s`처럼 쓰면 줄어듦 |
| `/timers audience <ID> everyone\|team <팀>\|player <플레이어>` | 볼 사람 바꾸기 |

## 설정

[Universal Config](https://github.com/playverse-studio/universal-config)의 설정 창에서 바꿉니다. 모두 내 설정입니다.

| 항목 | 설명 |
|---|---|
| `hud.enabled`, `hud.position`, `hud.size` | HUD 표시, 위치(왼쪽 위, 가운데 위, 오른쪽 위), 크기 |
| `hud.color` | 색이 정해지지 않은 타이머의 색 |
| `alert.seconds` | 화면 가운데에 크게 보여줄 마지막 초. 0이면 끔 |
| `alert.volume` | 소리 크기 |

## 미션 보상

```json
{ "type": "TIMER", "timer": "minecraft:relay", "seconds": 30 }
```

아직 끝나지 않은 카운트다운에만 적용됩니다. `seconds`가 음수면 시간이 줄어듭니다.

## API

`io.github.playverse.timer.api.Timers`에서 시작하면 됩니다. 저장과 클라이언트 동기화는 자동으로 처리됩니다.

```kotlin
val RELAY = ResourceLocation.fromNamespaceAndPath("my_mod", "relay")

val timer = Timers.createCountdown(RELAY, Component.literal("이어달리기"), Duration.ofMinutes(5)) ?: Timers.get(RELAY)!!
timer.audience = TimerAudience.Team("red")
timer.restart()

TimerEvents.FINISHED.register { if (it.id == RELAY) endRelay() }
```

- `Duration`은 `java.time.Duration`입니다.
- 끝난 타이머는 `Timers.remove`를 부를 때까지 남아 있습니다.
- 서버 스레드에서만 호출하세요. 타이머를 바꾸는 메서드는 서버가 실행 중일 때만 쓸 수 있습니다.

## 빌드

관련 모드가 옆 폴더에 있으면 그 소스를 쓰고, 없으면 JitPack 등에서 받습니다.

```
./gradlew build
```
