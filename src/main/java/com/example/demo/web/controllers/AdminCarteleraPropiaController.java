package com.example.demo.web.controllers;

import com.example.demo.application.services.CarteleraPreciosService;
import com.example.demo.application.services.CloudinaryService;
import com.example.demo.application.services.UbicacionReferenciaService;
import com.example.demo.domain.cinema.*;
import com.example.demo.application.services.AgendaDeCineScraperService;
import com.example.demo.application.services.VisitasMetricasService;
import com.example.demo.application.dtos.external.tmdb.TmdbMovieDto;
import com.example.demo.infrastructure.external.tmdb.TmdbService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;

/** Admin de la cartelera propia: cines, películas, funciones y precios de cines que no están en agendadecine. */
@RestController
@RequestMapping("/api/admin/cartelera-propia")
@PreAuthorize("hasAuthority('ADMIN')")
public class AdminCarteleraPropiaController {

    private static final Logger log = LoggerFactory.getLogger(AdminCarteleraPropiaController.class);
    private static final Set<String> FORMATOS = Set.of("2D", "3D");
    private static final Set<String> IDIOMAS = Set.of("Castellano", "Subtitulada");

    private final CinemaRepository cinemaRepo;
    private final ManualMovieRepository movieRepo;
    private final ManualScreeningRepository screeningRepo;
    private final CinemaManualPriceRepository priceRepo;
    private final CarteleraPreciosService preciosService;
    private final CloudinaryService cloudinary;
    private final AgendaDeCineScraperService scraper;
    private final TmdbService tmdb;
    private final VisitasMetricasService metricasService;

    public AdminCarteleraPropiaController(CinemaRepository cinemaRepo, ManualMovieRepository movieRepo,
                                          ManualScreeningRepository screeningRepo,
                                          CinemaManualPriceRepository priceRepo,
                                          CarteleraPreciosService preciosService,
                                          CloudinaryService cloudinary,
                                          AgendaDeCineScraperService scraper,
                                          TmdbService tmdb,
                                          VisitasMetricasService metricasService) {
        this.cinemaRepo = cinemaRepo;
        this.movieRepo = movieRepo;
        this.screeningRepo = screeningRepo;
        this.priceRepo = priceRepo;
        this.preciosService = preciosService;
        this.cloudinary = cloudinary;
        this.scraper = scraper;
        this.tmdb = tmdb;
        this.metricasService = metricasService;
    }

    private static ResponseEntity<Map<String, Object>> error(String msg) {
        return ResponseEntity.badRequest().body(Map.of("error", msg));
    }

    private static String texto(Map<String, Object> b, String k) {
        Object v = b.get(k);
        return v == null ? null : v.toString().trim();
    }

    private static Double numero(Map<String, Object> b, String k) {
        Object v = b.get(k);
        if (v == null || v.toString().isBlank()) return null;
        try { return Double.valueOf(v.toString().replace(',', '.')); } catch (Exception e) { return null; }
    }

    // ==================== CINES ====================

    private Map<String, Object> cineDto(Cinema c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", c.getId());
        m.put("name", c.getName());
        m.put("province", c.getProvince());
        m.put("city", c.getCity());
        m.put("address", c.getAddress());
        m.put("lat", c.getLat());
        m.put("lng", c.getLng());
        m.put("phone", c.getPhone());
        m.put("website", c.getWebsite());
        m.put("description", c.getDescription());
        m.put("active", c.getActive());
        m.put("logoUrl", c.getLogoUrl());
        Map<String, Double> precios = new LinkedHashMap<>();
        for (CinemaManualPrice p : priceRepo.findByCinemaId(c.getId())) {
            if ("GENERAL".equalsIgnoreCase(p.getCategory())) precios.put(p.getFormat(), p.getPrice());
        }
        m.put("precios", precios);
        return m;
    }

    @GetMapping("/cines")
    public List<Map<String, Object>> listarCines() {
        return cinemaRepo.findByAgendaDeCineComplexIdIsNullOrderByNameAsc().stream()
                .filter(c -> Boolean.TRUE.equals(c.getActive()))
                .map(this::cineDto).toList();
    }

    @PostMapping("/cines")
    @Transactional
    public ResponseEntity<?> crearCine(@RequestBody Map<String, Object> b) {
        Cinema c = new Cinema();
        c.setActive(true);
        String err = aplicarCine(c, b);
        if (err != null) return error(err);
        return ResponseEntity.ok(cineDto(cinemaRepo.save(c)));
    }

