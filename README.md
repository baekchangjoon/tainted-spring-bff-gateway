# bff-gateway — 외부 진입점 BFF / API 게이트웨이

전체 MSA 시스템: [tainted-spring-msa](https://github.com/baekchangjoon/tainted-spring-msa)

---

## 역할

`bff-gateway`는 클라이언트(모바일/웹)와 내부 마이크로서비스 사이의 **단일 진입점**입니다.

- **Bearer 토큰 검증**: 모든 `/api/v1/**` 요청(인증 경로 제외)의 Authorization 헤더를 `auth-user` 서비스의 `/internal/auth/verify`에 위임 검증합니다. 검증 성공 시 `X-User-Id` 헤더를 내부 서비스로 전달합니다. 검증 실패 시 RFC 7807 Problem+JSON 형식의 `401 Unauthorized`를 반환합니다.
- **패스스루 라우트**: `auth`, `community`, `counseling`, `diary` 경로를 각 내부 서비스로 투명하게 전달합니다.
- **WebClient 합성 엔드포인트**: 두 개 이상의 내부 서비스 응답을 하나로 묶어 클라이언트에 반환하는 집계 API를 제공합니다.
- **추적 헤더 전파 없음**: 현재 분산 추적 계측은 포함되어 있지 않습니다.
- **포트**: `8080`

---

## 기술 스택

| 항목 | 내용 |
|---|---|
| 언어 | Java 21 |
| 빌드 | Gradle 8 |
| 프레임워크 | Spring Boot 3.4.1 |
| 게이트웨이 | Spring Cloud Gateway (WebFlux / 리액티브) |
| HTTP 클라이언트 | Spring WebClient (합성 엔드포인트) |
| API 문서 | SpringDoc OpenAPI (WebFlux UI) |
| 통합 테스트 | WireMock 3.9.1 + RestAssured |

---

## 빌드 & 테스트

Docker 없이 로컬에서 바로 빌드할 수 있습니다. Java 21이 필요합니다.

```bash
# Java 21 JAVA_HOME 설정 (macOS)
export JAVA_HOME=$(/usr/libexec/java_home -v 21)

# 빌드 + 테스트 (WireMock이 다운스트림 서비스를 스텁 처리)
./gradlew build
```

통합 테스트는 WireMock으로 모든 다운스트림 서비스를 스텁 처리하므로 **별도 서비스 기동 없이** 8개 테스트가 실행됩니다.

빌드 산출물: `build/libs/bff-gateway-0.1.0.jar`

---

## 외부 API

`/api/v1/auth/**`는 공개 경로입니다. 그 외 모든 엔드포인트는 `Authorization: Bearer <token>` 헤더가 필요합니다.

| 메서드 | 경로 | 인증 | 설명 |
|---|---|---|---|
| POST | `/api/v1/auth/guest` | 불필요 | 게스트 토큰 발급 |
| POST | `/api/v1/auth/login` | 불필요 | 로그인 (Bearer 토큰 반환) |
| GET | `/api/v1/diaries/{id}` | Bearer | 일기 상세 + 마음 그래프 합성 응답 |
| POST | `/api/v1/diaries` | Bearer | 일기 생성 (diary 서비스로 패스스루) |
| GET | `/api/v1/community/posts` | Bearer | 커뮤니티 게시글 목록 (community 서비스로 패스스루) |
| POST | `/api/v1/counseling/sessions` | Bearer | 상담 세션 생성 (counseling 서비스로 패스스루) |
| GET | `/api/v1/me/mood-trends` | Bearer | 무드 추이 합성 응답 (analytics 서비스) |

### curl 예시

```bash
# 게스트 토큰 발급
curl -s -X POST http://localhost:8080/api/v1/auth/guest

# 로그인
curl -s -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"user","password":"pass"}'

# 일기 상세 조회 (diary + mindgraph 합성)
curl -s http://localhost:8080/api/v1/diaries/abc123 \
  -H "Authorization: Bearer <token>"

# 일기 생성
curl -s -X POST http://localhost:8080/api/v1/diaries \
  -H "Authorization: Bearer <token>" \
  -H "Content-Type: application/json" \
  -d '{"content":"오늘은 좋은 하루였다."}'

# 커뮤니티 게시글 목록
curl -s http://localhost:8080/api/v1/community/posts \
  -H "Authorization: Bearer <token>"

# 상담 세션 생성
curl -s -X POST http://localhost:8080/api/v1/counseling/sessions \
  -H "Authorization: Bearer <token>" \
  -H "Content-Type: application/json" \
  -d '{"topic":"스트레스 관리"}'

# 무드 추이 조회
curl -s http://localhost:8080/api/v1/me/mood-trends \
  -H "Authorization: Bearer <token>"
```

### Bearer 토큰 흐름

```
클라이언트 → [Authorization: Bearer <token>]
           → bff-gateway (AuthWebFilter)
           → auth-user /internal/auth/verify
           → 성공: X-User-Id 헤더 추가 후 내부 서비스로 전달
           → 실패: 401 Problem+JSON 반환
```

---

## 라우팅

### 패스스루 라우트 (Spring Cloud Gateway RouteLocator)

Spring Cloud Gateway의 `RouteLocator`로 정의된 투명 프록시 라우트입니다.

| 라우트 ID | 외부 경로 | 내부 경로 | 대상 서비스 |
|---|---|---|---|
| `auth` | `/api/v1/auth/**` | `/api/v1/auth/**` (동일) | auth-user `:8081` |
| `community` | `/api/v1/community/**` | `/internal/{seg}` | community `:8085` |
| `counseling` | `/api/v1/counseling/**` | `/internal/counseling/{seg}` | counseling `:8084` |
| `diary-list-create` | `/api/v1/diaries` (정확 일치) | `/internal/diaries` | diary `:8082` |

### WebClient 합성 엔드포인트 (CompositeController)

`@RestController`에서 WebClient로 복수 서비스를 병렬 호출하고 결과를 하나의 응답으로 묶습니다.

| 외부 경로 | 호출 서비스 | 응답 구조 |
|---|---|---|
| `GET /api/v1/diaries/{id}` | diary `:8082` + mindgraph `:8083` | `DiaryDetailResponse` (diary + graph 병합) |
| `GET /api/v1/me/mood-trends` | analytics `:8086` | `MoodTrendsResponse` (userId + trends) |

`/api/v1/diaries/{id}` GET 요청은 패스스루 라우트가 아닌 `CompositeController`가 처리합니다 (`/api/v1/diaries` 정확 일치만 라우트 정의, `{id}` 포함 경로는 제외).

---

## Docker

멀티스테이지 Dockerfile 포함. `eclipse-temurin:21-jre` 기반 이미지를 사용합니다.

```bash
# 이미지 빌드
docker build -t tainted-spring/bff-gateway:0.1.0 .

# 컨테이너 실행 (다른 서비스와 함께 사용 시 환경변수로 URL 주입)
docker run -p 8080:8080 \
  -e SERVICES_AUTHUSER_URL=http://auth-user:8081 \
  -e SERVICES_DIARY_URL=http://diary:8082 \
  -e SERVICES_MINDGRAPH_URL=http://mindgraph:8083 \
  -e SERVICES_COUNSELING_URL=http://counseling:8084 \
  -e SERVICES_COMMUNITY_URL=http://community:8085 \
  -e SERVICES_ANALYTICS_URL=http://analytics:8086 \
  tainted-spring/bff-gateway:0.1.0
```

전체 스택 구성은 [tainted-spring-msa](https://github.com/baekchangjoon/tainted-spring-msa)의 `docker-compose.yml`을 참고하세요.

---

## 라이선스

[MIT](LICENSE) © 2026 baekchangjoon
