package com.example.demo.application.services;

import com.example.demo.domain.notification.Notification;
import com.example.demo.domain.notification.NotificationRepository;
import com.example.demo.domain.notification.NotificationType;
import com.example.demo.domain.user.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final WebPushService webPushService;

    private static final String ICON = "/assets/images/icon-192.png";
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    public NotificationService(NotificationRepository notificationRepository,
                               @Lazy WebPushService webPushService) {
        this.notificationRepository = notificationRepository;
        this.webPushService = webPushService;
    }

    @Transactional
    public void crearBanco(User receptor, String actorName, Long movieId, String movieTitle, Long commentId) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName(actorName);
        n.setType(NotificationType.BANCO);
        n.setMessage(actorName + " bancó tu comentario en " + movieTitle);
        n.setMovieId(movieId);
        n.setMovieTitle(movieTitle);
        n.setCommentId(commentId);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "👍 Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearBancoSerie(User receptor, String actorName, Long seriesId, String seriesTitle, Long commentId) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName(actorName);
        n.setType(NotificationType.BANCO);
        n.setMessage(actorName + " bancó tu comentario en " + seriesTitle);
        n.setSeriesId(seriesId);
        n.setSeriesTitle(seriesTitle);
        n.setCommentId(commentId);
        notificationRepository.save(n);

        try {
            webPushService.sendToUser(receptor.getId(),
                    "👍 Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearComentarioEnPublicacion(User receptor, String actorName, Long publicationId, Long comentarioId) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName(actorName);
        n.setType(NotificationType.PUB_COMENTARIO);
        n.setMessage(actorName + " comentó tu publicación en Comunidad");
        n.setPublicationId(publicationId);
        n.setCommentId(comentarioId);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "💬 Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearRespuestaEnComentarioPublicacion(User receptor, String actorName, Long publicationId, Long comentarioId) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName(actorName);
        n.setType(NotificationType.PUB_RESPUESTA);
        n.setMessage(actorName + " respondió tu comentario en una publicación de Comunidad");
        n.setPublicationId(publicationId);
        n.setCommentId(comentarioId);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "💬 Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearBancoComentarioPublicacion(User receptor, String actorName, Long publicationId, Long comentarioId) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName(actorName);
        n.setType(NotificationType.PUB_BANCO_COMENTARIO);
        n.setMessage(actorName + " bancó tu comentario en una publicación de Comunidad");
        n.setPublicationId(publicationId);
        n.setCommentId(comentarioId);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "👍 Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearBancoPublicacion(User receptor, String actorName, Long publicationId) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName(actorName);
        n.setType(NotificationType.PUB_BANCO);
        n.setMessage(actorName + " bancó tu publicación en Comunidad");
        n.setPublicationId(publicationId);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "👍 Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearMerecePunto(User receptor, String actorName, Long movieId, String movieTitle, Long commentId) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName(actorName);
        n.setType(NotificationType.MERECE_PUNTO);
        n.setMessage(actorName + " consideró que tu comentario merece un punto en " + movieTitle);
        n.setMovieId(movieId);
        n.setMovieTitle(movieTitle);
        n.setCommentId(commentId);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "⭐ Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearMerecePuntoSerie(User receptor, String actorName, Long seriesId, String seriesTitle, Long commentId) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName(actorName);
        n.setType(NotificationType.MERECE_PUNTO);
        n.setMessage(actorName + " consideró que tu comentario merece un punto en " + seriesTitle);
        n.setSeriesId(seriesId);
        n.setSeriesTitle(seriesTitle);
        n.setCommentId(commentId);
        notificationRepository.save(n);

        try {
            webPushService.sendToUser(receptor.getId(),
                    "⭐ Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearMerecePuntoPublicacion(User receptor, String actorName, Long pubId) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName(actorName);
        n.setType(NotificationType.PUB_MERECE_PUNTO);
        n.setMessage(actorName + " consideró que tu publicación en Comunidad merece un punto");
        n.setPublicationId(pubId);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "⭐ Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearPublicacionOculta(User receptor, String reason, Long pubId, String pubTitle) {
        String tituloDisplay = (pubTitle != null && !pubTitle.isBlank())
                ? "\"" + pubTitle + "\"" : "(sin título)";
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName("Cinemarketer");
        n.setType(NotificationType.COMMENT_REMOVED);
        n.setMessage("Tu publicación " + tituloDisplay + " en Comunidad fue ocultada por moderación. Motivo: " + reason);
        n.setPublicationId(pubId);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "🚫 Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearPublicacionAprobada(User receptor, Long pubId) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName("Cinemarketer");
        n.setType(NotificationType.PUB_APROBADA);
        n.setMessage("Tu publicación fue aprobada, ya la podés ver en Comunidad.");
        n.setPublicationId(pubId);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "✅ Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearPublicacionPendienteRevision(User receptor, Long pubId) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName("Cinemarketer");
        n.setType(NotificationType.PUB_PENDIENTE_REVISION);
        n.setMessage("Tu publicación está pendiente de revisión. En caso de no violar nuestras normas de convivencia " +
                "la misma será publicada, en caso contrario no.");
        n.setPublicationId(pubId);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "⏳ Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    // Video agregado por edición a una publicación que ya estaba viva —
    // a diferencia de crearPublicacionAprobada, el resto de la publicación
    // (comentarios, puntos, engagement) nunca estuvo en riesgo.
    @Transactional
    public void crearPublicacionRechazadaPorDuracion(User receptor, Long pubId, int maxSegundos) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName("Cinemarketer");
        n.setType(NotificationType.VIDEO_RECHAZADO);
        n.setMessage("Tu publicación no pudo publicarse porque el video supera los " + maxSegundos +
                " segundos permitidos. Podés volver a intentarlo con un video de menor duración.");
        n.setPublicationId(pubId);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "🚫 Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearVideoRechazadoPorDuracion(User receptor, Long pubId, int maxSegundos) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName("Cinemarketer");
        n.setType(NotificationType.VIDEO_RECHAZADO);
        n.setMessage("Tu video no pudo agregarse porque supera los " + maxSegundos +
                " segundos permitidos. El resto de tu publicación sigue visible con normalidad.");
        n.setPublicationId(pubId);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "🚫 Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearVideoAprobado(User receptor, Long pubId) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName("Cinemarketer");
        n.setType(NotificationType.VIDEO_APROBADO);
        n.setMessage("Tu video fue aprobado, ya lo podés ver en tu publicación.");
        n.setPublicationId(pubId);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "✅ Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearVideoRechazado(User receptor, Long pubId, String reason) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName("Cinemarketer");
        n.setType(NotificationType.VIDEO_RECHAZADO);
        n.setMessage("Tu video no pasó la revisión y fue retirado. Motivo: " + reason +
                ". El resto de tu publicación sigue visible con normalidad.");
        n.setPublicationId(pubId);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "🚫 Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearVideoPendienteRevision(User receptor, Long pubId) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName("Cinemarketer");
        n.setType(NotificationType.VIDEO_PENDIENTE_REVISION);
        n.setMessage("Tu video está pendiente de revisión. El resto de tu publicación sigue visible con normalidad. " +
                "En caso de no violar nuestras normas de convivencia, el video será publicado; en caso contrario no.");
        n.setPublicationId(pubId);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "⏳ Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearComentarioEliminado(User receptor, Long movieId, String movieTitle, String contenido, String tipoLabel) {
        String contenidoCorto = (contenido != null && contenido.length() > 150)
                ? contenido.substring(0, 150) + "..." : contenido;
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName("Cinemarketer");
        n.setType(NotificationType.COMMENT_REMOVED);
        n.setMessage("Tu " + tipoLabel + " en la película \"" + movieTitle + "\" fue reportado y eliminado por no cumplir " +
                "con nuestras normas de convivencia.\n\n\"" + contenidoCorto + "\"");
        n.setMovieId(movieId);
        n.setMovieTitle(movieTitle);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "🚫 Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearComentarioPublicacionEliminado(User receptor, Long publicationId) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName("Cinemarketer");
        n.setType(NotificationType.COMMENT_REMOVED);
        n.setMessage("Tu comentario en una publicación de Comunidad fue reportado y eliminado por no cumplir con nuestras normas de convivencia.");
        n.setPublicationId(publicationId);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "🚫 Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearComentarioEliminadoSerie(User receptor, Long seriesId, String seriesTitle, String contenido, String tipoLabel) {
        String contenidoCorto = (contenido != null && contenido.length() > 150)
                ? contenido.substring(0, 150) + "..." : contenido;
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName("Cinemarketer");
        n.setType(NotificationType.COMMENT_REMOVED);
        n.setMessage("Tu " + tipoLabel + " en la serie \"" + seriesTitle + "\" fue reportado y eliminado por no cumplir " +
                "con nuestras normas de convivencia.\n\n\"" + contenidoCorto + "\"");
        n.setSeriesId(seriesId);
        n.setSeriesTitle(seriesTitle);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "🚫 Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearComentarioPublicacionEliminado(User receptor, Long publicationId, String publicationTitle, String contenido) {
        String tituloDisplay = (publicationTitle != null && !publicationTitle.isBlank())
                ? "\"" + publicationTitle + "\"" : "(sin título)";
        String contenidoCorto = (contenido != null && contenido.length() > 150)
                ? contenido.substring(0, 150) + "..." : contenido;
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName("Cinemarketer");
        n.setType(NotificationType.COMMENT_REMOVED);
        n.setMessage("Tu comentario en la publicación " + tituloDisplay + " fue eliminado por no cumplir " +
                "con nuestras normas de convivencia.\n\n\"" + contenidoCorto + "\"");
        n.setPublicationId(publicationId);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "🚫 Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearReply(User receptor, String actorName, Long movieId, String movieTitle, Long commentId, Long replyId) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName(actorName);
        n.setType(NotificationType.REPLY);
        n.setMessage(actorName + " respondió tu comentario en " + movieTitle);
        n.setMovieId(movieId);
        n.setMovieTitle(movieTitle);
        n.setCommentId(commentId);
        n.setReplyId(replyId);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "💬 Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearReplySerie(User receptor, String actorName, Long seriesId, String seriesTitle, Long commentId, Long replyId) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName(actorName);
        n.setType(NotificationType.REPLY);
        n.setMessage(actorName + " respondió tu comentario en " + seriesTitle);
        n.setSeriesId(seriesId);
        n.setSeriesTitle(seriesTitle);
        n.setCommentId(commentId);
        n.setReplyId(replyId);
        notificationRepository.save(n);

        try {
            webPushService.sendToUser(receptor.getId(),
                    "💬 Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearPuntosLiberados(User receptor, int acumulados, int cobrados, boolean pasóTecho) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName("Cinemarketer");
        n.setType(NotificationType.POINTS_RELEASED);
        String msg = "¡Gran trabajo! Acumulaste " + acumulados + " pts y cobraste " + cobrados + " pts.";
        if (pasóTecho) {
            msg += " Pasate a Premium para no tener tope.";
        }
        n.setMessage(msg);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "🪙 Cinemarketer", msg, ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearRecomendacionCalificada(User receptor, String actorName, Long actorId,
                                             Long movieId, String movieTitle, int rating) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName(actorName);
        n.setActorId(actorId);
        n.setType(NotificationType.RECOMMENDATION_RATED);
        n.setMessage(actorName + " vio " + movieTitle + " que recomendaste y la calificó con " + rating + " estrella" + (rating == 1 ? "" : "s"));
        n.setMovieId(movieId);
        n.setMovieTitle(movieTitle);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "⭐ Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearRecomendacionCalificadaSerie(User receptor, String actorName, Long actorId,
                                                  Long seriesId, String seriesTitle, int rating) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName(actorName);
        n.setActorId(actorId);
        n.setType(NotificationType.RECOMMENDATION_RATED);
        n.setMessage(actorName + " vio " + seriesTitle + " que recomendaste y la calificó con " + rating + " estrella" + (rating == 1 ? "" : "s"));
        n.setSeriesId(seriesId);
        n.setSeriesTitle(seriesTitle);
        notificationRepository.save(n);

        try {
            webPushService.sendToUser(receptor.getId(),
                    "⭐ Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearAscensoInsignia(User receptor,
                                     com.example.demo.domain.user.UserLevel nivelAnterior,
                                     com.example.demo.domain.user.UserLevel nivelNuevo) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName("Cinemarketer");
        n.setType(NotificationType.INSIGNIA_ASCENSO);
        String msg = "🎉 ¡Felicitaciones! Completaste todos los desafíos y ahora sos "
                + nivelNuevo.getDisplayName()
                + ". Ingresá a Mi Cuenta para ver tu nueva insignia.";
        n.setMessage(msg);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "🎉 ¡Subiste de insignia!", msg, ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearPremioInsignia(User receptor,
                                    com.example.demo.domain.user.UserLevel nivelNuevo,
                                    int puntos) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName("Cinemarketer");
        n.setType(NotificationType.INSIGNIA_PREMIO);
        n.setMessage("🎁 Por alcanzar el nivel " + nivelNuevo.getDisplayName()
                + " te regalamos " + puntos + " puntos disponibles. ¡Seguí disfrutando Cinemarketer!");
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "🎁 Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearAdminGrantPoints(User receptor, int puntos, String tipo) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName("Cinemarketer");
        n.setType(NotificationType.ADMIN_GRANT_POINTS);
        String tipoLabel = "acumulados".equals(tipo) ? "acumulados" : "disponibles";
        n.setMessage("¡Cinemarketer ha decidido otorgarte " + puntos + " puntos " + tipoLabel + "! ¡Disfrutálos!");
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "🪙 Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    // =============================================
    // NUEVO PREMIO COMÚN — notificar a todos
    // =============================================
    @Transactional
    public void crearNuevoPremioComun(User receptor, String nombrePremio,
                                      int puntos, String rewardType, Long rewardId) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName("Cinemarketer");
        n.setType(NotificationType.NEW_REWARD);
        n.setRewardId(rewardId);

        String prefijo;
        switch (rewardType) {
            case "TICKET"        -> prefijo = "Nueva entrada disponible";
            case "MERCHANDISING" -> prefijo = "Nuevo premio disponible";
            case "DESCUENTO"     -> prefijo = "Nuevo descuento disponible";
            case "EXPERIENCIA"   -> prefijo = "Nueva experiencia disponible";
            default              -> prefijo = "Nuevo premio disponible";
        }

        String msg = "¡" + prefijo + ": " + nombrePremio
                + " — podés canjearlo ahora por " + puntos + " pts!";
        n.setMessage(msg);
        n.setReferenceType(rewardType);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "🎁 Cinemarketer", msg, ICON);
        } catch (Exception e) {}
    }

    // =============================================
    // NUEVO PREMIO PREMIUM — discriminar premium vs no premium
    // =============================================
    @Transactional
    public void crearNuevoPremiumReward(User receptor, String nombrePremio,
                                        int puntos, String tipo, boolean esPremium, Long rewardId) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName("Cinemarketer");
        n.setType(NotificationType.NEW_PREMIUM_REWARD);
        n.setRewardId(rewardId);

        String mensaje;
        if ("SORTEO".equals(tipo)) {
            mensaje = esPremium
                    ? "¡Nuevo sorteo exclusivo: " + nombrePremio + " — anotate para participar!"
                    : "¡Nuevo sorteo exclusivo: " + nombrePremio + " — suscribite a Premium y participá gratis!";
        } else {
            mensaje = esPremium
                    ? "¡Nuevo premio exclusivo para vos: " + nombrePremio + " — canjealo por " + puntos + " pts!"
                    : "¡Nuevo premio exclusivo: " + nombrePremio + " — suscribite a Premium para canjearlo!";
        }

        n.setMessage(mensaje);
        n.setReferenceType(tipo);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "⭐ Cinemarketer", mensaje, ICON);
        } catch (Exception e) {}
    }

    // =============================================
    // GANADOR DE SORTEO
    // =============================================
    @Transactional
    public void crearGanadorSorteo(User receptor, String nombreSorteo) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName("Cinemarketer");
        n.setType(NotificationType.DRAW_WINNER);
        String msg = "¡Ganaste el sorteo: " + nombreSorteo + "! El equipo de Cinemarketer se contactará para coordinar la entrega.";
        n.setMessage(msg);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "🏆 ¡Ganaste un sorteo!", msg, ICON);
        } catch (Exception e) {}
    }

    // =============================================
    // VENCIMIENTO PREMIUM
    // =============================================
    @Transactional
    public void crearPremiumVencimientoProximo(User receptor, int diasRestantes) {
        NotificationType type = diasRestantes <= 1
                ? NotificationType.PREMIUM_EXPIRING_TOMORROW
                : NotificationType.PREMIUM_EXPIRING_SOON;

        String msg = diasRestantes <= 1
                ? "⚠️ Tu suscripción Premium vence mañana. ¡Renovála para no perder tus beneficios!"
                : "⏰ Tu suscripción Premium vence en " + diasRestantes + " días. ¡Renovála para no perder tus beneficios!";

        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName("Cinemarketer");
        n.setType(type);
        n.setMessage(msg);
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "⏰ Cinemarketer Premium", msg, ICON);
        } catch (Exception e) {}
    }

    // =============================================
    // DESCALIFICACIÓN DE GANADOR
    // =============================================
    @Transactional
    public void crearNotifDescalificado(User receptor, String nombreSorteo) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName("Cinemarketer");
        n.setType(NotificationType.DRAW_WINNER);
        n.setMessage("Lamentablemente no pudimos coordinar la entrega de tu premio del sorteo \"" + nombreSorteo + "\". El premio fue reasignado a otro participante. ¡Seguí participando!");
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "😕 Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    // =============================================
    // NUEVO GANADOR POR SUPLENCIA
    // =============================================
    @Transactional
    public void crearNotifNuevoGanador(User receptor, String nombreSorteo) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName("Cinemarketer");
        n.setType(NotificationType.DRAW_WINNER);
        n.setMessage("¡Felicitaciones! El ganador original no pudo coordinar la entrega del sorteo \"" + nombreSorteo + "\". ¡Fuiste seleccionado/a como nuevo ganador/a! Nuestro equipo se contactará con vos.");
        notificationRepository.save(n);

        // Web Push
        try {
            webPushService.sendToUser(receptor.getId(),
                    "🏆 ¡Ganaste el sorteo!", n.getMessage(), ICON);
        } catch (Exception e) {}
    }

    // Mensaje libre de admin — a diferencia del resto de los métodos de esta
    // clase, el título y el mensaje los define el admin en el momento, no
    // están fijos por tipo de evento.
    @Transactional
    public void crearNotificacionAdmin(User receptor, String titulo, String mensaje) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName("Cinemarketer");
        n.setType(NotificationType.ADMIN_BROADCAST);
        n.setMessage(mensaje);
        notificationRepository.save(n);

        try {
            webPushService.sendToUser(receptor.getId(), titulo, mensaje, ICON);
        } catch (Exception e) {}
    }

    @Transactional
    public void crearEstrenoEsperado(User receptor, Long movieId, String movieTitle) {
        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName("Cinemarketer");   // como todos los avisos del sistema: la columna actor_name es obligatoria
        n.setType(NotificationType.MOVIE_RELEASED_EXPECTED);
        n.setMessage("¡Ya estrenó " + movieTitle + ", la película que estabas esperando!");
        n.setMovieId(movieId);
        n.setMovieTitle(movieTitle);
        notificationRepository.save(n);

        try {
            webPushService.sendToUser(receptor.getId(),
                    "🎬 Cinemarketer", n.getMessage(), ICON);
        } catch (Exception e) {
            // La notificación de la campanita ya quedó guardada; si el push falla (suscripción vencida, claves, etc.)
            // se deja registrado en vez de tragarse el error en silencio.
            log.warn("No se pudo enviar el push de estreno al usuario {}: {}", receptor.getId(), e.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // TRIVIA: alguien te superó en el ranking (Trivia de Películas o de Series)
    //
    // Antirruido, en tres reglas:
    //  1) El mismo par (quien te supera -> vos) no genera otro aviso dentro de las 24 horas.
    //  2) Una sola novedad "viva" (sin leer) por persona y por trivia: si ya hay una, se actualiza con la nueva
    //     posición y el último nombre en lugar de sumar otra fila.
    //  3) El push sale como mucho una vez cada 3 horas por persona y por trivia. Para eso, created_at de la
    //     novedad viva solo se renueva cuando sale un push: es la hora del último aviso.
    // ------------------------------------------------------------------
    private static final long TRIVIA_PAR_HORAS = 24;
    private static final long TRIVIA_PUSH_HORAS = 3;

    @Transactional
    public void crearTriviaSuperado(User receptor, Long actorId, String actorName, boolean series, long posicion) {
        NotificationType tipo = series ? NotificationType.TRIVIA_SERIES_SUPERADO : NotificationType.TRIVIA_SUPERADO;
        java.time.LocalDateTime ahora = java.time.LocalDateTime.now();

        // Regla 1: el mismo par no se repite en 24 horas.
        var delPar = notificationRepository.findTopByUserIdAndActorIdAndTypeOrderByCreatedAtDesc(receptor.getId(), actorId, tipo);
        if (delPar.isPresent() && delPar.get().getCreatedAt().isAfter(ahora.minusHours(TRIVIA_PAR_HORAS))) {
            return;
        }

        String nombre = (actorName == null || actorName.isBlank()) ? "Alguien" : actorName.trim();
        // La campanita pinta el mensaje como HTML: sin "<" ni ">" el nombre no puede meter etiquetas.
        String nombreSeguro = nombre.replace("<", "").replace(">", "").trim();
        if (nombreSeguro.isEmpty()) nombreSeguro = "Alguien";
        String trivia = series ? "Trivia de Series" : "Trivia de Películas";
        String mensaje = "Bajaste a la posición " + posicion + " en el ranking de " + trivia + ". " + nombreSeguro + " te ha superado.";

        boolean mandarPush;
        var viva = notificationRepository.findTopByUserIdAndTypeAndReadFalseOrderByCreatedAtDesc(receptor.getId(), tipo);
        if (viva.isPresent()) {
            // Regla 2: se actualiza la novedad que todavía no leyó.
            Notification n = viva.get();
            n.setActorId(actorId);
            n.setActorName(nombreSeguro);
            n.setMessage(mensaje);
            // Regla 3: el push sale solo si pasaron 3 horas desde el último; entonces la novedad sube al tope.
            mandarPush = !n.getCreatedAt().isAfter(ahora.minusHours(TRIVIA_PUSH_HORAS));
            if (mandarPush) n.setCreatedAt(ahora);
            notificationRepository.save(n);
        } else {
            var ultima = notificationRepository.findTopByUserIdAndTypeOrderByCreatedAtDesc(receptor.getId(), tipo);
            mandarPush = ultima.isEmpty() || !ultima.get().getCreatedAt().isAfter(ahora.minusHours(TRIVIA_PUSH_HORAS));
            Notification n = new Notification();
            n.setUser(receptor);
            n.setActorId(actorId);
            n.setActorName(nombreSeguro);
            n.setType(tipo);
            n.setMessage(mensaje);
            notificationRepository.save(n);
        }

        if (mandarPush) {
            try {
                webPushService.sendToUser(receptor.getId(), "📉 Te superaron en la " + trivia,
                        "Bajaste a la posición " + posicion + ". " + nombre + " te ha superado.", ICON);
            } catch (Exception e) {
                // La novedad de la campanita ya quedó guardada; si el push falla se deja registrado.
                log.warn("No se pudo enviar el push de trivia al usuario {}: {}", receptor.getId(), e.getMessage());
            }
        }
    }

    // ------------------------------------------------------------------
    // VISITA A UN CINE: el cine registró la credencial en la puerta.
    // La campanita pinta el mensaje como HTML: se sacan "<" y ">" de los nombres que cargó un administrador.
    // ------------------------------------------------------------------
    @Transactional
    public void crearVisitaRegistrada(User receptor, String cine, String pelicula, long visitasEnElCine) {
        String cineSeguro = limpiar(cine, "el cine");
        String peliSeguro = limpiar(pelicula, "");
        String frase = visitasEnElCine <= 1 ? "Es tu primera visita." : "Ya son " + visitasEnElCine + " visitas en este cine.";
        String msg = "Registramos tu visita a " + cineSeguro + (peliSeguro.isEmpty() ? "" : " (" + peliSeguro + ")") + ". " + frase;

        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName(cineSeguro);
        n.setType(NotificationType.VISITA_REGISTRADA);
        n.setMessage(msg);
        n.setReferenceType("VISITA");
        notificationRepository.save(n);

        try {
            webPushService.sendToUser(receptor.getId(), "🎟️ Cinemarketer", msg, ICON);
        } catch (Exception e) {
            log.warn("No se pudo enviar el push de visita al usuario {}: {}", receptor.getId(), e.getMessage());
        }
    }

    public void crearCanjeGenerado(User receptor, String cine, String premio) {
        String cineSeguro = limpiar(cine, "el cine");
        String premioSeguro = limpiar(premio, "tu premio");
        String msg = "Canjeaste «" + premioSeguro + "» en " + cineSeguro + ". Quedó pendiente de entrega.";

        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName(cineSeguro);
        n.setType(NotificationType.CANJE_GENERADO);
        n.setMessage(msg);
        n.setReferenceType("CANJE");
        notificationRepository.save(n);

        try {
            webPushService.sendToUser(receptor.getId(), "🎁 Cinemarketer", msg, ICON);
        } catch (Exception e) {
            log.warn("No se pudo enviar el push de canje al usuario {}: {}", receptor.getId(), e.getMessage());
        }
    }


    public void crearCanjeAnulado(User receptor, String cine, String premio, long visitasDevueltas) {
        String cineSeguro = limpiar(cine, "el cine");
        String premioSeguro = limpiar(premio, "tu premio");
        String devolucion = visitasDevueltas == 1 ? "Tu visita volvió a tu cuenta."
                : "Tus " + visitasDevueltas + " visitas volvieron a tu cuenta.";
        String msg = "Se anuló tu canje de «" + premioSeguro + "» en " + cineSeguro + ". " + devolucion;

        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName(cineSeguro);
        n.setType(NotificationType.CANJE_ANULADO);
        n.setMessage(msg);
        n.setReferenceType("CANJE");
        notificationRepository.save(n);

        try {
            webPushService.sendToUser(receptor.getId(), "↩️ Cinemarketer", msg, ICON);
        } catch (Exception e) {
            log.warn("No se pudo enviar el push de canje anulado al usuario {}: {}", receptor.getId(), e.getMessage());
        }
    }

    public void crearCanjeEntregado(User receptor, String cine, String premio) {
        String cineSeguro = limpiar(cine, "el cine");
        String premioSeguro = limpiar(premio, "tu premio");
        String msg = "Retiraste «" + premioSeguro + "» en " + cineSeguro + ". ¡Que lo disfrutes!";

        Notification n = new Notification();
        n.setUser(receptor);
        n.setActorName(cineSeguro);
        n.setType(NotificationType.CANJE_ENTREGADO);
        n.setMessage(msg);
        n.setReferenceType("CANJE");
        notificationRepository.save(n);

        try {
            webPushService.sendToUser(receptor.getId(), "✅ Cinemarketer", msg, ICON);
        } catch (Exception e) {
            log.warn("No se pudo enviar el push de canje entregado al usuario {}: {}", receptor.getId(), e.getMessage());
        }
    }

    private static String limpiar(String texto, String porDefecto) {
        if (texto == null) return porDefecto;
        String t = texto.replace("<", "").replace(">", "").trim();
        return t.isEmpty() ? porDefecto : t;
    }
}