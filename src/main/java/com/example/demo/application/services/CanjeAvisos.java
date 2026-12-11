package com.example.demo.application.services;

import com.example.demo.domain.cinema.Cinema;
import com.example.demo.domain.cinema.CinemaRepository;
import com.example.demo.domain.user.User;
import com.example.demo.domain.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Avisos al usuario cuando canjea visitas por un premio: campanita, push y email, sin demorar el canje. */
@Component
public class CanjeAvisos {

    private static final Logger log = LoggerFactory.getLogger(CanjeAvisos.class);
    private static final ExecutorService EXEC = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "canje-avisos");
        t.setDaemon(true);
        return t;
    });

    private final UserRepository userRepository;
    private final CinemaRepository cinemaRepository;
    private final NotificationService notificationService;
    private final EmailService emailService;

    public CanjeAvisos(UserRepository userRepository, CinemaRepository cinemaRepository,
                       NotificationService notificationService, EmailService emailService) {
        this.userRepository = userRepository;
        this.cinemaRepository = cinemaRepository;
        this.notificationService = notificationService;
        this.emailService = emailService;
    }

    /** Se manda cuando el canje ya está confirmado en la base, y en otro hilo. Nunca lanza error. */
    public void avisar(Long userId, Long cinemaId, String premio, long visitasUsadas) {
        Runnable envio = () -> EXEC.submit(() -> enviar(userId, cinemaId, premio, visitasUsadas));
        try {
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override public void afterCommit() { envio.run(); }
                });
            } else {
                envio.run();
            }
        } catch (Exception e) {
            log.warn("No se pudo programar el aviso de canje al usuario {}: {}", userId, e.getMessage());
        }
    }

    private void enviar(Long userId, Long cinemaId, String premio, long visitasUsadas) {
        User u = userRepository.findById(userId).orElse(null);
        if (u == null) return;
        String cine = cinemaRepository.findById(cinemaId).map(Cinema::getName).orElse("el cine");
        try {
            notificationService.crearCanjeGenerado(u, cine, premio);
        } catch (Exception e) {
            log.warn("No se pudo crear la notificación de canje del usuario {}: {}", userId, e.getMessage());
        }
        try {
            if (u.getEmail() != null && !u.getEmail().isBlank()) {
                emailService.sendCanjeGeneradoEmail(u.getEmail(), u.getName(), cine, premio, visitasUsadas);
            }
        } catch (Exception e) {
            log.warn("No se pudo enviar el mail de canje al usuario {}: {}", userId, e.getMessage());
        }
    }


    /** Aviso cuando un administrador anula un canje. Mismo mecanismo: después del commit, en otro hilo, sin lanzar error. */
    public void anulado(Long userId, Long cinemaId, String premio, long visitasDevueltas) {
        Runnable envio = () -> EXEC.submit(() -> enviarAnulado(userId, cinemaId, premio, visitasDevueltas));
        try {
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override public void afterCommit() { envio.run(); }
                });
            } else {
                envio.run();
            }
        } catch (Exception e) {
            log.warn("No se pudo programar el aviso de anulación al usuario {}: {}", userId, e.getMessage());
        }
    }


    /** Aviso cuando el premio se entrega. Mismo mecanismo: después del commit, en otro hilo, sin lanzar error. */
    public void entregado(Long userId, Long cinemaId, String premio) {
        Runnable envio = () -> EXEC.submit(() -> enviarEntregado(userId, cinemaId, premio));
        try {
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override public void afterCommit() { envio.run(); }
                });
            } else {
                envio.run();
            }
        } catch (Exception e) {
            log.warn("No se pudo programar el aviso de entrega al usuario {}: {}", userId, e.getMessage());
        }
    }

    private void enviarEntregado(Long userId, Long cinemaId, String premio) {
        User u = userRepository.findById(userId).orElse(null);
        if (u == null) return;
        String cine = cinemaRepository.findById(cinemaId).map(Cinema::getName).orElse("el cine");
        try {
            notificationService.crearCanjeEntregado(u, cine, premio);
        } catch (Exception e) {
            log.warn("No se pudo crear la notificación de entrega del usuario {}: {}", userId, e.getMessage());
        }
    }

    private void enviarAnulado(Long userId, Long cinemaId, String premio, long visitasDevueltas) {
        User u = userRepository.findById(userId).orElse(null);
        if (u == null) return;
        String cine = cinemaRepository.findById(cinemaId).map(Cinema::getName).orElse("el cine");
        try {
            notificationService.crearCanjeAnulado(u, cine, premio, visitasDevueltas);
        } catch (Exception e) {
            log.warn("No se pudo crear la notificación de anulación del usuario {}: {}", userId, e.getMessage());
        }
    }
}