package com.example.demo.application.services;

import com.example.demo.domain.user.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class MercadoPagoService {

    private static final Logger log = LoggerFactory.getLogger(MercadoPagoService.class);
    private static final String MP_BASE_URL = "https://api.mercadopago.com";

    private final RestClient restClient;

    @Value("${mercadopago.access-token}")
    private String accessToken;

    @Value("${mercadopago.public-key}")
    private String publicKey;

    @Value("${mercadopago.sandbox:false}")
    private boolean sandbox;

    @Value("${app.base-url}")
    private String appBaseUrl;

    @Value("${app.frontend.url}")
    private String frontendUrl;

    @Value("${mercadopago.plan-url:https://www.mercadopago.com.ar/subscriptions/checkout?preapproval_plan_id=ad2d7a186bac4013bc75f40b76759b1b}")
    private String planUrl;

    // TODO: hardcodeado a propósito por ahora — se va a reemplazar por la
    // integración de medios de pago de un banco más adelante, momento en
    // el que esto deja de ser Mercado Pago por completo.
    @Value("${mercadopago.creator-plan-url:https://www.mercadopago.com.ar/subscriptions/checkout?preapproval_plan_id=361bed10c37d4719818bb86388044ff0}")
    private String creatorPlanUrl;

    // Precio del pago único de Premium por 1 año. Se puede cambiar con la variable
    // de entorno SUBSCRIPTION_ANNUAL_PRICE sin tocar el código (sirve para probar).
    @Value("${subscription.annual-price:11999}")
    private BigDecimal annualPrice;

    public MercadoPagoService() {
        this.restClient = RestClient.builder()
                .baseUrl(MP_BASE_URL)
                .build();
    }

    /**
     * Devuelve la URL del plan de suscripción correspondiente.
     * El usuario paga con cualquier cuenta de MP sin restricción de email.
     * El webhook llega con el preapproval_id y payer_email del pagador.
     *
     * @param planName "Premium" o "Creator" — determina a qué URL de checkout
     *                 se dirige al usuario.
     */
    public Map<String, Object> createSubscription(User user, String planName) {
        log.info("🔄 Iniciando suscripción a {} para usuario: {}", planName, user.getEmail());

        String urlElegida = "Creator".equalsIgnoreCase(planName) ? creatorPlanUrl : planUrl;

        Map<String, Object> result = new HashMap<>();
        result.put("preapprovalId", null);
        result.put("initPoint", urlElegida);
        result.put("publicKey", publicKey);
        result.put("sandbox", sandbox);
        return result;
    }

    /**
     * Pago único de Premium por 1 año (Checkout Pro, sin renovación automática).
     * La referencia lleva el id del usuario: el webhook sabe a quién acreditarle
     * el año sin depender de que coincida el email de Mercado Pago.
     */
    public Map<String, Object> createAnnualCheckout(User user) {
        log.info("🔄 Iniciando pago anual de Premium para usuario: {}", user.getEmail());

        String volver = frontendUrl + "/dashboard.html?premium=1";

        Map<String, Object> item = new HashMap<>();
        item.put("title", "Cinemarketer Premium - 1 año");
        item.put("description", "Un año de Premium. Pago único, sin renovación automática.");
        item.put("quantity", 1);
        item.put("currency_id", "ARS");
        item.put("unit_price", annualPrice);

        Map<String, Object> body = new HashMap<>();
        body.put("items", List.of(item));
        body.put("external_reference", "PREMIUM_ANUAL:" + user.getId());
        body.put("payer", Map.of("email", user.getEmail()));
        body.put("back_urls", Map.of("success", volver, "failure", volver, "pending", volver));
        // Mercado Pago solo acepta la redirección automática hacia direcciones https
        // públicas. En local (localhost) la omitimos: el usuario ve un botón "Volver al sitio".
        if (volver.startsWith("https://")) {
            body.put("auto_return", "approved");
        }
        body.put("notification_url", appBaseUrl + "/api/webhooks/mercadopago");
        body.put("statement_descriptor", "CINEMARKETER");

        try {
            Map<?, ?> response = restClient.post()
                    .uri("/checkout/preferences")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .body(body)
                    .retrieve()
                    .body(Map.class);

            if (response == null || response.get("init_point") == null) {
                throw new RuntimeException("Mercado Pago no devolvió el link de pago");
            }
            Map<String, Object> result = new HashMap<>();
            result.put("initPoint", response.get("init_point"));
            return result;

        } catch (Exception e) {
            log.error("❌ Error creando pago anual MP: {}", e.getMessage());
            throw new RuntimeException("Error al crear el pago en Mercado Pago");
        }
    }

    public Map<String, Object> getSubscription(String preapprovalId) {
        log.info("🔍 Consultando suscripción MP: {}", preapprovalId);

        try {
            Map<?, ?> response = restClient.get()
                    .uri("/preapproval/" + preapprovalId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .retrieve()
                    .body(Map.class);

            Map<String, Object> result = new HashMap<>();
            if (response != null) {
                result.put("id", response.get("id"));
                result.put("status", response.get("status"));
                result.put("nextPaymentDate", response.get("next_payment_date"));
                result.put("lastModified", response.get("last_modified"));
                result.put("payerEmail", response.get("payer_email"));
                // Clave para distinguir a qué plan (Premium/Creator) pertenece
                // este preapproval, cuando el webhook no tiene registro local previo.
                result.put("preapprovalPlanId", response.get("preapproval_plan_id"));
            }
            return result;

        } catch (Exception e) {
            log.error("❌ Error consultando suscripción MP {}: {}", preapprovalId, e.getMessage());
            throw new RuntimeException("Error al consultar suscripción en Mercado Pago");
        }
    }

    public void cancelSubscription(String preapprovalId) {
        log.info("🚫 Cancelando suscripción MP: {}", preapprovalId);

        try {
            restClient.put()
                    .uri("/preapproval/" + preapprovalId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .body(Map.of("status", "cancelled"))
                    .retrieve()
                    .toBodilessEntity();

            log.info("✅ Suscripción MP cancelada: {}", preapprovalId);

        } catch (Exception e) {
            log.error("❌ Error cancelando suscripción MP {}: {}", preapprovalId, e.getMessage());
            throw new RuntimeException("Error al cancelar suscripción en Mercado Pago");
        }
    }

    public Map<String, Object> getPayment(String paymentId) {
        log.info("🔍 Consultando pago MP: {}", paymentId);

        try {
            Map<?, ?> response = restClient.get()
                    .uri("/v1/payments/" + paymentId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .retrieve()
                    .body(Map.class);

            Map<String, Object> result = new HashMap<>();
            if (response != null) {
                result.put("id", response.get("id"));
                result.put("status", response.get("status"));
                result.put("transactionAmount", response.get("transaction_amount"));
                result.put("dateApproved", response.get("date_approved"));
                result.put("preapprovalId", response.get("preapproval_id"));
                result.put("externalReference", response.get("external_reference"));
// Para pagos de suscripciones, el preapproval_id está en otro lugar
                Map<?, ?> poi = (Map<?, ?>) response.get("point_of_interaction");
                if (poi != null) {
                    Map<?, ?> txData = (Map<?, ?>) poi.get("transaction_data");
                    if (txData != null && result.get("preapprovalId") == null) {
                        result.put("preapprovalId", txData.get("subscription_id"));
                    }
                }
                // El pago en sí no trae el preapproval_plan_id directo — hay
                // que consultar el preapproval asociado para conseguirlo.
                Object preapprovalIdParaPlan = result.get("preapprovalId");
                if (preapprovalIdParaPlan != null) {
                    try {
                        Map<String, Object> subInfo = getSubscription(preapprovalIdParaPlan.toString());
                        result.put("preapprovalPlanId", subInfo.get("preapprovalPlanId"));
                    } catch (Exception ignored) {
                        // Si falla, seguimos sin ese dato — confirmarSuscripcionPendiente
                        // caerá al fallback de Premium, mismo comportamiento que antes.
                    }
                }
// Email del pagador
                Map<?, ?> payer = (Map<?, ?>) response.get("payer");
                if (payer != null) {
                    result.put("payerEmail", payer.get("email"));
                }
            }
            return result;

        } catch (Exception e) {
            log.error("❌ Error consultando pago MP {}: {}", paymentId, e.getMessage());
            throw new RuntimeException("Error al consultar pago en Mercado Pago");
        }
    }

    public String getPublicKey() { return publicKey; }
    public boolean isSandbox() { return sandbox; }
}