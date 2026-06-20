# KNOWN-LIMITATIONS — bff-gateway (Method 1, graph-rag)

이 문서는 **도구 한계(tool limitation)** 로 자동 생성/커버되지 못한 표면과, 생성된 테스트가
캡처한 행위의 정직한 범위를 고지한다. 생성된 테스트는 절대 약화(weaken)하지 않았고,
`--manual-paths` 로 캡처 데이터를 날조하지 않았다. quarantine 디렉터리는 비어 있다(없음).

bff-gateway 는 이 모노레포 8개 서비스 중 **마지막이자 가장 어려운** 서비스다. 리액티브
**Spring Cloud Gateway(WebFlux)** 로, 두 종류의 표면을 가진다:

1. **선언적 프록시 라우트**(`GatewayRoutesConfig` 의 `RouteLocator` DSL) — `/api/v1/**` 을 6개
   다운스트림으로 전달.
2. **`CompositeController`**(`@RestController`, WebFlux 애너테이션 기반) — `Mono.zip(diary, mindgraph)`
   으로 팬아웃하는 합성 엔드포인트 2개.

---

## 1. (도구 한계) 선언적 Spring Cloud Gateway **프록시 라우트는 탐색되지 않음** — 0 endpoints

### 증상
도구 1(`graph-rag-builder`) 정적 분석이 `GatewayRoutesConfig` 의 라우트를 **한 개도** 캡처하지
못했다. 로그상 `found 2 endpoint(s)` 는 전적으로 `CompositeController` 의 두 메서드이며,
프록시 라우트 표면(`/api/v1/auth/**`, `/api/v1/community/**`, `/api/v1/counseling/**`,
`/api/v1/diaries`(목록/생성))은 **0개**다.

### 근본 원인 (discovery 한계)
도구 1 의 endpoint 탐지기 `io.graphrag.builder.index.EndpointIndexer` 는 **Spoon 정적 분석으로
애너테이션 기반 Spring MVC/WebFlux 컨트롤러만** 인식한다 — `@RestController` +
`@RequestMapping`/`@GetMapping`/`@PostMapping`/… . `RouteLocatorBuilder.routes()....build()` 로
선언한 **게이트웨이 프록시 라우트는 전혀 인식하지 못한다**. 이는 counseling 서비스에서 먼저
마주친 **WebFlux 함수형 라우팅(`RouterFunction`) 미탐색** 한계와 동일 계열의, 확인된 도구 한계다.

> **정직한 결론:** Spring Cloud Gateway 의 선언적 프록시 표면은 **이 모노레포 기준 블랙박스
> Method 1 로 커버되지 않는다(0 endpoints).** 우회(`--manual-paths`)는 캡처 데이터를 통째로
> 손으로 날조하는 것이라 채택하지 않았다(= fabrication/weakening). 근본 해결책은 SUT 변경이
> 아니라 빌더 `EndpointIndexer` 에 `RouteLocator` DSL 탐지를 추가하는 것이다(도구 개선 항목,
> 이 아카이브 범위 밖).

---

## 2. CompositeController 2개 — discovery 는 성공, 그러나 캡처된 대표 path 는 **401**

### 무엇이 성공했나
- 도구 1 이 `CompositeController` 의 두 애너테이션 엔드포인트를 **정상 탐색**했다:
  - `GET /api/v1/diaries/{id}` (`get-api-v1-diaries-id`, `diaryDetail`)
  - `GET /api/v1/me/mood-trends` (`get-api-v1-me-mood-trends`, `moodTrends`)
- SUT 는 JDK 21 로 정상 부팅(`Netty started on port ...`, `Started BffGatewayApplication`).
- 탐색이 `AuthWebFilter`·`BearerAuthSupport`·`WebClientTokenVerifier` 분기를 커버했다
  (`exploration coverage [bff]: branch 9/18 (50%)`).

