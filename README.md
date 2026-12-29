<div align="center">

# 🌙 moonroute

**오늘 몇 시까지 놀 수 있을까.**

링크 하나로, 모두의 막차를 한 번에.

<br>

<img src="frontend/design/screenshots/create.png" width="30%" alt="모임 이름, 장소, 날짜를 입력하는 모임 만들기 화면">&nbsp;
<img src="frontend/design/screenshots/join.png" width="30%" alt="이름과 집 근처 역을 입력하는 집 입력 화면">&nbsp;
<img src="frontend/design/screenshots/result-readme.png" width="30%" alt="모두가 막차를 타려면 23:12에 일어나야 한다고 알려주는 결과 화면">

<sub>모임 만들기 · 집 입력 · 결과</sub>

<sub>개발 중인 서비스의 디자인 시안입니다. 이름과 시각은 예시이고, 실제 화면과 문구는 달라질 수 있습니다.</sub>

</div>

## 어떤 서비스인가요

송년회나 회식 날, 집이 제각각이면 막차 시각도 제각각입니다.
moonroute는 각자 집 근처 역이나 동네를 입력하면 **모두가 막차를 탈 수 있는 모임 종료 시각**을 알려주는 모바일 웹입니다. 앱 설치도 로그인도 필요 없습니다.

## 사용 흐름

1. **모임 만들기**: 모임 장소와 날짜를 정하면 링크가 생깁니다.
2. **단톡방에 공유**: 링크를 올리면 누구나 바로 열 수 있습니다.
3. **각자 집 입력**: 이름과 집 근처 역이나 동네를 넣습니다.
4. **결과 확인**: 몇 시에 일어나야 하는지, 누가 가장 먼저 떠나야 하는지 보여줍니다.

## 막차를 고르는 방법

- **너무 돌아가는 길은 추천하지 않습니다.** 가장 빠른 경로보다 30분 넘게 더 걸리지 않는 경로 중에서 가장 늦게 출발하는 것을 고릅니다.
- **걷고 갈아타는 시간을 뺍니다.** 역까지 걷는 시간, 출발 여유 5분, 환승 여유 2분을 둡니다.
- **버스에는 여유를 더 둡니다.** 버스 시각은 추정치라 15분을 여유로 두고 "오차 있음"을 표시합니다.
- **모르면 모른다고 말합니다.** 데이터가 없는 노선은 막차를 추정하지 않고 "미지원"으로 보여줍니다.

막차 시각은 공공 교통 데이터로 계산한 참고값입니다. 출발 전에 지도 앱에서 한 번 더 확인하세요.

## 지원 범위

첫 출시에서 지원할 범위입니다.

| 구분 | 범위 |
| --- | --- |
| 지원 | 수도권 지하철, 서울 버스 |
| 일부만 지원 | 수인분당선(청량리역 제외), 경춘선(광운대역에서 출발하거나 도착하는 열차 제외) |
| 미지원 | 경의중앙선, 인천 2호선, 에버라인, GTX-A, 경기·인천 버스 |

## 개인정보

- 집 위치의 좌표는 막차 계산에만 쓰고 저장하지 않습니다.
- 다른 참석자에게는 동네나 역 이름만 보여줍니다.
- 이름, 동네, 경로는 모임 이틀 뒤가 지나면 삭제합니다.

## 기술 스택

| 영역 | 사용 기술 |
| --- | --- |
| 백엔드 | Kotlin 2.4, Java 25, Spring Boot 4.2, JPA, Flyway |
| 프론트엔드 | React 19, TypeScript 7, Vite 8, TanStack Query, Tailwind CSS 4, Motion |
| 데이터베이스 | PostgreSQL 17 |
| 테스트·검사 | JUnit 5, Testcontainers, Vitest, Testing Library, Spotless, Biome, GitHub Actions |

```
moonroute/
├── backend/          Spring Boot 서버, 로컬 DB용 compose.yaml
└── frontend/         React 앱
    └── design/       화면 디자인 시안
```

색, 글자, 간격 기준은 [디자인 문서](frontend/design/README.md)에 있습니다.

## 실행 방법

Java 25, Node.js 24 이상, pnpm, Docker가 필요합니다.

**백엔드** (http://localhost:8080)

```bash
cd backend
docker compose up -d --wait
./gradlew bootRun
```

**프론트엔드** (http://localhost:5173)

```bash
cd frontend
pnpm install
pnpm dev
```

**테스트**

```bash
cd backend && ./gradlew build
cd frontend && pnpm check
```

**토스용 화면** (http://localhost:5174, 예시 데이터라 백엔드가 없어도 됩니다)

```bash
cd frontend
pnpm dev:toss
```

각 명령은 프로젝트 맨 위 폴더에서 실행합니다. 백엔드 테스트는 Docker가 켜져 있어야 합니다.
