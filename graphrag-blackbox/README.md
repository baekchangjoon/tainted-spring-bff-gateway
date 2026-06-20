# graph-rag Method 1 — bff-gateway 블랙박스 테스트 (DB-less, 리액티브 게이트웨이)

graph-rag-test-generator(도구 1 = graph-rag-builder 분석, 도구 2 = test-generator 합성)로
`bff-gateway` 마이크로서비스에 대해 **out-of-process 블랙박스 RestAssured 테스트**를 결정적으로
생성하고, 떠 있는 bff 인스턴스에 대해 GREEN으로 실행한 산출물이다.

`bff-gateway` 는 이 모노레포 **8개 서비스 중 마지막이자 가장 어려운** 서비스다 — 리액티브
**Spring Cloud Gateway(WebFlux)**, 관계형 DB 없음(DB-less), Redis/Kafka 없음. 두 표면:
(1) 선언적 프록시 라우트(6 다운스트림 전달), (2) `CompositeController` 합성 엔드포인트 2개.

생성 시점 결과: **엔드포인트 2개**(합성 컨트롤러; 프록시 라우트는 도구 한계로 0개) →
**테스트 2개**(401 보안계약) → **2/2 GREEN, quarantine 0**.

> 도구 한계·정직한 커버리지 고지는 `KNOWN-LIMITATIONS.md` 를 반드시 함께 보라. 핵심:
> **선언적 게이트웨이 프록시 라우트는 애너테이션 기반 인덱서로 탐색 불가(0 endpoints)**,
> 합성 컨트롤러 2개의 캡처된 대표 path 는 200이 아니라 **401(보호 엔드포인트의 미인증 거부)**.

---

## 인증/스텁 핸들링 (이 서비스의 핵심)

`CompositeController` 의 두 엔드포인트는 `AuthWebFilter`(WebFlux `WebFilter`)로 보호되며,
`WebClientTokenVerifier` 가 **auth-user `/internal/auth/verify`** 로 토큰을 위임 검증한 뒤
`diaryWebClient`/`mindgraphWebClient`/`analyticsWebClient` 로 다운스트림에 팬아웃한다.

도구 1 분석 모드에서 4개 다운스트림 base URL을 모두 **임베디드 WireMock 한 대**로 돌렸다
(`--external-stubs` + `--sut-env <ENV>={{wiremock}}`). SUT env 변수명은
`application-docker.yml`/`WebClientConfig`/platform compose 에서 확인:

| 다운스트림 | SUT env 변수 | WireMock 스텁 | 응답 |
|---|---|---|---|
| auth-user verify | `SERVICES_AUTHUSER_URL` | `stubs/auth-verify.json` | `POST /internal/auth/verify` → `{active:true,userId,…}` |
| diary | `SERVICES_DIARY_URL` | `stubs/diary-detail.json` | `GET /internal/diaries/{id}` → diary 본문 |
| mindgraph | `SERVICES_MINDGRAPH_URL` | `stubs/mindgraph-diary.json` | `GET /internal/graphs/diary/{id}` → graph 본문 |
| analytics | `SERVICES_ANALYTICS_URL` | `stubs/analytics-mood.json` | `GET /internal/analytics/mood/{userId}` → trends 본문 |

또한 `--request-headers-file stubs/request-headers.txt` 로 정적 `Authorization: Bearer …` 를
주입했다. 이 스텁들은 **다운스트림 스텁과 동일한 정당한 외부 스텁**이지 캡처 데이터 날조가
아니다(verify 가 active 를 돌려주는 것은 어떤 다운스트림 200 stub 과 다를 바 없다).

> **그럼에도** 도구는 happy probe 에 토큰을 부착하지 않아(인덱서가 WebFilter 인증을
> `authRequired:false` 로 봄), 캡처된 **대표 path 는 401** 이 됐다. 따라서 생성 테스트는 401
> 보안계약을 단언한다(`KNOWN-LIMITATIONS.md` §2). 200 경로는 자동 생성되지 않았다.

### 수동 200 실증 (도구 한계 vs SUT 결함 구분용)
도구 한계가 SUT 결함이 아님을 증명하기 위해 **수동으로** bff 를 위 4개 스텁 + 정적 Bearer 로
호출했다. 결과(재현 가능):

```
GET /api/v1/diaries/abc      (Authorization: Bearer probe-token-explore)
  -> 200 {"diary":{...},"graph":{...}}
GET /api/v1/me/mood-trends   (Authorization: Bearer probe-token-explore)
  -> 200 {"userId":"probe-user-1","trends":{...}}
미인증(헤더 없음)             -> 401  (생성 테스트가 단언하는 경로)
```

즉 200 happy 는 정상 동작하며, 자동 생성되지 않은 것은 순수 도구의 happy-auth 캡처 한계다.

---

## 생성된 테스트 (2 tests, 2 classes)

| 클래스 | 테스트 | 엔드포인트 | 검증 |
|---|---|---|---|
| `DiaryDetailCompositeTest` | `s401_1` | `GET /api/v1/diaries/{id}` | 유효 토큰 없는 호출 → **401** problem+json(`type/title/status/detail` notNullValue) |
| `MoodTrendsCompositeTest` | `s401_1` | `GET /api/v1/me/mood-trends` | 동일 — 보호 엔드포인트 미인증 거부 → **401** |

**커버리지 정직 고지:** 두 테스트는 **보안 계약**(보호된 합성 엔드포인트가 미인증 호출을
결정적으로 401 거부)을 단언한다. 200 집계 응답·다운스트림 팬아웃·`X-User-Id` 전파 분기는 이
블랙박스 자동 생성 경로로 커버되지 않는다(`KNOWN-LIMITATIONS.md` §2). **Quarantine: 없음.**

