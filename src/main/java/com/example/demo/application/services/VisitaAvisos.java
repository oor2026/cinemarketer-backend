package com.example.demo.application.services;

import com.example.demo.domain.user.User;
import com.example.demo.domain.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Avisos al usuario cuando el cine registra su visita: campanita, push y email, sin demorar ni arriesgar el escaneo. */
@Component
public class VisitaAvisos {

    private static final Logger log = LoggerFactory.getLogger(VisitaAvisos.class);
    private static final ExecutorService EXEC = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "visita-avisos");
        t.setDaemon(true);
        return t;
    });

    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final EmailService emailService;

    public VisitaAvisos(UserRepository userRepository, NotificationService notificationService, EmailService emailService) {
        this.userRepository = userRepository;
        this.notificationService = notificationService;
        this.emailService = emailService;
    }

    /** Se manda recién cuando la visita ya quedó confirmada en la base, y en otro hilo. Nunca lanza error. */
    public void avisar(Long userId, String nombre, String cine, String pelicula, String horario, long visitas) {
        Runnable envio = () -> EXEC.submit(() -> enviar(userId, nombre, cine, pelicula, horario, visitas));
        try {
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override public void afterCommit() { envio.run(); }
                });
            } else {
                envio.run();
            }
        } catch (Exception e) {
            log.warn("No se pudo programar el aviso de visita al usuario {}: {}", userId, e.getMessage());
        }
    }

    private void enviar(Long userId, String nombre, String cine, String pelicula, String horario, long visitas) {
        User u = userRepository.findById(userId).orElse(null);
        if (u == null) return;
        try {
            notificationService.crearVisitaRegistrada(u, cine, pelicula, visitas);
        } catch (Exception e) {
            log.warn("No se pudo crear la notificación de visita del usuario {}: {}", userId, e.getMessage());
        }
        try {
            if (u.getEmail() != null && !u.getEmail().isBlank()) {
                emailService.sendVisitaRegistradaEmail(u.getEmail(), nombre, cine, pelicula, horario, visitas);
            }
        } catch (Exception e) {
            log.warn("No se pudo enviar el mail de visita al usuario {}: {}", userId, e.getMessage());
        }
    }
}