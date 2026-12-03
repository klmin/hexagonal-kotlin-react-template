package com.example.template.common.config

import io.opentelemetry.api.trace.Span
import io.opentelemetry.api.trace.SpanContext
import io.prometheus.metrics.tracer.common.SpanContext as PrometheusSpanContext

/**
 * Prometheus 메트릭의 exemplar 에 현재 트레이스 id 를 넣는다. Grafana 에서 지표의 점을 눌러 그 요청의 트레이스로 이동할 때 쓴다.
 *
 * 트레이스는 OpenTelemetry Java 에이전트가 만든다. 에이전트가 붙어 있으면 [Span.current] 가 에이전트의 현재 span 을
 * 돌려주고, 에이전트가 없으면(테스트, 에이전트 없이 실행) 유효한 span 이 없어 exemplar 를 넣지 않는다.
 *
 * OTel 과 Prometheus 둘 다 SpanContext 라는 이름을 쓰므로 Prometheus 쪽을 import 별칭으로 구분한다.
 */
internal class OpenTelemetrySpanContext : PrometheusSpanContext {

    override fun getCurrentTraceId(): String? = currentSpanContext().takeIf { it.isValid }?.traceId

    override fun getCurrentSpanId(): String? = currentSpanContext().takeIf { it.isValid }?.spanId

    override fun isCurrentSpanSampled(): Boolean = currentSpanContext().let { it.isValid && it.isSampled }

    override fun markCurrentSpanAsExemplar() {
        // 트레이스 쪽에 표시할 것은 없다
    }

    private fun currentSpanContext(): SpanContext = Span.current().spanContext
}
