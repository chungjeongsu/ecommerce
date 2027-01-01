package com.ecommerce.project.payment.internal.infra.client;

import com.ecommerce.project.payment.internal.infra.request.PgApprovalReq;
import com.ecommerce.project.payment.internal.infra.request.TossApprovalReq;
import com.ecommerce.project.payment.internal.infra.response.PgPaymentRes;
import com.ecommerce.project.payment.internal.infra.response.TossPaymentRes;
import com.ecommerce.project.payment.internal.infra.response.TossErrorRes;
import java.util.function.Supplier;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

public class TossPgClientImpl implements PgClient {
    private final RestClient client;
    private final JsonMapper mapper = JsonMapper.builder().build();

    public TossPgClientImpl(RestClient client) { this.client = client; }

    @Override
    public PgPaymentRes approve(PgApprovalReq request) {
        return execute(() -> client.post().uri("/v1/payments/confirm")
                .contentType(MediaType.APPLICATION_JSON)
                .header("Idempotency-Key", request.idempotencyKey())
                .body(new TossApprovalReq(request.pgPaymentKey(), request.pgOrderId(), request.amount())));
    }

    @Override
    public PgPaymentRes findByPaymentKey(String key) {
        return execute(() -> client.get().uri("/v1/payments/{key}", key));
    }

    @Override
    public PgPaymentRes findByOrderId(String orderId) {
        return execute(() -> client.get().uri("/v1/payments/orders/{orderId}", orderId));
    }

    private PgPaymentRes execute(Supplier<RestClient.RequestHeadersSpec<?>> request) {
        try {
            return request.get().exchange((req, response) -> {
                int status = response.getStatusCode().value();
                if (status < 200 || status >= 300) {
                    // Never retain an upstream body or exception as a cause.
                    String code = null;
                    try {
                        var error = mapper.readTree(response.getBody());
                        var value = new TossErrorRes(error.path("code").asText());
                        code = switch (value.code()) {
                            case "ALREADY_PROCESSED_PAYMENT", "NOT_FOUND_PAYMENT", "IDEMPOTENT_REQUEST_PROCESSING",
                                 "UNAUTHORIZED_KEY", "INVALID_API_KEY", "FORBIDDEN_REQUEST" -> value.code();
                            default -> null;
                        };
                    } catch (Exception ignored) {
                        // An unrecognized error body has no safe diagnostic code.
                    }
                    throw new PgClientException(status, code);
                }
                var body = mapper.readTree(response.getBody());
                if (body == null || !body.isObject()) throw new PgClientException(null, "PROTOCOL_ERROR");
                for (String field : new String[]{"paymentKey", "orderId", "status"}) {
                    if (!body.path(field).isTextual() || body.path(field).asText().isBlank())
                        throw new PgClientException(null, "PROTOCOL_ERROR");
                }
                var value = new TossPaymentRes(body.path("paymentKey").asText(), body.path("orderId").asText(),
                        body.path("totalAmount"), body.path("status").asText());
                if (!value.totalAmount().isIntegralNumber() || !value.totalAmount().canConvertToLong())
                    throw new PgClientException(null, "PROTOCOL_ERROR");
                var mapped = switch (value.status()) {
                    case "DONE" -> PgPaymentRes.Status.SUCCESS;
                    case "ABORTED" -> PgPaymentRes.Status.FINAL_FAILURE;
                    case "EXPIRED" -> PgPaymentRes.Status.EXPIRED;
                    case "READY", "IN_PROGRESS", "WAITING_FOR_DEPOSIT" -> PgPaymentRes.Status.IN_PROGRESS;
                    default -> PgPaymentRes.Status.UNKNOWN;
                };
                return new PgPaymentRes(value.paymentKey(), value.orderId(), value.totalAmount().longValue(), mapped, value.status());
            });
        } catch (PgClientException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new PgClientException(null, "TRANSPORT_OR_PROTOCOL_ERROR");
        }
    }
}
