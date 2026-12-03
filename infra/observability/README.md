# observability

로컬 모니터링 스택. Alloy가 수집해서 Prometheus(메트릭), Loki(로그), Tempo(트레이스)에 넣고 Grafana로 본다.

```
backend
 ├ /actuator/prometheus (관리 포트 8081)  <- Alloy가 15초마다 가져감 -> Prometheus
 ├ OTLP 트레이스 (OTel Java 에이전트)       -> Alloy :4318 -> Tempo  (/actuator 요청 트레이스는 Alloy에서 버림)
 └ JSON 로그 파일 (LOG_FILE)               <- Alloy가 읽음 -> Loki
```

## 띄우기

```bash
# 앱 로그 폴더를 먼저 만든다. 없으면 Linux에서 Docker가 root 소유로 만들어 앱이 로그 파일을 쓰지 못한다
mkdir -p backend/logs

cd infra/observability
cp .env.example .env
docker compose up -d
```

- Grafana: http://localhost:3300 (admin / admin), 대시보드 App > App 개요
  - HTTP: 요청 수, 응답 시간 p95(점을 누르면 트레이스), 5xx 비율, WARN·ERROR 로그 건수
  - JVM: CPU, 힙(영역별), GC 후 Old 사용률(누수 확인), GC 멈춤 시간, 메모리 할당/승격 속도, Non-heap(Metaspace), 스레드 수와 상태
  - DB 커넥션(Hikari): active/idle/pending/max, 커넥션 얻는 시간과 타임아웃
  - 로그: WARN·ERROR만, 전체
  - 패널마다 설명(i)에 무엇을 보면 되는지 적어 두었다
- Alloy 상태: http://localhost:12345
- Prometheus: http://localhost:9090

다른 스택과 포트가 겹치면 `.env`에서 포트를 바꾼다.

## 앱 설정

메트릭은 항상 켜져 있다. 트레이스와 로그 파일은 환경변수로 켠다.

메트릭은 Micrometer가 만들고 Alloy가 가져간다(pull). 트레이스는 OpenTelemetry Java 에이전트가 만들어 보낸다(push).
에이전트는 HTTP 요청 아래에 JDBC 쿼리, Hibernate, Spring Data 호출을 span으로 붙인다. 코드에 따로 넣을 것은 없다.
에이전트도 메트릭과 로그를 보낼 수 있지만 Micrometer, 로그 파일과 겹치므로 `backend/otel-agent.properties`에서 꺼 두었다.
대시보드는 Micrometer 지표 이름(`http_server_requests_seconds_*` 등)을 쓴다.

```bash
cd backend
OTEL_TRACES_EXPORTER=otlp LOG_FILE=logs/backend.log ./gradlew bootRun
```

| 변수 | 기본값 | 설명 |
|---|---|---|
| `MANAGEMENT_PORT` | 8081 | Actuator 관리 포트. 외부에 열지 않는다 |
| `OTEL_TRACES_EXPORTER` | none | `otlp`면 트레이스를 Alloy로 보낸다 |
| `OTEL_EXPORTER_OTLP_ENDPOINT` | http://localhost:4318 | Alloy OTLP HTTP 주소 |
| `OTEL_TRACES_SAMPLER_ARG` | 1.0 | 트레이스를 만들 요청 비율 |
| `OTEL_RESOURCE_ATTRIBUTES` | deployment.environment=local | 트레이스에 붙는 속성 |
| `LOG_FILE` | (없음) | 지정하면 JSON(logstash) 형식으로 파일에 남긴다 |

로그에는 `traceId`, `spanId`가 들어가서 Grafana에서 로그와 트레이스를 오갈 수 있다. 에이전트가 MDC에 이 이름으로 넣는다.
지표 그래프의 exemplar(점)를 누르면 그 요청의 트레이스로 간다 (`OpenTelemetrySpanContext`).
`/actuator` 요청은 메트릭에서 빠지고(`ObservationConfig`), 트레이스는 Alloy가 통째로 버린다(`otelcol.processor.tail_sampling`의 `drop_actuator`).
헬스체크는 DB 연결을 확인하는 JDBC span을 자식으로 만들어서, span 단위로 거르면 부모 없는 span이 남는다. 그래서 트레이스를 5초(`decision_wait`) 모았다가 판단한다. 그만큼 Tempo에 늦게 보인다.
앱이 시작될 때 Flyway, Hibernate가 DB를 조회하는 span이 요청 없이 몇십 개 생긴다. 시작할 때만 생긴다.

## 서버에 둘 때

- 서버마다 Alloy를 하나 두고, 저장소(Prometheus, Loki, Tempo)와 Grafana는 한 곳에 둔다.
  각 Alloy의 출구 주소(`prometheus.remote_write`, `loki.write`, `otelcol.exporter.otlp`)를 중앙 저장소로 바꾼다.
- 트레이스가 많으면 `alloy/config.alloy`의 `otelcol.processor.tail_sampling`에서 `keep_all` 대신 에러(`status_code`)와 느린 요청(`latency`) 정책을 넣어 그 위주로 남긴다.
- Alloy 대신 다른 수집기를 쓰면 `/actuator` 트레이스를 버리는 설정을 그쪽에도 넣는다.
- 보관 기간은 Prometheus 15일(`PROMETHEUS_RETENTION`), Loki/Tempo 14일(각 config).
- Grafana 관리자 비밀번호는 `.env`에서 바꾼다.

## 버전을 올릴 때

- Tempo는 3.x(단일 실행, Kafka 없음)다. 2.x에서 쓰던 `tempo-data` 볼륨으로 시작이 안 되면 로컬 데이터라 지우고 다시 띄운다: `docker compose down -v && docker compose up -d`
- 이미지 버전은 Dependabot이 올린다. CI(`infra` 워크플로)가 스택을 띄워 준비 상태와 트레이스 저장, 조회까지 확인한다
