package com.example.demo.application.services;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private static final String BREVO_API_URL = "https://api.brevo.com/v3/smtp/email";
    private static final String LOGO_URL = "https://cinemarketer.com.ar/assets/images/isologotipoBannerMail.jpg";

    private final RestClient restClient;

    @Value("${brevo.api-key}")
    private String brevoApiKey;

    @Value("${app.base-url:http://localhost:8080}")
    private String baseUrl;

    @Value("${app.mail.from:info@cinemarketer.com.ar}")
    private String mailFrom;

    @Value("${app.frontend.url:https://cinemarketer.com.ar}")
    private String frontendUrl;

    @Value("${app.cine.url:https://cines.cinemarketer.com.ar}")
    private String cineUrl;

    public EmailService() {
        this.restClient = RestClient.builder().build();
    }

    private String buildHtml(String bodyContent) {
        return "<!DOCTYPE html>" +
                "<html lang='es'><head><meta charset='UTF-8'>" +
                "<meta name='viewport' content='width=device-width, initial-scale=1.0'>" +
                "<title>Cinemarketer</title></head>" +
                "<body style='margin:0;padding:0;background-color:#f4f4f4;font-family:Arial,sans-serif;'>" +
                "<table width='100%' cellpadding='0' cellspacing='0' style='background-color:#f4f4f4;padding:30px 0;'>" +
                "<tr><td align='center'>" +
                "<table width='600' cellpadding='0' cellspacing='0' style='max-width:600px;width:100%;background-color:#ffffff;border-radius:8px;overflow:hidden;'>" +
                "<tr><td align='center' style='background-color:#ffffff;padding:28px 40px;border-bottom:1px solid #eeeeee;'>" +
                "<img src='" + LOGO_URL + "' alt='Cinemarketer' width='260' style='display:block;max-width:260px;height:auto;'/>" +
                "</td></tr>" +
                "<tr><td style='padding:36px 40px 28px;color:#222222;font-size:15px;line-height:1.7;'>" +
                bodyContent +
                "</td></tr>" +
                "<tr><td align='center' style='background-color:#f9f9f9;padding:20px 40px;border-top:1px solid #eeeeee;'>" +
                "<p style='margin:0;font-size:12px;color:#999999;'>© 2026 Cinemarketer. Todos los derechos reservados.</p>" +
                "<p style='margin:6px 0 0;font-size:12px;color:#999999;'>" +
                "<a href='https://cinemarketer.com.ar' style='color:#e23232;text-decoration:none;'>cinemarketer.com.ar</a>" +
                "</p>" +
                "</td></tr>" +
                "</table>" +
                "</td></tr></table>" +
                "</body></html>";
    }

    private void sendHtml(String to, String subject, String htmlBody) {
        try {
            Map<String, Object> payload = new java.util.HashMap<>();
            payload.put("sender",      Map.of("name", "Cinemarketer", "email", mailFrom));
            payload.put("to",          List.of(Map.of("email", to)));
            payload.put("subject",     subject);
            payload.put("htmlContent", buildHtml(htmlBody));
            payload.put("trackClicks", false);
            payload.put("trackOpens",  false);

            restClient.post()
                    .uri(BREVO_API_URL)
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .header("api-key", brevoApiKey)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();

            log.info("✅ Email enviado a: {}", to);
        } catch (Exception e) {
            log.error("ERROR ENVIANDO MAIL: {}", e.getMessage(), e);
            throw new RuntimeException("Error al enviar email: " + e.getMessage(), e);
        }
    }

    private String btn(String url, String label) {
        return "<div style='text-align:center;margin:28px 0;'>" +
                "<a href='" + url + "' style='background-color:#e23232;color:#ffffff;text-decoration:none;" +
                "padding:13px 32px;border-radius:6px;font-size:15px;font-weight:bold;display:inline-block;'>" +
                label + "</a></div>";
    }

    public void sendVerificationEmail(String to, String token) {
        sendVerificationEmail(to, token, null);
    }

    // volver: página a la que vuelve después de verificar e ingresar (ya validada por quien llama).
    public void sendVerificationEmail(String to, String token, String volver) {
        String verificationUrl = baseUrl + "/api/auth/verify?token=" + token
                + (volver == null ? "" : "&volver=" + java.net.URLEncoder.encode(volver, java.nio.charset.StandardCharsets.UTF_8));
        String body = "<p>Hola,</p>" +
                "<p>Gracias por registrarte en <strong>Cinemarketer</strong>. Por favor verificá tu cuenta haciendo clic en el siguiente botón:</p>" +
                btn(verificationUrl, "Verificar mi cuenta") +
                "<p style='font-size:13px;color:#888888;'>Si no creaste una cuenta, podés ignorar este mensaje.</p>";
        sendHtml(to, "Cinemarketer - Verificá tu cuenta", body);
    }

    public void sendSelfServiceLoginEmail(String to, String token) {
        String url = baseUrl + "/api/self-service/verify-redirect?token=" + token;
        String body = "<p>Hola,</p>" +
                "<p>Recibimos una solicitud para acceder al <strong>Centro de Autogestión de Premios</strong> de Cinemarketer.</p>" +
                "<p>Para continuar y coordinar la entrega de tu premio, hacé clic en el siguiente botón:</p>" +
                btn(url, "Acceder a mi premio") +
                "<p style='font-size:13px;color:#888888;'>Este enlace es válido por 15 minutos. Si no solicitaste esto, podés ignorar este mensaje.</p>";
        sendHtml(to, "Cinemarketer - Accedé a tu premio", body);
    }

    public void sendEmailChangeVerification(String to, String token) {
        String verificationUrl = baseUrl + "/api/auth/verify?token=" + token;
        String body = "<p>Hola,</p>" +
                "<p>Recibimos una solicitud para cambiar el email asociado a tu cuenta de <strong>Cinemarketer</strong>.</p>" +
                "<p>Para confirmar tu nueva dirección de correo, hacé clic en el siguiente botón:</p>" +
                btn(verificationUrl, "Confirmar nuevo email") +
                "<p style='font-size:13px;color:#888888;'>Si no realizaste este cambio, te recomendamos ingresar a tu cuenta y revisar tu configuración.</p>";
        sendHtml(to, "Cinemarketer - Confirmá tu nuevo email", body);
    }

    public void sendPasswordResetEmail(String to, String token) {
        String resetUrl = baseUrl + "/api/auth/reset-password-redirect?token=" + token;
        String body = "<p>Hola,</p>" +
                "<p>Recibimos una solicitud para restablecer la contraseña de tu cuenta en <strong>Cinemarketer</strong>.</p>" +
                "<p>Para crear una nueva contraseña, hacé clic en el siguiente botón:</p>" +
                btn(resetUrl, "Restablecer contraseña") +
                "<p style='font-size:13px;color:#888888;'>Este enlace es válido por 24 horas. Si no solicitaste este cambio, podés ignorar este mensaje — tu contraseña actual seguirá siendo la misma.</p>";
        sendHtml(to, "Cinemarketer - Restablecer contraseña", body);
    }

    public void sendCommentRemovedEmail(String to, String userName, String commentContent, String adminReason) {
        String preview = commentContent.length() > 200 ? commentContent.substring(0, 200) + "..." : commentContent;
        String body = "<p>Hola <strong>" + userName + "</strong>,</p>" +
                "<p>Te informamos que uno de tus comentarios en Cinemarketer fue eliminado por no cumplir con nuestras políticas de convivencia.</p>" +
                "<div style='background-color:#f9f9f9;border-left:4px solid #e23232;padding:14px 18px;margin:20px 0;border-radius:4px;'>" +
                "<p style='margin:0 0 6px;font-size:13px;color:#888888;'>Comentario eliminado:</p>" +
                "<p style='margin:0;font-style:italic;color:#444444;'>\"" + preview + "\"</p>" +
                "</div>" +
                "<p><strong>Motivo:</strong> " + adminReason + "</p>" +
                "<p style='font-size:13px;color:#888888;'>Si tenés alguna consulta al respecto, podés comunicarte desde el módulo <em>Mis Consultas</em> en tu cuenta.</p>";
        sendHtml(to, "Cinemarketer - Tu comentario fue eliminado", body);
    }

    public void sendAccountDeletionEmail(String to, String userName) {
        String body = "<p>Hola <strong>" + userName + "</strong>,</p>" +
                "<p>Te confirmamos que tu cuenta en <strong>Cinemarketer</strong> ha sido eliminada exitosamente junto con todos tus datos.</p>" +
                "<p>Si no realizaste esta acción o creés que fue un error, comunicate con nosotros a " +
                "<a href='mailto:info@cinemarketer.com.ar' style='color:#e23232;'>info@cinemarketer.com.ar</a>.</p>" +
                "<p>Fue un placer tenerte en nuestra comunidad. ¡Hasta pronto!</p>";
        sendHtml(to, "Cinemarketer - Tu cuenta fue eliminada", body);
    }

    public void sendRedemptionCompletedEmail(String to, String userName, String rewardName, String code) {
        String body = "<p>Hola <strong>" + userName + "</strong>,</p>" +
                "<p>Tu premio <strong>\"" + rewardName + "\"</strong> ya fue entregado y está en tu poder.</p>" +
                "<div style='background-color:#f9f9f9;border:1px solid #eeeeee;padding:16px 20px;margin:20px 0;border-radius:6px;text-align:center;'>" +
                "<p style='margin:0 0 4px;font-size:13px;color:#888888;'>Código de canje</p>" +
                "<p style='margin:0;font-size:22px;font-weight:bold;color:#222222;letter-spacing:2px;'>" + code + "</p>" +
                "</div>" +
                "<p>Gracias por participar en Cinemarketer. ¡Seguí acumulando puntos!</p>";
        sendHtml(to, "Cinemarketer - Tu premio fue entregado", body);
    }

    public void sendPremiumRedemptionEmail(String to, String userName, String rewardName, String code) {
        String body = "<p>Hola <strong>" + userName + "</strong>,</p>" +
                "<p>¡Canjeaste exitosamente el premio premium <strong>\"" + rewardName + "\"</strong>!</p>" +
                "<div style='background-color:#f9f9f9;border:1px solid #eeeeee;padding:16px 20px;margin:20px 0;border-radius:6px;text-align:center;'>" +
                "<p style='margin:0 0 4px;font-size:13px;color:#888888;'>Tu código de canje</p>" +
                "<p style='margin:0;font-size:22px;font-weight:bold;color:#222222;letter-spacing:2px;'>" + code + "</p>" +
                "</div>" +
                "<p>Coordiná vos mismo cuándo y dónde retirarlo desde nuestro Centro de Autogestión de Premios:</p>" +
                btn(frontendUrl + "/centro-autogestion.html", "Coordinar la entrega") +
                "<p style='font-size:13px;color:#888888;'>Vas a poder identificarte con este mismo mail, sin necesidad de darnos ningún dato por otro canal.</p>";
        sendHtml(to, "Cinemarketer - ¡Canjeaste un premio premium!", body);
    }

    public void sendDrawWinnerEmail(String to, String userName, String rewardName) {
        String body = "<p>Hola <strong>" + userName + "</strong>,</p>" +
                "<p style='font-size:18px;font-weight:bold;color:#e23232;'>¡Felicitaciones!</p>" +
                "<p>Fuiste seleccionado como ganador del sorteo <strong>\"" + rewardName + "\"</strong>.</p>" +
                "<p>Nuestro equipo se pondrá en contacto con vos a la brevedad para coordinar la entrega del premio.</p>";
        sendHtml(to, "Cinemarketer - ¡Ganaste el sorteo!", body);
    }

    public void sendRedemptionConfirmationEmail(String to, String userName, String rewardName, String code) {
        String body = "<p>Hola <strong>" + userName + "</strong>,</p>" +
                "<p>¡Canjeaste exitosamente el premio <strong>\"" + rewardName + "\"</strong>!</p>" +
                "<div style='background-color:#f9f9f9;border:1px solid #eeeeee;padding:16px 20px;margin:20px 0;border-radius:6px;text-align:center;'>" +
                "<p style='margin:0 0 4px;font-size:13px;color:#888888;'>Tu código de canje</p>" +
                "<p style='margin:0;font-size:22px;font-weight:bold;color:#222222;letter-spacing:2px;'>" + code + "</p>" +
                "</div>" +
                "<p>Coordiná vos mismo cuándo y dónde retirarlo desde nuestro Centro de Autogestión de Premios:</p>" +
                btn(frontendUrl + "/centro-autogestion.html", "Coordinar la entrega") +
                "<p style='font-size:13px;color:#888888;'>Vas a poder identificarte con este mismo mail, sin necesidad de darnos ningún dato por otro canal.</p>";
        sendHtml(to, "Cinemarketer - ¡Canjeaste un premio!", body);
    }

    public void sendPremiumRedemptionCompletedEmail(String to, String userName, String rewardName, String code) {
        String body = "<p>Hola <strong>" + userName + "</strong>,</p>" +
                "<p>Tu premio premium <strong>\"" + rewardName + "\"</strong> ya fue entregado y está en tu poder.</p>" +
                "<div style='background-color:#f9f9f9;border:1px solid #eeeeee;padding:16px 20px;margin:20px 0;border-radius:6px;text-align:center;'>" +
                "<p style='margin:0 0 4px;font-size:13px;color:#888888;'>Código de canje</p>" +
                "<p style='margin:0;font-size:22px;font-weight:bold;color:#222222;letter-spacing:2px;'>" + code + "</p>" +
                "</div>" +
                "<p>Gracias por ser parte de Cinemarketer Premium. ¡Seguí disfrutando los beneficios!</p>";
        sendHtml(to, "Cinemarketer - Tu premio premium fue entregado", body);
    }

    public void sendDrawWinnerSustitutoEmail(String to, String userName, String rewardName) {
        String body = "<p>Hola <strong>" + userName + "</strong>,</p>" +
                "<p style='font-size:18px;font-weight:bold;color:#e23232;'>¡Felicitaciones!</p>" +
                "<p>El ganador original del sorteo <strong>\"" + rewardName + "\"</strong> no pudo coordinar la entrega del premio, por lo que hemos decidido seleccionarte a vos como nuevo ganador/a.</p>" +
                "<p>Nuestro equipo se pondrá en contacto con vos a la brevedad para coordinar la entrega. ¡El premio es tuyo!</p>";
        sendHtml(to, "Cinemarketer - ¡Sos el nuevo ganador del sorteo!", body);
    }

    public void sendDrawDescalificadoEmail(String to, String userName, String rewardName) {
        String body = "<p>Hola <strong>" + userName + "</strong>,</p>" +
                "<p>Te informamos que lamentablemente no fue posible coordinar la entrega del premio del sorteo <strong>\"" + rewardName + "\"</strong> dentro de los plazos establecidos.</p>" +
                "<p>Por este motivo, el premio fue reasignado a otro participante del sorteo.</p>" +
                "<p style='font-size:13px;color:#888888;'>Seguí participando en los próximos sorteos de Cinemarketer. ¡Mucha suerte!</p>";
        sendHtml(to, "Cinemarketer - Actualización sobre el sorteo", body);
    }

    // ---------------------------------------------------------------------------------------------
    // Aviso de estreno: "la película que estabas esperando ya está en cartelera".
    // ---------------------------------------------------------------------------------------------

    // Escapa lo que viene de afuera (el título de TMDb, el nombre de la persona) antes de meterlo en el HTML.
    private static String esc(String texto) {
        if (texto == null) return "";
        return texto.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    // Solo se acepta una dirección https para una imagen o un botón; cualquier otra cosa se descarta.
    private static boolean esHttps(String url) {
        return url != null && url.startsWith("https://") && url.indexOf('\'') < 0 && url.indexOf('"') < 0
                && url.indexOf('<') < 0 && url.indexOf('>') < 0 && url.indexOf(' ') < 0;
    }

    /**
     * Cuerpo del mail de estreno (sin el marco con logo, que le pone sendHtml).
     *
     * @param posterUrl  póster de la película (https); si es null o no es https, el mail sale sin imagen
     * @param ctaUrl     a dónde lleva el botón; si es null, a Cartelera
     * @param extraHtml  lugar reservado para sumar después promociones de esa misma película (un bloque de HTML
     *                   ya armado y escapado por quien lo genera); null o vacío = no se agrega nada
     */
    String construirCuerpoEstreno(String userName, String movieTitle, String posterUrl, String ctaUrl, String extraHtml) {
        String titulo = esc(movieTitle == null || movieTitle.isBlank() ? "esa película" : movieTitle);
        String saludo = (userName == null || userName.isBlank()) ? "<p>Hola,</p>" : "<p>Hola <strong>" + esc(userName) + "</strong>,</p>";
        String destino = esHttps(ctaUrl) ? ctaUrl : frontendUrl + "/dashboard.html#cartelera";
        String poster = esHttps(posterUrl)
                ? "<div style='text-align:center;margin:22px 0 6px;'>" +
                "<img src='" + posterUrl + "' alt='" + titulo + "' width='180' " +
                "style='display:inline-block;width:180px;max-width:60%;height:auto;border-radius:8px;'/></div>"
                : "";
        return saludo +
                "<p style='font-size:18px;font-weight:bold;color:#e23232;'>¡Ya se estrenó lo que estabas esperando!</p>" +
                "<p><strong>\"" + titulo + "\"</strong> ya está en cartelera.</p>" +
                poster +
                (extraHtml == null ? "" : extraHtml) +
                btn(destino, "Ver en cartelera") +
                "<p style='font-size:13px;color:#888888;'>Te escribimos porque nos pediste que te avisáramos cuando se estrenara.</p>";
    }

    public void sendMovieReleasedEmail(String to, String userName, String movieTitle, String posterUrl, String ctaUrl, String extraHtml) {
        String asunto = "Cinemarketer - ¡Ya se estrenó " + (movieTitle == null || movieTitle.isBlank() ? "tu película" : movieTitle) + "!";
        sendHtml(to, asunto, construirCuerpoEstreno(userName, movieTitle, posterUrl, ctaUrl, extraHtml));
    }

    public void sendSubscriptionConfirmationEmail(String to, String confirmUrl, double amount) {
        String body = "<p>Hola,</p>" +
                "<p>Recibimos un pago de <strong>$" + (int) amount + "</strong> para <strong>Cinemarketer Premium</strong> desde esta dirección de email.</p>" +
                "<p>Para activar tu suscripción, hacé clic en el siguiente botón y confirmá tu cuenta de Cinemarketer:</p>" +
                btn(confirmUrl, "Activar mi suscripción Premium") +
                "<p style='font-size:13px;color:#888888;'>Este enlace es válido por 7 días. Si no realizaste este pago, podés ignorar este mensaje.</p>" +
                "<p style='font-size:13px;color:#888888;'>¿Necesitás ayuda? Escribinos a <a href='mailto:info@cinemarketer.com.ar' style='color:#e23232;'>info@cinemarketer.com.ar</a></p>";
        sendHtml(to, "Cinemarketer - Activá tu suscripción Premium", body);
    }

    public void sendAdminSubscriptionAlert(String mpPayerEmail, String mpPreapprovalId, double amount) {
        String body = "<p>Hola,</p>" +
                "<p>Se recibió un pago de suscripción Premium que <strong>no pudo asociarse automáticamente</strong> a ningún usuario de Cinemarketer.</p>" +
                "<div style='background-color:#fff8e1;border-left:4px solid #f59e0b;padding:14px 18px;margin:20px 0;border-radius:4px;'>" +
                "<p style='margin:0 0 8px;'><strong>Email de Mercado Pago:</strong> " + mpPayerEmail + "</p>" +
                "<p style='margin:0 0 8px;'><strong>Preapproval ID:</strong> " + mpPreapprovalId + "</p>" +
                "<p style='margin:0;'><strong>Monto:</strong> $" + (int) amount + "</p>" +
                "</div>" +
                "<p>Se envió un email de confirmación al pagador para que vincule su cuenta de Cinemarketer.</p>" +
                "<p style='font-size:13px;color:#888888;'>Si el usuario no confirma en 7 días, deberás activar la suscripción manualmente.</p>";
        sendHtml("info@cinemarketer.com.ar", "⚠️ Cinemarketer Admin - Pago sin usuario asociado", body);
    }

    // ---------------------------------------------------------------------------------------------
    // Juegos (trivias con premio): aviso al ganador, confirmación del reclamo y alerta al admin.
    // ---------------------------------------------------------------------------------------------

    @Value("${app.juegos.mail-admin:info@cinemarketer.com.ar}")
    private String mailAdminJuegos;

    private String saludo(String userName) {
        return (userName == null || userName.isBlank()) ? "<p>Hola,</p>" : "<p>Hola <strong>" + esc(userName) + "</strong>,</p>";
    }

    private String cajaPremio(String premio) {
        if (premio == null || premio.isBlank()) return "";
        return "<div style='background-color:#fff5f5;border-left:4px solid #e23232;padding:14px 18px;margin:20px 0;border-radius:4px;'>" +
                "<p style='margin:0 0 4px;font-size:13px;color:#888888;'>Premio</p>" +
                "<p style='margin:0;font-size:16px;font-weight:bold;color:#222222;'>" + esc(premio) + "</p>" +
                "</div>";
    }

    /** Al ganador (o al suplente que hereda el premio): tiene que entrar a la actividad y reclamarlo. */
    public void sendJuegoPremioGanadoEmail(String to, String userName, String campania, String premio,
                                           boolean esSuplente, String reclamarHasta, String slug, boolean conCuenta) {
        String url = frontendUrl + "/actividad?c=" + java.net.URLEncoder.encode(slug == null ? "" : slug, java.nio.charset.StandardCharsets.UTF_8);
        String nombre = esc(campania);
        String intro = esSuplente
                ? "<p>Estabas en la lista de suplentes de <strong>" + nombre + "</strong> y el premio pasó a vos.</p>"
                : "<p>Ganaste el premio de <strong>" + nombre + "</strong>. ¡Felicitaciones!</p>";
        String como = conCuenta ? "con tu cuenta" : "con el mismo nombre y email con que te anotaste";
        String plazo = reclamarHasta == null
                ? "<p>Para recibirlo, entrá a la actividad " + como + " y tocá <strong>Reclamar premio</strong>.</p>"
                : "<p>Para recibirlo, entrá a la actividad " + como + " y tocá <strong>Reclamar premio</strong> antes del <strong>" + esc(reclamarHasta) + "</strong>.</p>";
        String body = saludo(userName) +
                "<p style='font-size:18px;font-weight:bold;color:#e23232;'>" + (esSuplente ? "¡El premio ahora es tuyo!" : "¡Ganaste!") + "</p>" +
                intro +
                cajaPremio(premio) +
                plazo +
                btn(url, "Reclamar mi premio") +
                "<p style='font-size:13px;color:#888888;'>Si no lo reclamás dentro del plazo, el premio pasa al siguiente suplente, según las bases y condiciones de la actividad.</p>";
        sendHtml(to, "Cinemarketer - " + (esSuplente ? "¡El premio ahora es tuyo!" : "¡Ganaste la trivia!"), body);
    }

    /** Campañas de clasificación: quedó entre los primeros N y participa del sorteo final. */
    public void sendJuegoClasificadoEmail(String to, String userName, String campania, String premio,
                                          Integer puesto, Integer clasificados, String slug) {
        String url = frontendUrl + "/actividad?c=" + java.net.URLEncoder.encode(slug == null ? "" : slug, java.nio.charset.StandardCharsets.UTF_8);
        String body = saludo(userName) +
                "<p style='font-size:18px;font-weight:bold;color:#e23232;'>¡Clasificaste al sorteo final!</p>" +
                "<p>Terminaste en el puesto <strong>" + (puesto == null ? "-" : puesto) + "</strong> de <strong>" + esc(campania) + "</strong>" +
                (clasificados == null ? "" : " y quedaste entre los " + clasificados + " clasificados") + ".</p>" +
                cajaPremio(premio) +
                "<p>El sorteo final lo hace el organizador entre todos los clasificados. Si salís sorteado/a, te van a escribir a este mail.</p>" +
                btn(url, "Ver la lista de clasificados") +
                "<p style='font-size:13px;color:#888888;'>La fecha y la forma del sorteo están en las bases y condiciones de la actividad.</p>";
        sendHtml(to, "Cinemarketer - ¡Clasificaste al sorteo final!", body);
    }

    /** Al ganador, cuando toca "Reclamar premio": le confirmamos y le contamos cómo sigue. */
    public void sendJuegoPremioReclamadoEmail(String to, String userName, String campania, String premio, boolean conCuenta) {
        String body = saludo(userName) +
                "<p style='font-size:18px;font-weight:bold;color:#e23232;'>¡Recibimos tu reclamo!</p>" +
                "<p>Ya registramos que reclamaste tu premio de <strong>" + esc(campania) + "</strong>.</p>" +
                cajaPremio(premio) +
                "<p>En los próximos días te vamos a escribir a este mail para coordinar la entrega. " +
                "Para confirmar que sos vos, te vamos a pedir " +
                (conCuenta ? "los datos de tu cuenta (nombre y DNI)" : "tu nombre completo y un documento que lo acredite") + ".</p>" +
                "<p style='font-size:13px;color:#888888;'>¿Tenés alguna consulta? Escribinos a " +
                "<a href='mailto:info@cinemarketer.com.ar' style='color:#e23232;'>info@cinemarketer.com.ar</a></p>";
        sendHtml(to, "Cinemarketer - Recibimos el reclamo de tu premio", body);
    }

    /** Al admin: alguien reclamó un premio y hay que coordinar la entrega. */
    public void sendAdminJuegoReclamoAlert(String campania, String premio, String rol, Integer puesto,
                                           String userName, String userEmail, String dni, String telefono,
                                           boolean conCuenta) {
        String fila = "<p style='margin:0 0 8px;'><strong>%s:</strong> %s</p>";
        String body = "<p>Hola,</p>" +
                "<p>Un participante reclamó su premio en <strong>" + esc(campania) + "</strong>. Hay que contactarlo para coordinar la entrega.</p>" +
                "<div style='background-color:#fff8e1;border-left:4px solid #f59e0b;padding:14px 18px;margin:20px 0;border-radius:4px;'>" +
                String.format(fila, "Premio", esc(premio == null ? "-" : premio)) +
                String.format(fila, "Puesto", (puesto == null ? "-" : puesto + "°") + ("SUPLENTE".equals(rol) ? " (suplente)" : "")) +
                String.format(fila, "Nombre", esc(userName == null ? "-" : userName)) +
                String.format(fila, "Email", esc(userEmail == null ? "-" : userEmail)) +
                String.format(fila, "Acceso", conCuenta ? "Cuenta de Cinemarketer" : "Sin registro (solo nombre y email, sin verificar)") +
                String.format(fila, "DNI", esc(dni == null || dni.isBlank() ? "-" : dni)) +
                "<p style='margin:0;'><strong>Teléfono:</strong> " + esc(telefono == null || telefono.isBlank() ? "-" : telefono) + "</p>" +
                "</div>" +
                "<p>Cuando lo entregues, marcalo como <strong>Entregado</strong> en Admin → Plataforma de juegos → Ranking y ganadores.</p>";
        sendHtml(mailAdminJuegos, "🏆 Cinemarketer Admin - Premio reclamado en " + (campania == null ? "una trivia" : campania), body);
    }

    // ---------------------------------------------------------------------------------------------
    // Personal de cines (cine_staff): alta de cuenta y reinicio de clave.
    // ---------------------------------------------------------------------------------------------

    /** Datos de ingreso para el personal de un cine: enlace, email y clave temporal (que deben cambiar al entrar). */
    public void sendCinePersonalAccessEmail(String to, String userName, String cineNombre, String tipo,
                                            String claveTemporal, boolean reinicio) {
        String url = cineUrl + "/cine-login";
        String permiso = "ADMIN".equals(tipo)
                ? "<strong>administrador</strong>: ves el panel del cine y también podés escanear credenciales en la puerta"
                : "<strong>escaneador</strong>: escaneás las credenciales de los espectadores en la puerta";
        String intro = reinicio
                ? "<p>Reiniciamos tu clave de acceso de <strong>" + esc(cineNombre) + "</strong> en Cinemarketer.</p>"
                : "<p>Te creamos una cuenta para operar <strong>" + esc(cineNombre) + "</strong> en Cinemarketer.</p>" +
                "<p>Tu permiso es " + permiso + ".</p>";
        String body = saludo(userName) +
                intro +
                "<div style='background-color:#f9f9f9;border:1px solid #eeeeee;padding:16px 20px;margin:20px 0;border-radius:6px;'>" +
                "<p style='margin:0 0 6px;font-size:13px;color:#888888;'>Email de ingreso</p>" +
                "<p style='margin:0 0 14px;font-size:16px;font-weight:bold;color:#222222;'>" + esc(to) + "</p>" +
                "<p style='margin:0 0 6px;font-size:13px;color:#888888;'>Clave temporal</p>" +
                "<p style='margin:0;font-size:22px;font-weight:bold;color:#222222;letter-spacing:2px;'>" + esc(claveTemporal) + "</p>" +
                "</div>" +
                btn(url, "Ingresar") +
                "<p>En tu primer ingreso vas a elegir una contraseña propia. Hasta entonces no se puede operar.</p>" +
                "<p style='font-size:13px;color:#888888;'>Si no esperabas este mensaje, ignoralo y avisanos a " +
                "<a href='mailto:info@cinemarketer.com.ar' style='color:#e23232;'>info@cinemarketer.com.ar</a>.</p>";
        sendHtml(to, reinicio ? "Cinemarketer - Nueva clave de acceso" : "Cinemarketer - Tu cuenta para operar " + cineNombre, body);
    }

    // ---------------------------------------------------------------------------------------------
    // Visita a un cine registrada en la puerta.
    // ---------------------------------------------------------------------------------------------

    public void sendVisitaRegistradaEmail(String to, String userName, String cine, String pelicula, String horario, long visitas) {
        String detalle = "<div style='background-color:#f9f9f9;border:1px solid #eeeeee;padding:16px 20px;margin:20px 0;border-radius:6px;'>" +
                "<p style='margin:0 0 4px;font-size:13px;color:#888888;'>Cine</p>" +
                "<p style='margin:0 0 " + (pelicula == null || pelicula.isBlank() ? "0" : "12px") + ";font-size:16px;font-weight:bold;color:#222222;'>" + esc(cine) + "</p>" +
                (pelicula == null || pelicula.isBlank() ? "" :
                        "<p style='margin:0 0 4px;font-size:13px;color:#888888;'>Función</p>" +
                                "<p style='margin:0;font-size:16px;color:#222222;'>" + esc(pelicula) + (horario == null || horario.isBlank() ? "" : " · " + esc(horario)) + "</p>") +
                "</div>";
        String body = saludo(userName) +
                "<p style='font-size:18px;font-weight:bold;color:#e23232;'>¡Registramos tu visita!</p>" +
                "<p>Escanearon tu credencial en <strong>" + esc(cine) + "</strong>.</p>" +
                detalle +
                "<p>" + (visitas <= 1 ? "Es tu primera visita a este cine." : "Ya sumás <strong>" + visitas + " visitas</strong> en este cine.") + "</p>" +
                btn(frontendUrl + "/dashboard.html", "Ver mis visitas") +
                "<p style='font-size:13px;color:#888888;'>Te escribimos porque presentaste tu credencial de Cinemarketer en un cine adherido.</p>";
        sendHtml(to, "Cinemarketer - Registramos tu visita a " + cine, body);
    }


    // ---------------------------------------------------------------------------------------------
    // Canje de visitas por un premio de un cine.
    // ---------------------------------------------------------------------------------------------

    public void sendCanjeGeneradoEmail(String to, String userName, String cine, String premio, long visitasUsadas) {
        String detalle = "<div style='background-color:#f9f9f9;border:1px solid #eeeeee;padding:16px 20px;margin:20px 0;border-radius:6px;'>" +
                "<p style='margin:0 0 4px;font-size:13px;color:#888888;'>Premio</p>" +
                "<p style='margin:0 0 12px;font-size:16px;font-weight:bold;color:#222222;'>" + esc(premio) + "</p>" +
                "<p style='margin:0 0 4px;font-size:13px;color:#888888;'>Cine</p>" +
                "<p style='margin:0;font-size:16px;color:#222222;'>" + esc(cine) + "</p>" +
                "</div>";
        String body = saludo(userName) +
                "<p style='font-size:18px;font-weight:bold;color:#e23232;'>¡Canjeaste tu premio!</p>" +
                "<p>Usaste <strong>" + visitasUsadas + (visitasUsadas == 1 ? " visita" : " visitas") + "</strong> en <strong>" + esc(cine) + "</strong>.</p>" +
                detalle +
                "<p>Tu canje quedó <strong>pendiente de entrega</strong>. Podés ver su estado en el Club de Beneficios, en tu historial de canjes.</p>" +
                btn(frontendUrl + "/dashboard.html#club-beneficios", "Ver mi historial de canjes") +
                "<p style='font-size:13px;color:#888888;'>Te escribimos porque canjeaste visitas de tu credencial de Cinemarketer.</p>";
        sendHtml(to, "Cinemarketer - Canjeaste un premio en " + cine, body);
    }
}