    @PutMapping("/cines/{id}")
    @Transactional
    public ResponseEntity<?> editarCine(@PathVariable Long id, @RequestBody Map<String, Object> b) {
        Cinema c = cinemaRepo.findById(id).orElse(null);
        if (c == null || !c.isManual()) return error("Cine manual no encontrado");
        String err = aplicarCine(c, b);
        if (err != null) return error(err);
        return ResponseEntity.ok(cineDto(cinemaRepo.save(c)));
    }

    private String aplicarCine(Cinema c, Map<String, Object> b) {
        String name = texto(b, "name"), province = texto(b, "province"), city = texto(b, "city"), address = texto(b, "address");
        if (name == null || name.isEmpty()) return "Falta el nombre";
        if (province == null || province.isEmpty()) return "Falta la provincia";
        if (city == null || city.isEmpty()) return "Falta la localidad";
        if (address == null || address.isEmpty()) return "Falta la dirección";
        Double lat = numero(b, "lat"), lng = numero(b, "lng");
        if (!UbicacionReferenciaService.coordenadaValida(lat, lng)) return "Latitud/longitud inválidas (deben estar dentro de Argentina)";
        c.setName(name);
        c.setChain(name);
        c.setProvince(province);
        c.setCity(city);
        c.setAddress(address);
        c.setLat(lat);
        c.setLng(lng);
        c.setPhone(texto(b, "phone"));
        c.setWebsite(texto(b, "website"));
        c.setDescription(texto(b, "description"));
        if (b.containsKey("active")) c.setActive(Boolean.parseBoolean(b.get("active").toString()));
        return null;
    }

    /** Precios GENERAL por formato: {"2D": 8500, "3D": 9500}. Recarga la caché de precios al terminar. */
    @PutMapping("/cines/{id}/precios")
    @Transactional
    public ResponseEntity<?> guardarPrecios(@PathVariable Long id, @RequestBody Map<String, Object> b) {
        Cinema c = cinemaRepo.findById(id).orElse(null);
        if (c == null || !c.isManual()) return error("Cine manual no encontrado");
        Map<String, CinemaManualPrice> existentes = new HashMap<>();
        for (CinemaManualPrice p : priceRepo.findByCinemaId(id)) {
            if ("GENERAL".equalsIgnoreCase(p.getCategory())) existentes.put(p.getFormat().toUpperCase(), p);
        }
        for (String formato : FORMATOS) {
            Double precio = numero(b, formato);
            if (precio == null) continue;
            if (precio <= 0) return error("Precio inválido para " + formato);
            CinemaManualPrice p = existentes.getOrDefault(formato, new CinemaManualPrice());
            p.setCinema(c);
            p.setFormat(formato);
            p.setCategory("GENERAL");
            p.setPrice(precio);
            p.setValidFrom(LocalDate.now());
            priceRepo.save(p);
        }
        priceRepo.flush();
        preciosService.recargarPreciosManuales();
        return ResponseEntity.ok(cineDto(c));
    }

    /** Logo del cine (multipart, endpoint aparte como el resto de las imágenes). Se achica a 300 px de ancho. */
    @PostMapping(value = "/cines/{id}/logo", consumes = "multipart/form-data")
    @Transactional
    public ResponseEntity<?> subirLogo(@PathVariable Long id, @RequestParam("image") MultipartFile image) {
        Cinema c = cinemaRepo.findById(id).orElse(null);
        if (c == null || !c.isManual()) return error("Cine manual no encontrado");
        if (image == null || image.isEmpty()) return error("Falta la imagen");
        try {
            String anterior = c.getLogoUrl();
            c.setLogoUrl(cloudinary.uploadImage(image, "cartelera_propia_logos", 300));
            cinemaRepo.save(c);
            try { cloudinary.deleteImage(anterior); } catch (Exception ignore) { }
            return ResponseEntity.ok(cineDto(c));
        } catch (Exception e) {
            log.error("No se pudo subir el logo", e);
            return error("No se pudo subir el logo");
        }
    }

    /** Métricas del programa de visitas del cine elegido (solo cantidades). */
    @GetMapping("/cines/{id}/metricas")
    @Transactional(readOnly = true)
    public ResponseEntity<?> metricas(@PathVariable Long id) {
        Cinema c = cinemaRepo.findById(id).orElse(null);
        if (c == null || !c.isManual()) return error("Cine manual no encontrado");
        return ResponseEntity.ok(metricasService.calcular(id));
    }

    // ==================== PELÍCULAS ====================

