package com.example.template.common.config

import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter
import io.opentelemetry.sdk.trace.SdkTracerProvider
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor
import io.opentelemetry.sdk.trace.samplers.Sampler
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class OpenTelemetrySpanContextTest {

    private val spanContext = OpenTelemetrySpanContext()

    @Test
    fun noExemplarWithoutCurrentSpan() {
        assertThat(spanContext.currentTraceId).isNull()
        assertThat(spanContext.currentSpanId).isNull()
        assertThat(spanContext.isCurrentSpanSampled).isFalse()
    }

    @Test
    fun usesCurrentSpan() {
        tracerProvider(Sampler.alwaysOn()).use { provider ->
            val span = provider.get("test").spanBuilder("request").startSpan()
            try {
                span.makeCurrent().use {
                    assertThat(spanContext.currentTraceId).isEqualTo(span.spanContext.traceId)
                    assertThat(spanContext.currentSpanId).isEqualTo(span.spanContext.spanId)
                    assertThat(spanContext.isCurrentSpanSampled).isTrue()
                }
            } finally {
                span.end()
            }
        }
    }

    @Test
    fun notSampledSpanIsNotExemplar() {
        tracerProvider(Sampler.alwaysOff()).use { provider ->
            val span = provider.get("test").spanBuilder("request").startSpan()
            try {
                span.makeCurrent().use {
                    assertThat(spanContext.isCurrentSpanSampled).isFalse()
                }
            } finally {
                span.end()
            }
        }
    }

    // span processor 가 없으면 SDK가 기록하지 않는 빈 span 을 돌려주므로 하나 붙인다
    private fun tracerProvider(sampler: Sampler): SdkTracerProvider = SdkTracerProvider.builder()
        .setSampler(sampler)
        .addSpanProcessor(SimpleSpanProcessor.create(InMemorySpanExporter.create()))
        .build()
}
