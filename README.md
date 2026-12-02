# Review Analyzer

**이 게임, 나한테 맞을까?**

Steam 리뷰를 항목별로 분석해 한국 게이머가 **"이 게임 나한테 맞을까?"**를 빠르게 판단하게 돕는 서비스입니다.

- 매일 Steam 전 세계 동시접속 순위에서 유료 게임 TOP 50을 골라 정보·가격·리뷰(영어·한국어)를 수집합니다.
- 로컬 LLM(Ollama)이 새벽 배치에서 리뷰를 게임플레이, 스토리, 그래픽, 사운드, 최적화, 가격 대비 가치, 운영·서비스(긍정/부정/혼합)와 난이도, 분량으로 분류합니다.
- 게임 정보와 리뷰의 출처는 Steam입니다. Valve Corporation과 제휴하지 않은 비상업 프로젝트입니다.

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
├── web/                 # 프론트엔드: Vite, React, TypeScript, TanStack Query, Tailwind, shadcn/ui
├── compose.yaml         # 로컬 개발용 PostgreSQL
├── compose.prod.yaml    # 앱 + DB + 백업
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

```bash
cp .env.prod.example .env.prod          # DB_PASSWORD를 바꾼다
docker compose -f compose.prod.yaml --env-file .env.prod up -d --build
curl localhost:8080/actuator/health

# 수집을 바로 한 번 돌려 보기 (기본은 매일 01:00). [collect] 완료 로그가 보이면 Ctrl+C
docker compose -f compose.prod.yaml --env-file .env.prod run --rm -e STEAM_COLLECT_RUN_ON_STARTUP=true app
```

LLM 분석은 기본으로 꺼져 있습니다(`ANALYSIS_ENABLED=false`). 켜려면 호스트에 Ollama와 모델이 있어야 합니다.

## API

| 메서드 | 경로 | 설명 |
|---|---|---|
| GET | `/api/games` | 현재 TOP 게임 목록 (순위순) |
| GET | `/api/games/{id}` | 게임 상세, 최근 가격, 90일 가격 추이 |
| GET | `/api/games/{id}/reviews?cursor=&size=` | 한국어 리뷰, 도움이 됨 많은 순. 다음 페이지는 `nextCursor` |
| GET | `/api/games/{id}/aspects` | 항목별 리뷰 분석 집계 (언급 수·긍정 비율·등급, 난이도·분량은 가장 많은 값) |

성공은 `{"success": true, "data": ...}`, 실패는 `{"code": ..., "message": ...}`입니다.