    private Map<String, Object> peliculaDto(ManualMovie m) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("id", m.getId());
        d.put("title", m.getTitle());
        d.put("posterUrl", m.getPosterUrl());
        d.put("synopsis", m.getSynopsis());
        d.put("genres", m.getGenres());
        d.put("durationMinutes", m.getDurationMinutes());
        d.put("argentine", m.isArgentine());
        d.put("active", m.isActive());
        return d;
    }

    @GetMapping("/peliculas")
    public List<Map<String, Object>> listarPeliculas() {
        return movieRepo.findAll().stream()
                .sorted(Comparator.comparing(ManualMovie::getTitle, String.CASE_INSENSITIVE_ORDER))
                .map(this::peliculaDto).toList();
    }

    /** Busca por título entre las películas que trae agendadecine, para crear la nuestra a partir de una. */
    @GetMapping("/peliculas/buscar-agendadecine")
    public List<Map<String, Object>> buscarEnAgendaDeCine(@RequestParam String q) {
        return scraper.buscarPeliculasDeAgendaDeCine(q).stream().limit(15).map(p -> {
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("slug", p.slug());
            d.put("title", p.titulo());
            d.put("posterUrl", p.poster());
            d.put("synopsis", p.sinopsis());
            d.put("genres", p.genero() == null ? "" : String.join(", ", p.genero()));
            d.put("durationMinutes", p.duracionMinutos());
            d.put("argentine", p.paisesOrigen() != null
                    && p.paisesOrigen().stream().anyMatch(x -> x != null && x.equalsIgnoreCase("Argentina")));
            return d;
        }).toList();
    }

    /** Busca por título en TMDb (películas que no están en cartelera: ciclos, cine club). Solo lo básico. */
    @GetMapping("/peliculas/buscar-tmdb")
    public ResponseEntity<?> buscarEnTmdb(@RequestParam String q) {
        try {
            var page = tmdb.searchMovies(q.trim(), 1);
            List<Map<String, Object>> r = new ArrayList<>();
            if (page != null && page.getResults() != null) {
                for (TmdbMovieDto d : page.getResults()) {
                    if (r.size() >= 10) break;
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("tmdbId", d.getId());
                    m.put("title", d.getTitle());
                    String fecha = d.getReleaseDate();
                    m.put("year", fecha != null && fecha.length() >= 4 ? fecha.substring(0, 4) : "");
                    m.put("thumbUrl", d.getPosterPath() == null ? null : "https://image.tmdb.org/t/p/w92" + d.getPosterPath());
                    r.add(m);
                }
            }
            return ResponseEntity.ok(r);
        } catch (Exception e) {
            log.error("Falló la búsqueda en TMDb", e);
            return error("No se pudo consultar TMDb");
        }
    }

    /** Detalles de una película de TMDb con el mismo formato que el buscador de agendadecine, para rellenar el formulario. */
    @GetMapping("/peliculas/tmdb/{id}")
    public ResponseEntity<?> detallesDeTmdb(@PathVariable Long id) {
        try {
            TmdbMovieDto d = tmdb.getMovieDetails(id);
            if (d == null) return error("Película no encontrada en TMDb");
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("title", d.getTitle());
            m.put("synopsis", d.getOverview());
            m.put("genres", d.getGenres() == null ? "" : d.getGenres().stream()
                    .map(g -> g.getName()).filter(Objects::nonNull).collect(java.util.stream.Collectors.joining(", ")));
            m.put("durationMinutes", d.getRuntime());
            m.put("posterUrl", d.getPosterPath() == null ? null : "https://image.tmdb.org/t/p/w780" + d.getPosterPath());
            m.put("argentine", esArgentina(id));
            return ResponseEntity.ok(m);
        } catch (Exception e) {
            log.error("Falló el detalle de TMDb", e);
            return error("No se pudo consultar TMDb");
        }
    }

    /** Argentina como país de origen o de producción (coproducciones incluidas), igual que el filtro de cine argentino. */
    private boolean esArgentina(Long tmdbId) {
        try {
            if (tmdb.getMovieCountries(tmdbId) instanceof Map<?, ?> ficha) {
                if (ficha.get("origin_country") instanceof List<?> origen
                        && origen.stream().anyMatch(x -> "AR".equals(String.valueOf(x)))) return true;
                if (ficha.get("production_countries") instanceof List<?> paises) {
                    for (Object p : paises) {
                        if (p instanceof Map<?, ?> pm && "AR".equals(String.valueOf(pm.get("iso_3166_1")))) return true;
                    }
                }
            }
        } catch (Exception ignore) { }
        return false;
    }

    /** Alta con póster obligatorio (multipart). Todos los datos son obligatorios: paridad con una película de agendadecine. */
    @PostMapping(value = "/peliculas", consumes = "multipart/form-data")
    @Transactional
    public ResponseEntity<?> crearPelicula(@RequestParam String title, @RequestParam String synopsis,
                                           @RequestParam String genres, @RequestParam Integer durationMinutes,
                                           @RequestParam(defaultValue = "false") boolean argentine,
                                           @RequestParam(value = "image", required = false) MultipartFile image,
                                           @RequestParam(value = "posterUrl", required = false) String posterUrl) {
        boolean hayArchivo = image != null && !image.isEmpty();
        boolean hayUrl = posterUrl != null && posterUrl.startsWith("https://");
        if (!hayArchivo && !hayUrl) return error("El póster es obligatorio");
        String err = validarPelicula(title, synopsis, genres, durationMinutes);
        if (err != null) return error(err);
        if (movieRepo.findFirstByTitleIgnoreCaseAndActiveTrue(title.trim()).isPresent()) {
            return error("Ya existe una película con ese título");
        }
        try {
            ManualMovie m = new ManualMovie();
            m.setPosterUrl(hayArchivo
                    ? cloudinary.uploadImage(image, "cartelera_propia", 780)
                    : cloudinary.uploadFromUrl(posterUrl, "cartelera_propia", 780));
            rellenarPelicula(m, title, synopsis, genres, durationMinutes, argentine);
            return ResponseEntity.ok(peliculaDto(movieRepo.save(m)));
        } catch (Exception e) {
            log.error("No se pudo subir el póster", e);
            return error("No se pudo subir el póster");
        }
    }

    @PutMapping(value = "/peliculas/{id}", consumes = "multipart/form-data")
    @Transactional
    public ResponseEntity<?> editarPelicula(@PathVariable Long id, @RequestParam String title,
                                            @RequestParam String synopsis, @RequestParam String genres,
                                            @RequestParam Integer durationMinutes,
                                            @RequestParam(defaultValue = "false") boolean argentine,
                                            @RequestParam(value = "image", required = false) MultipartFile image) {
        ManualMovie m = movieRepo.findById(id).orElse(null);
        if (m == null) return error("Película no encontrada");
        String err = validarPelicula(title, synopsis, genres, durationMinutes);
        if (err != null) return error(err);
        try {
            if (image != null && !image.isEmpty()) {
                String anterior = m.getPosterUrl();
                m.setPosterUrl(cloudinary.uploadImage(image, "cartelera_propia", 780));
                try { cloudinary.deleteImage(anterior); } catch (Exception ignore) { }
            }
            rellenarPelicula(m, title, synopsis, genres, durationMinutes, argentine);
            return ResponseEntity.ok(peliculaDto(movieRepo.save(m)));
        } catch (Exception e) {
            log.error("No se pudo actualizar la película", e);
            return error("No se pudo actualizar la película");
        }
    }

    private static String validarPelicula(String title, String synopsis, String genres, Integer dur) {
        if (title == null || title.isBlank()) return "Falta el título";
        if (synopsis == null || synopsis.isBlank()) return "Falta la sinopsis";
        if (genres == null || genres.isBlank()) return "Falta al menos un género";
        if (dur == null || dur <= 0 || dur > 600) return "Duración inválida";
        return null;
    }

    private static void rellenarPelicula(ManualMovie m, String title, String synopsis, String genres, Integer dur, boolean argentine) {
        m.setTitle(title.trim());
        m.setSynopsis(synopsis.trim());
        m.setGenres(genres.trim());
        m.setDurationMinutes(dur);
        m.setArgentine(argentine);
    }

    /** Baja lógica: la película y sus funciones dejan de mostrarse. */
    @DeleteMapping("/peliculas/{id}")
    @Transactional
    public ResponseEntity<?> desactivarPelicula(@PathVariable Long id) {
        ManualMovie m = movieRepo.findById(id).orElse(null);
        if (m == null) return error("Película no encontrada");
        m.setActive(false);
        movieRepo.save(m);
        return ResponseEntity.ok(Map.of("ok", true));
    }

    // ==================== FUNCIONES ====================

    private Map<String, Object> funcionDto(ManualScreening s) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("id", s.getId());
        d.put("movieId", s.getMovie().getId());
        d.put("movieTitle", s.getMovie().getTitle());
        d.put("date", s.getScreeningDate().toString());
        d.put("time", s.getScreeningTime().toString());
        d.put("format", s.getFormat());
        d.put("language", s.getLanguage());
        return d;
    }

    @GetMapping("/funciones")
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listarFunciones(@RequestParam Long cinemaId,
                                                     @RequestParam String desde, @RequestParam String hasta) {
        return screeningRepo
                .findByCinemaIdAndScreeningDateBetweenOrderByScreeningDateAscScreeningTimeAsc(
                        cinemaId, LocalDate.parse(desde), LocalDate.parse(hasta))
                .stream().filter(ManualScreening::isActive).map(this::funcionDto).toList();
    }

    /** Alta por lote: una película × varios días × varios horarios. Ignora las que ya existen. */
    @PostMapping("/funciones/lote")
    @Transactional
    @SuppressWarnings("unchecked")
    public ResponseEntity<?> crearLote(@RequestBody Map<String, Object> b) {
        Cinema cine = cinemaRepo.findById(Long.valueOf(b.get("cinemaId").toString())).orElse(null);
        ManualMovie peli = movieRepo.findById(Long.valueOf(b.get("movieId").toString())).orElse(null);
        if (cine == null || !cine.isManual()) return error("Cine manual no encontrado");
        if (peli == null || !peli.isActive()) return error("Película no encontrada");
        String formato = String.valueOf(b.get("format")).toUpperCase();
        String idioma = String.valueOf(b.get("language"));
        if (!FORMATOS.contains(formato)) return error("Formato inválido (2D o 3D)");
        if (!IDIOMAS.contains(idioma)) return error("Idioma inválido (Castellano o Subtitulada)");
        List<String> dias = (List<String>) b.get("days");
        List<String> horas = (List<String>) b.get("times");
        if (dias == null || dias.isEmpty() || horas == null || horas.isEmpty()) return error("Elegí al menos un día y un horario");

        int creadas = 0, omitidas = 0;
        try {
            for (String d : dias) {
                for (String h : horas) {
                    LocalDate fecha = LocalDate.parse(d);
                    LocalTime hora = LocalTime.parse(h);
                    if (screeningRepo.existsByCinemaIdAndMovieIdAndScreeningDateAndScreeningTime(cine.getId(), peli.getId(), fecha, hora)) {
                        omitidas++;
                        continue;
                    }
                    ManualScreening s = new ManualScreening();
                    s.setCinema(cine);
                    s.setMovie(peli);
                    s.setScreeningDate(fecha);
                    s.setScreeningTime(hora);
                    s.setFormat(formato);
                    s.setLanguage(idioma);
                    screeningRepo.save(s);
                    creadas++;
                }
            }
        } catch (Exception e) {
            return error("Fecha u horario inválido");
        }
        return ResponseEntity.ok(Map.of("creadas", creadas, "omitidas", omitidas));
    }

    /** Copia la semana que empieza en `origenDesde` (7 días) a la semana siguiente. */
    @PostMapping("/funciones/copiar-semana")
    @Transactional
    public ResponseEntity<?> copiarSemana(@RequestBody Map<String, Object> b) {
        Long cinemaId = Long.valueOf(b.get("cinemaId").toString());
        LocalDate desde = LocalDate.parse(b.get("origenDesde").toString());
        int creadas = 0, omitidas = 0;
        for (ManualScreening o : screeningRepo.findByCinemaIdAndScreeningDateBetweenOrderByScreeningDateAscScreeningTimeAsc(
                cinemaId, desde, desde.plusDays(6))) {
            if (!o.isActive() || !o.getMovie().isActive()) continue;
            LocalDate nueva = o.getScreeningDate().plusDays(7);
            if (screeningRepo.existsByCinemaIdAndMovieIdAndScreeningDateAndScreeningTime(
                    cinemaId, o.getMovie().getId(), nueva, o.getScreeningTime())) {
                omitidas++;
                continue;
            }
            ManualScreening s = new ManualScreening();
            s.setCinema(o.getCinema());
            s.setMovie(o.getMovie());
            s.setScreeningDate(nueva);
            s.setScreeningTime(o.getScreeningTime());
            s.setFormat(o.getFormat());
            s.setLanguage(o.getLanguage());
            screeningRepo.save(s);
            creadas++;
        }
        return ResponseEntity.ok(Map.of("creadas", creadas, "omitidas", omitidas));
    }

    @DeleteMapping("/funciones/{id}")
    public ResponseEntity<?> borrarFuncion(@PathVariable Long id) {
        ManualScreening s = screeningRepo.findById(id).orElse(null);
        if (s == null) return error("Función no encontrada");
        try {
            screeningRepo.deleteById(id);
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            // Ya tiene visitas registradas: no se borra, solo deja de mostrarse.
            s.setActive(false);
            screeningRepo.save(s);
        }
        return ResponseEntity.ok(Map.of("ok", true));
    }
}