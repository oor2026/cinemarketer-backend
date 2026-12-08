package com.example.demo.infrastructure.security;

import com.example.demo.domain.cinema.CineStaff;
import com.example.demo.domain.cinema.CineStaffRepository;
import com.example.demo.domain.user.User;
import com.example.demo.domain.user.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    /** Prefijo del nombre de usuario en el JWT del personal de cines: nunca se confunde con un usuario de la app. */
    public static final String PREFIJO_PERSONAL_CINE = "cine:";

    private final UserRepository userRepository;
    private final CineStaffRepository cineStaffRepository;

    public CustomUserDetailsService(UserRepository userRepository, CineStaffRepository cineStaffRepository) {
        this.userRepository = userRepository;
        this.cineStaffRepository = cineStaffRepository;
    }

    @Override
    @Transactional
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        if (email != null && email.startsWith(PREFIJO_PERSONAL_CINE)) {
            return cargarPersonalDeCine(email.substring(PREFIJO_PERSONAL_CINE.length()));
        }

        // Buscar usuario por email en la base de datos
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado con email: " + email));

        if (!user.isActive()) {
            throw new UsernameNotFoundException("La cuenta está desactivada");
        }

        // Convertir nuestro User de dominio a UserDetails de Spring Security
        return org.springframework.security.core.userdetails.User.builder()
                .username(user.getEmail())
                .password(user.getPassword())
                .authorities(user.getRole().name())
                .disabled(!user.isActive())
                .accountExpired(false)
                .accountLocked(false)
                .credentialsExpired(false)
                .build();
    }

    // Personal de un cine: autoridad CINE_SCANNER o CINE_ADMIN. Si la cuenta está desactivada no se lanza error
    // (el filtro JWT devolvería 500): se le da una autoridad sin ningún permiso y las rutas responden 403.
    private UserDetails cargarPersonalDeCine(String email) {
        CineStaff staff = cineStaffRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UsernameNotFoundException("Personal de cine no encontrado: " + email));
        String autoridad = staff.isActive() ? "CINE_" + staff.getType().name() : "CINE_INACTIVO";
        return org.springframework.security.core.userdetails.User.builder()
                .username(PREFIJO_PERSONAL_CINE + staff.getEmail().toLowerCase())
                .password(staff.getPassword())
                .authorities(autoridad)
                .accountExpired(false)
                .accountLocked(false)
                .credentialsExpired(false)
                .build();
    }
}