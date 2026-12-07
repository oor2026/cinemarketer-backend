package com.example.demo.application.services;

import com.example.demo.application.services.AgendaDeCineScraperService.FuncionScrapeada;
import com.example.demo.application.services.AgendaDeCineScraperService.PeliculaEnCartelera;
import com.example.demo.domain.cinema.*;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Puente entre las funciones cargadas a mano (cines sin agendadecine) y la cartelera.
 * Devuelve lo mismo que el scraper (FuncionScrapeada / PeliculaEnCartelera), así que
 * el resto de la cartelera no distingue de dónde viene cada función.
 */
@Service
public class ManualCarteleraService {

    public static final String PREFIJO_SLUG = "manual-";

    private final ManualScreeningRepository funcionRepo;
    private final ManualMovieRepository peliculaRepo;
    private final CinemaRepository cinemaRepo;
    private final Clock reloj = Clock.system(ZoneId.of("America/Argentina/Buenos_Aires"));

    public ManualCarteleraService(ManualScreeningRepository funcionRepo, ManualMovieRepository peliculaRepo,
                                  CinemaRepository cinemaRepo) {
        this.funcionRepo = funcionRepo;
        this.peliculaRepo = peliculaRepo;
        this.cinemaRepo = cinemaRepo;
    }

    public static boolean esSlugManual(String slug) {
        return slug != null && slug.startsWith(PREFIJO_SLUG);
    }

    public static String slugDe(ManualMovie m) {
        return PREFIJO_SLUG + m.getId();
    }

    private static Long idDeSlug(String slug) {
        try {
            return Long.parseLong(slug.substring(PREFIJO_SLUG.length()));
        } catch (Exception e) {
            return null;
        }
    }

    private LocalDate hoy() {
        return LocalDate.now(reloj);
    }

    private FuncionScrapeada convertir(ManualScreening s, LocalDate hoy) {
        Cinema c = s.getCinema();
        ManualMovie m = s.getMovie();
        boolean posicionValida = UbicacionReferenciaService.coordenadaValida(c.getLat(), c.getLng());
        return new FuncionScrapeada(
                m.getTitle(),
                c.getProvince(),
                c.getName(),
                s.getScreeningDate(),
                s.getScreeningDate().equals(hoy),
                s.getScreeningTime(),
                s.getFormat(),
                s.getLanguage(),
                m.getPosterUrl(),
                posicionValida ? c.getLat() : null,
                posicionValida ? c.getLng() : null,
                m.genreList(),
                m.getDurationMinutes());
    }

    private static Set<Long> idsManuales(Collection<Cinema> cines) {
        return cines.stream().filter(Cinema::isManual).map(Cinema::getId).collect(Collectors.toSet());
    }

    private static List<FuncionScrapeada> ordenadas(List<FuncionScrapeada> l) {
        l.sort(Comparator.comparing(FuncionScrapeada::dia).thenComparing(FuncionScrapeada::horario));
        return l;
    }

    /** Funciones de un día en esos cines (organizar una salida / cerca tuyo). */
    public List<FuncionScrapeada> funcionesEnCines(Collection<Cinema> cines, LocalDate fecha, Predicate<LocalTime> franja) {
        Set<Long> ids = idsManuales(cines);
        if (ids.isEmpty()) return new ArrayList<>();
        LocalDate hoy = hoy();
        List<FuncionScrapeada> r = new ArrayList<>();
        for (ManualScreening s : funcionRepo.findActivasDesde(hoy)) {
            if (!ids.contains(s.getCinema().getId())) continue;
            if (fecha != null && !s.getScreeningDate().equals(fecha)) continue;
            if (franja != null && !franja.test(s.getScreeningTime())) continue;
            r.add(convertir(s, hoy));
        }
        return ordenadas(r);
    }

    /** Todas las funciones vigentes de esos cines (por cine / por cadena). */
    public List<FuncionScrapeada> funcionesDeCines(Collection<Cinema> cines) {
        return funcionesEnCines(cines, null, null);
    }

    /**
     * Funciones de una película en esos cines, de hoy en adelante. Si el slug es manual se busca por id;
     * si es de agendadecine se busca por título, así una película que ya está en el circuito no se duplica.
     */
    public List<FuncionScrapeada> funcionesDePelicula(String slug, String titulo, Collection<Cinema> cines) {
        Set<Long> ids = idsManuales(cines);
        if (ids.isEmpty()) return new ArrayList<>();
        Long movieId = esSlugManual(slug) ? idDeSlug(slug) : null;
        String tituloNorm = ZonaGeografica.normalizar(titulo);
        LocalDate hoy = hoy();
        List<FuncionScrapeada> r = new ArrayList<>();
        for (ManualScreening s : funcionRepo.findActivasDesde(hoy)) {
            if (!ids.contains(s.getCinema().getId())) continue;
            boolean coincide = movieId != null
                    ? movieId.equals(s.getMovie().getId())
                    : ZonaGeografica.normalizar(s.getMovie().getTitle()).equals(tituloNorm);
            if (coincide) r.add(convertir(s, hoy));
        }
        return ordenadas(r);
    }

    /** Películas manuales con funciones vigentes, con el mismo formato que las de agendadecine. */
    public List<PeliculaEnCartelera> peliculas() {
        Map<Long, ManualMovie> porId = new LinkedHashMap<>();
        for (ManualScreening s : funcionRepo.findActivasDesde(hoy())) {
            porId.putIfAbsent(s.getMovie().getId(), s.getMovie());
        }
        List<PeliculaEnCartelera> r = new ArrayList<>();
        for (ManualMovie m : porId.values()) {
            r.add(new PeliculaEnCartelera(
                    slugDe(m), m.getTitle(), m.getPosterUrl(), m.genreList(), m.getSynopsis(),
                    null, m.isArgentine() ? List.of("Argentina") : List.of(), m.getDurationMinutes()));
        }
        return r;
    }

    public String sinopsis(String titulo) {
        if (titulo == null) return null;
        return peliculaRepo.findFirstByTitleIgnoreCaseAndActiveTrue(titulo.trim())
                .map(ManualMovie::getSynopsis).orElse(null);
    }


    /** Ids de los cines manuales que tienen funciones de hoy en adelante. */
    public Set<Long> idsDeCinesConFunciones() {
        return funcionRepo.findActivasDesde(hoy()).stream()
                .map(s -> s.getCinema().getId())
                .collect(Collectors.toSet());
    }

    /** Nombre del cine (que es también su cadena) → URL de su logo, solo cines manuales activos con logo. */
    public Map<String, String> logosPropios() {
        Map<String, String> r = new LinkedHashMap<>();
        for (Cinema c : cinemaRepo.findByAgendaDeCineComplexIdIsNullOrderByNameAsc()) {
            if (Boolean.TRUE.equals(c.getActive()) && c.getLogoUrl() != null && !c.getLogoUrl().isBlank()) {
                r.put(c.getName(), c.getLogoUrl());
            }
        }
        return r;
    }
}