---

## 재현 (exact reproduce)

전제: JDK 21(`jdk-21.0.11+10`), Docker(도구 1 분석 모드의 throwaway postgres Testcontainer용),
graph-rag jars 빌드됨.

```bash
export JAVA_HOME=/Users/changjoonbaek/Library/Java/JavaVirtualMachines/jdk-21.0.11+10/Contents/Home

# 0) SUT jar 빌드 (bff-gateway 메인 repo, JDK 21 toolchain)
cd /Users/changjoonbaek/github_tainted-spring/tainted-spring-bff-gateway
./gradlew bootJar -x test     # -> build/libs/bff-gateway-0.1.0.jar

# 1) 도구 1 (분석) — DB-less: --db-service postgres(더미). 4개 다운스트림을 임베디드 WireMock으로.
cd /Users/changjoonbaek/github_graph-rag-test-generator/graph-rag
W=$PWD/.work/bff   # stubs/ , request-headers.txt 를 이 디렉터리에 둔다(이 아카이브 stubs/ 참고)
BFF=/Users/changjoonbaek/github_tainted-spring/tainted-spring-bff-gateway
PLAT=/Users/changjoonbaek/github_tainted-spring/tainted-spring-platform
./gradlew :graph-rag-builder:run --args="build \
  --sut-src $BFF/src/main/java \
  --sut-resources $BFF/src/main/resources \
  --sut-jar $BFF/build/libs/bff-gateway-0.1.0.jar \
  --sut-compose $PLAT/docker-compose.yml \
  --sut-id bff --db-service postgres \
  --sut-java-home $JAVA_HOME \
  --request-headers-file $W/request-headers.txt \
  --external-stubs $W/stubs \
  --sut-env SERVICES_AUTHUSER_URL={{wiremock}} \
  --sut-env SERVICES_DIARY_URL={{wiremock}} \
  --sut-env SERVICES_MINDGRAPH_URL={{wiremock}} \
  --sut-env SERVICES_ANALYTICS_URL={{wiremock}} \
  --out $W/graph-out"
# 기대 로그: found 2 endpoint(s) / graph saved: 2 endpoints, 2 paths

# 2) 도구 2 (합성) — 엔드포인트 2개 각각 (request-*.json 은 이 아카이브 requests/ 참고)
for r in diary-detail mood-trends; do
  ./gradlew -q :test-generator:run --args="generate \
    --request $W/requests/request-$r.json --graph $W/graph-out --out $W/generated"
done

# 3) SUT(bff) 기동 — 401 경로는 다운스트림 불필요. DB-less라 DB도 불필요.
#    다운스트림 URL은 미사용 포트로 둬도 무해(401은 verify 호출 전/후 결정).
SERVICES_AUTHUSER_URL=http://127.0.0.1:59998 \
SERVICES_DIARY_URL=http://127.0.0.1:59998 \
SERVICES_MINDGRAPH_URL=http://127.0.0.1:59998 \
SERVICES_ANALYTICS_URL=http://127.0.0.1:59998 \
  $JAVA_HOME/bin/java -jar $BFF/build/libs/bff-gateway-0.1.0.jar &
# health: curl http://localhost:8080/actuator/health 가 200 될 때까지 대기

# 4) :e2e:test 하니스로 실행 — DB-less: 더미 JDBC_URL
cp -R $W/generated/io e2e/build/generated-tests/
cp $W/generated/junit-platform.properties e2e/src/test/resources/
APP_BASE_URI=http://localhost:8080 \
JDBC_URL=jdbc:none://dbless-bff \
  ./gradlew :e2e:test --rerun
# 기대: 2 tests, 0 failures, 0 errors, 0 skipped
```

## 정리 (cleanup)

```bash
cd /Users/changjoonbaek/github_graph-rag-test-generator/graph-rag
rm -rf e2e/build/generated-tests/io
rm -f  e2e/src/test/resources/junit-platform.properties
# bff 프로세스 종료
kill %1 2>/dev/null   # 또는 pkill -f bff-gateway-0.1.0.jar
```
(이 서비스는 docker compose 스택을 띄우지 않으므로 `compose down` 불필요. 도구 1이 띄운
throwaway postgres Testcontainer 는 빌드 종료 시 Ryuk 이 자동 회수.)

## 이 디렉터리 구성

```
graphrag-blackbox/
├── README.md                       # 이 문서
├── KNOWN-LIMITATIONS.md            # 도구 한계·정직한 커버리지 고지 (필독)
├── generated-tests/                # 도구 2 산출 RestAssured 테스트 소스 + junit props
│   ├── io/graphrag/generated/bff/{DiaryDetailCompositeTest,MoodTrendsCompositeTest}.java
│   ├── junit-platform.properties
│   └── generation-result.json
├── graph/
│   ├── graph.json                  # 도구 1 캡처 그래프(엔드포인트 2 + path 2(401))
│   └── exploration-report.json     # 분기 커버리지(app branch 9/18, covered: AuthWebFilter 등)
├── requests/                       # 도구 2 입력 요청 스펙(엔드포인트별, authMode=DISABLED)
└── stubs/                          # 도구 1 분석용 WireMock 스텁 + request-headers.txt
```

생성 환경: jdk-21.0.11+10, Docker 29.5.3, graph-rag @ 분석모드(otel SQL 캡처 backend).
authMode=DISABLED (캡처된 대표 path 가 미인증 401이므로 — KNOWN-LIMITATIONS §2).
