package com.ecommerce.project.payment.internal.infra.client;

import com.ecommerce.project.payment.internal.config.*;
import com.ecommerce.project.payment.internal.infra.request.PgApprovalReq;
import com.ecommerce.project.payment.internal.infra.response.PgPaymentRes;
import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import static org.assertj.core.api.Assertions.*;

class TossPgClientImplTest {
    HttpServer server;
    TossPgClientImpl client;
    String response;
    int status;
    String method, path, authorization, idempotency, body, contentType;
    AtomicInteger requests;
    CountDownLatch release;
    boolean disconnect;

    @BeforeEach
    void setup() throws Exception {
        response = "{\"paymentKey\":\"actual-key\",\"orderId\":\"actual-order\",\"totalAmount\":15000,\"status\":\"DONE\",\"extra\":true}";
        status = 200;
        requests = new AtomicInteger();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            requests.incrementAndGet();
            method = exchange.getRequestMethod();
            contentType = exchange.getRequestHeaders().getFirst("Content-Type");
            path = exchange.getRequestURI().getRawPath();
            authorization = exchange.getRequestHeaders().getFirst("Authorization");
            idempotency = exchange.getRequestHeaders().getFirst("Idempotency-Key");
            body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            try {
                if (disconnect) return;
                if (release != null) release.await(3, TimeUnit.SECONDS);
                byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, bytes.length);
                exchange.getResponseBody().write(bytes);
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            finally { exchange.close(); }
        });
        server.start();
        client = new TossPgConfig().tossPgClient(new TossPgProperties(
                URI.create("http://127.0.0.1:" + server.getAddress().getPort()), "test-secret",
                Duration.ofMillis(150), Duration.ofMillis(200)));
    }

    @AfterEach
    void stop() {
        if (release != null) release.countDown();
        server.stop(0);
    }

    @Test
    @DisplayName("승인 요청은 인증과 기존 멱등키 및 외부 JSON 계약을 전달한다")
    void approvalContract() {
        // given
        var request = new PgApprovalReq("key", "order", 15000, "same-key");
        // when
        var result = client.approve(request);
        // then
        assertThat(method).isEqualTo("POST");
        assertThat(contentType).startsWith("application/json");
        assertThat(path).isEqualTo("/v1/payments/confirm");
        assertThat(authorization).isEqualTo("Basic " + Base64.getEncoder().encodeToString("test-secret:".getBytes(StandardCharsets.UTF_8)));
        assertThat(idempotency).isEqualTo("same-key");
        assertThat(tools.jackson.databind.json.JsonMapper.builder().build().readTree(body))
                .isEqualTo(tools.jackson.databind.json.JsonMapper.builder().build().readTree("{\"paymentKey\":\"key\",\"orderId\":\"order\",\"amount\":15000}"));
        assertThat(result).isEqualTo(new PgPaymentRes("actual-key", "actual-order", 15000, PgPaymentRes.Status.SUCCESS, "DONE"));
        assertThat(requests.get()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @DisplayName("두 조회는 식별자를 하나의 경로 변수로 인코딩하고 실제 응답을 보존한다")
    void queries(boolean order) {
        // given
        String identifier = "id/with ?#%";
        // when
        var result = order ? client.findByOrderId(identifier) : client.findByPaymentKey(identifier);
        // then
        assertThat(method).isEqualTo("GET");
        assertThat(path).isEqualTo("/v1/payments/" + (order ? "orders/" : "") + "id%2Fwith%20%3F%23%25");
        assertThat(authorization).isEqualTo("Basic " + Base64.getEncoder().encodeToString("test-secret:".getBytes(StandardCharsets.UTF_8)));
        assertThat(idempotency).isNull();
        assertThat(result.pgOrderId()).isEqualTo("actual-order");
        assertThat(result.pgPaymentKey()).isEqualTo("actual-key");
        assertThat(result.amount()).isEqualTo(15000);
    }

    @ParameterizedTest
    @CsvSource({"DONE,SUCCESS", "ABORTED,FINAL_FAILURE", "EXPIRED,EXPIRED", "READY,IN_PROGRESS", "IN_PROGRESS,IN_PROGRESS", "WAITING_FOR_DEPOSIT,IN_PROGRESS", "CANCELED,UNKNOWN", "PARTIAL_CANCELED,UNKNOWN", "NEW_STATUS,UNKNOWN"})
    @DisplayName("PG 상태를 승인 도메인 계약으로 변환하고 원문 상태를 보존한다")
    void states(String raw, PgPaymentRes.Status expected) {
        // given
        response = response.replace("DONE", raw);
        // when
        var result = client.findByPaymentKey("key");
        // then
        assertThat(result.status()).isEqualTo(expected);
        assertThat(result.rawStatus()).isEqualTo(raw);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "broken", "{}", "null", "[]", "{\"paymentKey\":\"x\",\"orderId\":\"o\",\"status\":\"DONE\"}", "null", "1.1", "9223372036854775808", "\"100\""})
    @DisplayName("빈 응답과 잘못된 필수 필드 및 비정수 금액은 결제 결과로 만들지 않는다")
    void invalid(String value) {
        // given
        response = switch (value) {
            case "null", "1.1", "9223372036854775808", "\"100\"" -> response.replace("15000", value);
            default -> value;
        };
        // when & then
        assertThatThrownBy(() -> client.findByPaymentKey("key")).isInstanceOf(PgClientException.class).hasCause(null);
    }

    @ParameterizedTest
    @ValueSource(ints = {302, 400, 401, 403, 404, 409, 429, 500, 503})
    @DisplayName("HTTP 오류는 민감한 본문과 원인 예외 없이 반환하며 재시도하지 않는다")
    void errors(int code) {
        // given
        status = code;
        response = "test-secret Authorization private upstream body";
        // when & then
        var thrown = catchThrowable(() -> client.approve(new PgApprovalReq("k", "o", 1, "idem")));
        assertThat(thrown).isInstanceOf(PgClientException.class).hasCause(null);
        assertThat(((PgClientException) thrown).getHttpStatus()).isEqualTo(code);
        assertThat(thrown.toString()).doesNotContain("test-secret", "Authorization", response);
        assertThat(requests.get()).isEqualTo(1);
    }

    @Test
    @DisplayName("응답 지연은 제한 시간 내 예외로 종료하고 승인을 재시도하지 않는다")
    void timeout() {
        // given
        release = new CountDownLatch(1);
        // when & then
        org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(Duration.ofSeconds(2), () ->
                assertThatThrownBy(() -> client.approve(new PgApprovalReq("k", "o", 1, "idem")))
                        .isInstanceOf(PgClientException.class).hasCause(null));
        assertThat(requests.get()).isEqualTo(1);
    }

    @Test
    @DisplayName("승인 전송 후 연결이 끊겨도 승인 요청을 자동 재전송하지 않는다")
    void connectionClosedAfterRequest() {
        // given
        disconnect = true;
        // when & then
        assertThatThrownBy(() -> client.approve(new PgApprovalReq("k", "o", 1, "idem")))
                .isInstanceOf(PgClientException.class).hasCause(null);
        assertThat(requests.get()).isEqualTo(1);
    }

    @Test
    @DisplayName("연결 실패는 결제 상태를 만들지 않고 통신 예외로 반환한다")
    void disconnected() {
        // given
        server.stop(0);
        // when & then
        assertThatThrownBy(() -> client.findByOrderId("order")).isInstanceOf(PgClientException.class).hasCause(null);
    }
    @ParameterizedTest
    @CsvSource({"paymentKey,blank", "orderId,blank", "status,blank", "paymentKey,missing", "orderId,missing", "status,missing", "paymentKey,number", "orderId,number", "status,number"})
    @DisplayName("식별자와 상태는 누락 없이 비어 있지 않은 문자열이어야 한다")
    void requiredText(String field, String invalidType) {
        // given
        var mapper = tools.jackson.databind.json.JsonMapper.builder().build();
        var json = (tools.jackson.databind.node.ObjectNode) mapper.readTree(response);
        switch (invalidType) {
            case "missing" -> json.remove(field);
            case "number" -> json.put(field, 42);
            default -> json.put(field, " ");
        }
        response = json.toString();
        // when & then
        assertThatThrownBy(() -> client.findByOrderId("order")).isInstanceOf(PgClientException.class);
    }

    @ParameterizedTest
    @CsvSource({"400,ALREADY_PROCESSED_PAYMENT", "401,UNAUTHORIZED_KEY", "403,FORBIDDEN_REQUEST", "404,NOT_FOUND_PAYMENT", "409,IDEMPOTENT_REQUEST_PROCESSING"})
    @DisplayName("알려진 PG 오류 코드만 정제하여 전달하고 오류 메시지는 폐기한다")
    void safeCode(int http, String code) {
        // given
        status = http;
        response = "{\"code\":\"" + code + "\",\"message\":\"test-secret\"}";
        // when
        var thrown = (PgClientException) catchThrowable(() -> client.findByOrderId("order"));
        // then
        assertThat(thrown.getErrorCode()).isEqualTo(code);
        assertThat(thrown).hasCause(null);
        assertThat(thrown.toString()).doesNotContain("test-secret");
    }
}