### 한계: 캡처된 대표 path 는 200(happy)이 아니라 **401(unauthorized)**
두 엔드포인트는 `AuthWebFilter`(WebFlux `WebFilter`) 로 보호된다. 필터는 `Authorization: Bearer …`
토큰을 추출해 `WebClientTokenVerifier` 로 **auth-user `/internal/auth/verify`** 에 위임 검증하고,
`active=false` 또는 검증 호출 실패 시 401 problem+json 으로 응답한다(`onErrorReturn(inactive)`).

도구 1 탐색기는 이 엔드포인트들을 `authRequired:false`(애너테이션 기반 인덱서가 WebFilter
인증을 알 수 없음 — Spring Security 애너테이션이 아니라 일반 `WebFilter` 이므로) 로 표시하고,
happy-path probe 에 **auth-flow 토큰을 부착하지 않는다**(`EndpointExplorationRunner` line 690:
auth 헤더는 `endpoint.authRequired()==true` 일 때만). `--request-headers-file` 로 넘긴 정적
`Authorization` 헤더도 캡처된 대표 path 에는 반영되지 않아, 탐색이 결정적으로 캡처한 행위는
**유효 토큰 없는 호출 → 401** 이었다.

> 이는 **WebFilter 기반 인증이 정적 인덱서에 비가시**라는 도구 한계의 귀결이다. 캡처된 401 은
> 날조가 아니라 **실제·결정적 행위**다(보호된 엔드포인트가 미인증 호출을 거부). 따라서 약화
> 없이 그대로 GREEN 테스트로 생성했다(아래 README 표 참고). 이는 유효한 **보안 계약 테스트**다.

### 200(happy) 경로는 자동 생성되지 않음 — 단, 수동으로 실증됨
200 합성 응답(`{"diary":…,"graph":…}` / `{"userId":…,"trends":…}`)은 다음을 동시에 요구한다:
(a) 유효 Bearer 토큰을 happy probe 에 부착, (b) auth-user verify 가 `active=true` 응답,
(c) diary·mindgraph·analytics 다운스트림이 정상 응답. 도구가 (a)를 캡처 path 에 반영하지
못하므로 200 은 **자동 생성되지 않았다**.

검증을 위해 **수동으로** bff 를 띄우고 `auth-verify` 스텁(`active:true`) + 다운스트림 스텁을
붙여 같은 요청을 보낸 결과, 두 엔드포인트 모두 **200 + 올바른 집계 본문**을 돌려줬다(README
"수동 200 실증" 참고). 즉 200 은 **SUT 결함이 아니라 도구의 happy-auth 캡처 한계**다. 이 스텁
구성은 다운스트림 스텁과 동일한 정당한 외부 스텁이지, 캡처 데이터 날조가 아니다.

---

## 3. 그 외 (도구 결정성 실패 — 발생하지 않음)
요청별 UUID/timestamp 비결정, flaky captured-status, empty-path-var 404-vs-400,
stale-seed captured-vs-replayed 등 문서화된 생성기 결정성 실패는 **발생하지 않았다.**
생성된 두 테스트는 401 problem+json 의 안정 필드(`type/title/status/detail` notNullValue)만
단언하므로 per-request 비결정 요소가 없다. **Quarantine: 없음.**

---

## 4. 이 게이트웨이의 정직한 커버리지 결론
| 표면 | 도구 1 discovery | 자동 생성 결과 |
|---|---|---|
| 선언적 프록시 라우트(6 다운스트림) | **0 endpoints** (도구 한계) | 커버 불가 |
| `CompositeController` 2개 | **2 endpoints** (성공) | **401 보안계약 테스트 2개, GREEN** |
| Composite 200 happy 경로 | path 캡처는 401만 | 자동 생성 불가(수동 실증함) |

순 결과: **합성 컨트롤러 2개 발견 → 401 계약 테스트 2개 생성 → 2/2 GREEN, quarantine 0.**
프록시 라우트 표면은 0 endpoints(예상된 도구 한계). 이것이 이 게이트웨이의 정직한 Method 1
커버리지 결과다.
