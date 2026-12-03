package com.example.template.common.config

import io.micrometer.observation.ObservationPredicate
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.server.observation.ServerRequestObservationContext
import io.prometheus.metrics.tracer.common.SpanContext as PrometheusSpanContext

@Configuration(proxyBeanMethods = false)
class ObservationConfig {

    // 메트릭 수집(/actuator/prometheus) 요청은 15초마다 오므로 http.server.requests 메트릭에서 뺀다.
    // 트레이스는 에이전트가 만들므로 여기서 걸러지지 않는다. Alloy(infra/observability)의 tail_sampling 이 통째로 버린다
    @Bean
    fun skipActuatorObservations() = ObservationPredicate { _, context ->
        // is 검사 뒤에는 스마트 캐스트로 context 를 ServerRequestObservationContext 로 바로 쓴다 (자바의 instanceof 패턴과 같음)
        // carrier 는 Spring 이 @Nullable 로 표시해 둬서 코틀린은 ?. 없이 쓰지 못하게 막는다 (자바는 경고 없이 통과)
        !(context is ServerRequestObservationContext && context.carrier?.requestURI?.startsWith("/actuator") == true)
    }

    // Prometheus 메트릭 exemplar 에 에이전트가 만든 트레이스 id 를 넣는다
    @Bean
    fun openTelemetrySpanContext(): PrometheusSpanContext = OpenTelemetrySpanContext()
}
