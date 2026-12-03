package com.example.template.common.web

import com.example.template.TestcontainersConfiguration
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Import
import org.testcontainers.junit.jupiter.Testcontainers
import java.net.Socket

// 쿼리 문자열 디코딩은 Tomcat이 하므로 MockMvc로는 재현되지 않는다. 실제 HTTP로 보낸다
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration::class)
@Testcontainers(disabledWithoutDocker = true)
@ExtendWith(OutputCaptureExtension::class)
class MalformedQueryStringTests {

    @LocalServerPort
    private var port: Int = 0

    @Test
    fun malformedPercentEncodingIsBadRequest(output: CapturedOutput) {
        // java.net.URI는 깨진 인코딩을 거부하므로 요청줄을 그대로 보낸다
        val response = sendRaw(
            "GET /api/items?cursor=%%% HTTP/1.1\r\n" +
                "Host: localhost\r\n" +
                "Accept: application/json\r\n" +
                "Connection: close\r\n\r\n",
        )

        assertThat(response).startsWith("HTTP/1.1 400")
        assertThat(response).contains("application/problem+json")
        assertThat(output).doesNotContain("unhandled exception")
    }

    private fun sendRaw(request: String): String = Socket("localhost", port).use { socket ->
        socket.getOutputStream().apply {
            write(request.toByteArray(Charsets.US_ASCII))
            flush()
        }
        socket.getInputStream().readAllBytes().toString(Charsets.UTF_8)
    }
}
