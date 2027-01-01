# Review Analyzer

**이 게임, 나한테 맞을까?**

Steam 리뷰를 항목별로 분석해 한국 게이머가 **"이 게임 나한테 맞을까?"**를 빠르게 판단하게 돕는 서비스입니다.

- 매일 Steam 상점(한국)의 최고 인기 순위에서 유료 게임 100개와 100위 안의 무료 게임을 골라 정보·가격·리뷰(영어·한국어)를 수집합니다.
- 로컬 LLM(Ollama)이 새벽 배치에서 리뷰가 재미, 게임성, 스토리, 비주얼, 사운드, 최적화, 가성비, 운영을 긍정적으로 말했는지 부정적으로 말했는지 분류합니다. 8개 항목은 프롬프트 버전 `aspect-v5` 기준이며, 기본값은 `aspect-v4`라서 `ANALYSIS_PROMPT_VERSION=aspect-v5`로 켭니다.
- 게임 정보와 리뷰의 출처는 Steam입니다. Valve Corporation과 제휴하지 않은 비상업 프로젝트입니다.

<img src=".github/assets/aspect-analysis.png" alt="게임 상세 화면의 항목별 리뷰 분석" width="442">

## 아키텍처

```mermaid
flowchart LR
  steam[(Steam 상점·API)] -->|매일 수집| app[Spring Boot 앱]
  app <-->|리뷰 항목 분석| ollama[Ollama<br/>로컬 LLM]
  app <--> db[(PostgreSQL)]
  web[웹 화면<br/>React · Vite] -->|조회 API| tunnel[Cloudflare Tunnel<br/>외부 공개, 선택]
  tunnel --> app
```

설계 포인트

- 리뷰 항목 분석은 로컬 LLM이 야간 배치로 합니다. 프롬프트는 마이그레이션처럼 버전으로 관리하고, 새 버전은 이전 결과와 비교해 검증한 뒤 교체합니다.
- 야간 배치는 게임 하나, 분석 묶음 하나가 실패해도 나머지를 이어서 처리합니다. 실패한 분석 묶음은 반으로 나눠 다시 요청합니다.
- 서버에 들어오는 포트를 열지 않고 Tunnel로만 공개합니다. 외부에 열리는 경로(조회 API와 health)는 테스트로 고정합니다.

## 구조

```
review-analyzer/
├── src/                 # 백엔드: Java 21, Spring Boot 4.1, JPA, Flyway, PostgreSQL
│   └── main/java/.../reviewanalyzer/
│       ├── collect/     # Steam 수집 배치
│       ├── analysis/    # LLM 항목 분석 배치 (Ollama), 분석 집계 API
│       ├── catalog/     # 게임·가격 조회 API
│       ├── review/      # 리뷰 조회 API, 보관 기간 정리
│       └── global/      # 공통 응답·예외·설정
├── web/                 # 프론트엔드: React, TypeScript, Vite, React Router, TanStack Query, Tailwind CSS, shadcn/ui
├── compose.yaml         # 로컬 개발용 PostgreSQL
├── compose.prod.yaml    # 앱 + DB + 백업 (+ Tunnel, 선택)
├── Dockerfile
└── deploy/backup.sh     # 매일 pg_dump
```

## 로컬 실행 (화면 개발)

`local` 프로필은 Steam을 부르지 않고 샘플 데이터(게임 5개, 리뷰 수십 건)로 뜹니다. 수집·분석은 꺼져 있습니다.

필요한 것: JDK 21, Docker, Node.js

```bash
cp .env.example .env
./gradlew bootRun --args='--spring.profiles.active=local'   # PostgreSQL 컨테이너를 띄우고 샘플 데이터를 넣는다

cd web
npm install
npm run dev                                                 # http://localhost:5173
```

테스트: `./gradlew build` (Testcontainers), `cd web && npm test`

## Docker Compose 실행

앱·DB·백업을 함께 띄우고 Steam에서 실제로 수집합니다. 저장소는 경로에 한글이 없는 곳에 둡니다.
기본은 db·app·backup만 뜨고 Tunnel은 뜨지 않습니다. 앱은 `127.0.0.1:8080`에만 열립니다.

```bash
cp .env.prod.example .env.prod          # DB_PASSWORD를 바꾼다
docker compose -f compose.prod.yaml --env-file .env.prod up -d --build
curl localhost:8080/actuator/health

# 수집을 바로 한 번 돌려 보기 (기본은 매일 01:00). [collect] 완료 로그가 보이면 Ctrl+C
docker compose -f compose.prod.yaml --env-file .env.prod run --rm -e STEAM_COLLECT_RUN_ON_STARTUP=true app
```

LLM 분석은 기본으로 꺼져 있습니다(`ANALYSIS_ENABLED=false`). 켜려면 호스트에 Ollama와 모델이 있어야 합니다.

외부에 공개하려면(Cloudflare Tunnel):

1. Cloudflare 대시보드에서 터널을 만들고 Public Hostname의 서비스를 `http://app:8080`으로 지정합니다.
2. `.env.prod`에 `COMPOSE_PROFILES=tunnel`과 터널 토큰 `CLOUDFLARE_TUNNEL_TOKEN`을 넣고 다시 `up -d`를 실행합니다. `cloudflared` 컨테이너가 함께 뜹니다.
3. 다른 출처의 웹 화면에서 API를 부르려면 `APP_CORS_ALLOWED_ORIGINS`에 그 출처(예: `https://<웹 화면 도메인>`)를 넣습니다. 조회 API(GET)만 허용합니다.

## API

| 메서드 | 경로 | 설명 |
|---|---|---|
| GET | `/api/games` | Steam 최고 인기 순위 목록 (`includeFree=false`면 유료 게임만). 게임마다 항목별 점수(긍정 비율·등급·참고용 구분)와 강점·약점(`aspectSummary`, 분석이 없으면 `null`)을 함께 줌 |
| GET | `/api/games/{id}` | 게임 상세(장르, 개발사·배급사, 메타크리틱 점수, 싱글·멀티·협동·컨트롤러 지원), 스크린샷(`screenshots`, 최대 5장), 순위(무료 포함·유료), 최근 가격, 90일 가격 추이. 순위 밖 게임은 `ranked=false`와 바뀌지 않는 정보만 |
| GET | `/api/games/{id}/reviews?sort=&aspect=&value=&cursor=&size=` | 점수에 쓰는 한국어 리뷰. `sort=recent`(최신순, 기본)·`helpful`(도움이 됨 순). `aspect=performance&value=negative`처럼 분석 항목으로 거를 수 있고(`value`는 생략 가능), 리뷰마다 언급한 항목(`aspects`)을 함께 줌. 다음 페이지는 `nextCursor` |
| GET | `/api/games/{id}/aspects` | 항목별 리뷰 분석 집계 (언급 수·긍정 비율·등급·참고용 구분, 강점·약점 최대 2개씩, 한국어·영어 분석 건수) |

성공은 `{"success": true, "data": ...}`, 실패는 `{"code": ..., "message": ...}`입니다.

## 라이선스

MIT
