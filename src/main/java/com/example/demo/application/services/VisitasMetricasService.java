package com.example.demo.application.services;

import com.example.demo.domain.cinema.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.stream.Collectors;
import com.example.demo.domain.review.AdnCinefiloService;
import com.example.demo.domain.user.User;
import com.example.demo.domain.user.UserRepository;

/**
 * Métricas del programa de visitas de un cine (actividad, público, programación y premios).
 * Solo cantidades: no devuelve datos de personas. Las fechas son las de la función, en hora de Buenos Aires.
 */
@Service
public class VisitasMetricasService {

    private static final ZoneId ZONA = ZoneId.of("America/Argentina/Buenos_Aires");
    private static final String[] DIAS = {"lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo"};
    private static final LocalTime CORTE_NOCHE = LocalTime.of(19, 0);

    private static final int MINIMO_PUBLICO = 20;
    private static final long TTL_PUBLICO_MS = 10 * 60 * 1000L;

    private record CachePublico(long momento, int personas, Map<String, Object> datos) {}

    private final Map<Long, CachePublico> cachePublico = new java.util.concurrent.ConcurrentHashMap<>();

    private final CinemaVisitRepository visitRepo;
    private final CineStaffRepository staffRepo;
    private final CinemaPrizeRepository prizeRepo;
    private final CinemaRedemptionRepository redemptionRepo;
    private final UserRepository userRepository;
    private final CinemaRepository cinemaRepository;
    private final AdnCinefiloService adnCinefiloService;

    public VisitasMetricasService(CinemaVisitRepository visitRepo, CineStaffRepository staffRepo,
                                  CinemaPrizeRepository prizeRepo, CinemaRedemptionRepository redemptionRepo,
                                  UserRepository userRepository, CinemaRepository cinemaRepository,
                                  AdnCinefiloService adnCinefiloService) {
        this.visitRepo = visitRepo;
        this.staffRepo = staffRepo;
        this.prizeRepo = prizeRepo;
        this.redemptionRepo = redemptionRepo;
        this.userRepository = userRepository;
        this.cinemaRepository = cinemaRepository;
        this.adnCinefiloService = adnCinefiloService;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> calcular(Long cinemaId) {
        LocalDate hoy = LocalDate.now(ZONA);
        List<VisitaFila> todas = visitRepo.filasParaMetricas(cinemaId);

        Map<Long, Integer> visitasPorPersona = new HashMap<>();
        Map<Long, TreeSet<LocalDate>> diasPorPersona = new HashMap<>();
        for (VisitaFila f : todas) {
            visitasPorPersona.merge(f.userId(), 1, Integer::sum);
            diasPorPersona.computeIfAbsent(f.userId(), k -> new TreeSet<>()).add(f.fecha());
        }
        Map<Long, String> operarios = nombresDeOperarios(todas);

        Map<String, Object> periodos = new LinkedHashMap<>();
        periodos.put("hoy", periodo(todas, hoy, hoy, hoy.minusDays(1), hoy.minusDays(1),
                visitasPorPersona, diasPorPersona, operarios));
        periodos.put("7d", periodo(todas, hoy.minusDays(6), hoy, hoy.minusDays(13), hoy.minusDays(7),
                visitasPorPersona, diasPorPersona, operarios));
        periodos.put("30d", periodo(todas, hoy.minusDays(29), hoy, hoy.minusDays(59), hoy.minusDays(30),
                visitasPorPersona, diasPorPersona, operarios));
        periodos.put("total", periodo(todas, null, null, null, null,
                visitasPorPersona, diasPorPersona, operarios));

        // Visitas por semana: las últimas 8 semanas (lunes a domingo), de la más vieja a la actual.
        int[] semanas = new int[8];
        LocalDate lunesActual = hoy.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        for (VisitaFila f : todas) {
            long atras = ChronoUnit.WEEKS.between(f.fecha().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)), lunesActual);
            if (atras >= 0 && atras < 8) semanas[7 - (int) atras]++;
        }

        LocalDate desde30 = hoy.minusDays(29);
        long diasActivos30 = todas.stream().map(VisitaFila::fecha)
                .filter(d -> !d.isBefore(desde30) && !d.isAfter(hoy)).distinct().count();

        // Retención: de quienes vinieron por primera vez hace 30 días o más, cuántos volvieron dentro de los 30 días.
        int base = 0, volvieron = 0, dormidos = 0;
        for (TreeSet<LocalDate> dias : diasPorPersona.values()) {
            LocalDate primera = dias.first();
            if (!primera.isAfter(hoy.minusDays(30))) {
                base++;
                LocalDate segunda = dias.higher(primera);
                if (segunda != null && !segunda.isAfter(primera.plusDays(30))) volvieron++;
            }
            if (dias.last().isBefore(hoy.minusDays(30))) dormidos++;
        }
        Map<String, Object> retencion = new LinkedHashMap<>();
        retencion.put("porcentaje", base == 0 ? 0 : (int) Math.round(100.0 * volvieron / base));
        retencion.put("base", base);

        Map<String, Object> premios = premios(cinemaId, visitasPorPersona);
        Map<String, Object> publico = publico(cinemaId, visitasPorPersona.keySet());

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("periodos", periodos);
        r.put("semanas", semanas);
        r.put("diasActivos30", diasActivos30);
        r.put("retencion", retencion);
        r.put("dormidos", dormidos);
        r.put("premios", premios);
        r.put("publico", publico);
        return r;
    }

    private Map<String, Object> periodo(List<VisitaFila> todas, LocalDate desde, LocalDate hasta,
                                        LocalDate prevDesde, LocalDate prevHasta,
                                        Map<Long, Integer> visitasPorPersona,
                                        Map<Long, TreeSet<LocalDate>> diasPorPersona,
                                        Map<Long, String> operarios) {
        List<VisitaFila> en = filtrar(todas, desde, hasta);
        int visitas = en.size();
        Integer visitasPrevias = prevDesde == null ? null : filtrar(todas, prevDesde, prevHasta).size();

        Set<Long> personas = en.stream().map(VisitaFila::userId).collect(Collectors.toSet());
        // Recurrente: ya había venido antes del período (en "total": tiene 2 visitas o más).
        long recurrentes = personas.stream().filter(u -> desde == null
                ? visitasPorPersona.get(u) >= 2
                : diasPorPersona.get(u).first().isBefore(desde)).count();
        int pctRecurrentes = personas.isEmpty() ? 0 : (int) Math.round(100.0 * recurrentes / personas.size());
        long funcionesConVisita = en.stream().map(VisitaFila::screeningId).distinct().count();
        double porFuncion = funcionesConVisita == 0 ? 0 : Math.round(10.0 * visitas / funcionesConVisita) / 10.0;

        // Día de la semana x franja (tarde: antes de las 19; noche: desde las 19).
        int[][] heat = new int[2][7];
        for (VisitaFila f : en) {
            heat[f.hora().isBefore(CORTE_NOCHE) ? 0 : 1][f.fecha().getDayOfWeek().getValue() - 1]++;
        }
        Map<String, Object> mejor = null;
        int max = 0;
        for (int fr = 0; fr < 2; fr++) {
            for (int d = 0; d < 7; d++) {
                if (heat[fr][d] > max) {
                    max = heat[fr][d];
                    mejor = Map.<String, Object>of("dia", DIAS[d], "franja", fr == 0 ? "tarde" : "noche", "visitas", max);
                }
            }
        }

        Map<String, Integer> porOperario = new HashMap<>();
        for (VisitaFila f : en) {
            String nombre = f.scannedBy() == null ? "Sin operador"
                    : operarios.getOrDefault(f.scannedBy(), "Cuenta eliminada");
            porOperario.merge(nombre, 1, Integer::sum);
        }
        List<Map<String, Object>> escaneadores = porOperario.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .map(e -> Map.<String, Object>of("nombre", e.getKey(), "visitas", e.getValue()))
                .toList();

        // Personas del período según cuántas visitas tienen en total en el cine: 1, 2, 3-4, 5 o más.
        int[] hist = new int[4];
        for (Long u : personas) {
            int n = visitasPorPersona.get(u);
            hist[n == 1 ? 0 : n == 2 ? 1 : n <= 4 ? 2 : 3]++;
        }

        List<Map<String, Object>> peliculas = en.stream().collect(Collectors.groupingBy(VisitaFila::movieId))
                .values().stream()
                .sorted((a, b) -> b.size() - a.size())
                .limit(8)
                .map(l -> {
                    long rec = l.stream().map(VisitaFila::userId).distinct()
                            .filter(u -> visitasPorPersona.get(u) >= 2).count();
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("titulo", l.get(0).pelicula());
                    m.put("visitas", l.size());
                    m.put("recurrentes", rec);
                    return m;
                }).toList();

        // Géneros: una película con varios géneros suma en cada uno, así que los porcentajes pueden superar 100 en total.
        Map<String, Integer> gen = new HashMap<>();
        Map<String, String> nombreGen = new HashMap<>();
        for (VisitaFila f : en) {
            if (f.generos() == null) continue;
            for (String g : f.generos().split(",")) {
                String t = g.trim();
                if (t.isEmpty()) continue;
                String k = t.toLowerCase(Locale.ROOT);
                nombreGen.putIfAbsent(k, t);
                gen.merge(k, 1, Integer::sum);
            }
        }
        List<Map<String, Object>> generos = gen.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(6)
                .map(e -> Map.<String, Object>of("nombre", nombreGen.get(e.getKey()),
                        "porcentaje", (int) Math.round(100.0 * e.getValue() / visitas)))
                .toList();

        Map<String, Object> p = new LinkedHashMap<>();
        p.put("visitas", visitas);
        p.put("visitasPrevias", visitasPrevias);
        p.put("personas", personas.size());
        p.put("pctRecurrentes", pctRecurrentes);
        p.put("pctNuevos", personas.isEmpty() ? 0 : 100 - pctRecurrentes);
        p.put("visitasPorFuncion", porFuncion);
        p.put("heat", heat);
        p.put("mejorMomento", mejor);
        p.put("escaneadores", escaneadores);
        p.put("historial", hist);
        p.put("peliculas", peliculas);
        p.put("generos", generos);
        return p;
    }

    /** Sección D: canjes por estado, por premio y personas a una visita de algún premio activo. */
    private Map<String, Object> premios(Long cinemaId, Map<Long, Integer> visitasPorPersona) {
        List<CinemaPrize> activos = prizeRepo.findByCinemaIdAndActiveTrueOrderByVisitsRequiredAsc(cinemaId);

        Map<CanjeEstado, Long> porEstado = new EnumMap<>(CanjeEstado.class);
        for (Object[] f : redemptionRepo.contarPorEstado(cinemaId)) {
            porEstado.put((CanjeEstado) f[0], ((Number) f[1]).longValue());
        }
        long pendientes = porEstado.getOrDefault(CanjeEstado.PENDIENTE, 0L);
        long entregados = porEstado.getOrDefault(CanjeEstado.ENTREGADO, 0L);
        long vencidos = porEstado.getOrDefault(CanjeEstado.VENCIDO, 0L);
        long generados = pendientes + entregados + vencidos;

        List<Map<String, Object>> porPremio = redemptionRepo.canjesPorPremio(cinemaId).stream()
                .map(f -> Map.<String, Object>of("nombre", f[0], "canjes", f[1])).toList();

        // Personas que están a una sola visita de algún premio activo.
        Integer cerca = null;
        if (!activos.isEmpty()) {
            Map<Long, Long> consumidas = new HashMap<>();
            for (Object[] f : redemptionRepo.consumidasPorPersona(cinemaId, CanjeEstado.ANULADO)) {
                consumidas.put((Long) f[0], ((Number) f[1]).longValue());
            }
            int n = 0;
            for (Map.Entry<Long, Integer> e : visitasPorPersona.entrySet()) {
                long disponibles = e.getValue() - consumidas.getOrDefault(e.getKey(), 0L);
                if (activos.stream().anyMatch(p -> disponibles == p.getVisitsRequired() - 1)) n++;
            }
            cerca = n;
        }

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("disponible", !activos.isEmpty() || generados > 0);
        r.put("generados", generados);
        r.put("entregados", entregados);
        r.put("pendientes", pendientes);
        r.put("vencidos", vencidos);
        r.put("tope", 0);
        r.put("porPremio", porPremio);
        r.put("cercaDelPremio", cerca);
        return r;
    }

    /**
     * Perfil del público: zona de origen, edad y género principal del ADN cinéfilo, siempre en porcentajes.
     * Por debajo del mínimo de personas no se devuelve ningún dato (solo la cantidad y que no está habilitado).
     */
    private Map<String, Object> publico(Long cinemaId, Set<Long> ids) {
        int n = ids.size();
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("personas", n);
        r.put("minimo", MINIMO_PUBLICO);
        r.put("habilitado", n >= MINIMO_PUBLICO);
        if (n < MINIMO_PUBLICO) return r;

        long ahora = System.currentTimeMillis();
        CachePublico guardado = cachePublico.get(cinemaId);
        if (guardado != null && guardado.personas() == n && ahora - guardado.momento() < TTL_PUBLICO_MS) {
            return guardado.datos();
        }

        List<User> usuarios = userRepository.findAllById(ids);
        Cinema cine = cinemaRepository.findById(cinemaId).orElse(null);
        String cineCiudad = cine == null ? "" : normalizar(cine.getCity());
        String cineProvincia = cine == null ? "" : normalizar(cine.getProvince());
        LocalDate hoy = LocalDate.now(ZONA);

        // ----- Zona de origen -----
        int ciudad = 0, provincia = 0, otras = 0, zonaSinDato = 0;
        Map<String, Integer> porLocalidad = new HashMap<>();
        Map<String, String> nombreLocalidad = new HashMap<>();
        // ----- Edad -----
        int[] edades = new int[5];
        int edadSinDato = 0;
        // ----- Gusto (género principal del ADN) -----
        Map<String, Integer> gustos = new HashMap<>();
        int gustoSinDato = 0;

        for (User u : usuarios) {
            String loc = normalizar(u.getLocalidad());
            String prov = normalizar(u.getProvincia());
            if (loc.isEmpty() && prov.isEmpty()) {
                zonaSinDato++;
            } else {
                if (!loc.isEmpty() && loc.equals(cineCiudad)) ciudad++;
                else if (!prov.isEmpty() && prov.equals(cineProvincia)) provincia++;
                else otras++;
                if (!loc.isEmpty()) {
                    porLocalidad.merge(loc, 1, Integer::sum);
                    nombreLocalidad.putIfAbsent(loc, u.getLocalidad().trim());
                }
            }

            if (u.getBirthDate() == null) {
                edadSinDato++;
            } else {
                int edad = java.time.Period.between(u.getBirthDate(), hoy).getYears();
                if (edad < 0 || edad > 110) edadSinDato++;
                else edades[edad < 25 ? 0 : edad < 35 ? 1 : edad < 45 ? 2 : edad < 55 ? 3 : 4]++;
            }

            String genero = null;
            try {
                var adn = adnCinefiloService.calcular(u.getId());
                if (adn != null && !adn.isEmpty()) genero = adn.get(0).genero();
            } catch (Exception e) { /* sin ADN: cuenta como sin dato */ }
            if (genero == null || genero.isBlank()) gustoSinDato++;
            else gustos.merge(genero, 1, Integer::sum);
        }

        int total = usuarios.size();
        int conZona = total - zonaSinDato;
        int conEdad = total - edadSinDato;
        int conGusto = total - gustoSinDato;

        Map<String, Object> zona = new LinkedHashMap<>();
        zona.put("ciudad", cine == null || cine.getCity() == null ? "" : cine.getCity());
        zona.put("pctCiudad", pct(ciudad, conZona));
        zona.put("pctProvincia", pct(provincia, conZona));
        zona.put("pctOtras", pct(otras, conZona));
        zona.put("pctSinDato", pct(zonaSinDato, total));
        int agrupadas = 0;
        List<Map<String, Object>> localidades = new ArrayList<>();
        for (Map.Entry<String, Integer> e : porLocalidad.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).toList()) {
            if (e.getValue() < 3 || localidades.size() >= 6) { agrupadas += e.getValue(); continue; }
            localidades.add(Map.<String, Object>of("nombre", nombreLocalidad.get(e.getKey()), "porcentaje", pct(e.getValue(), conZona)));
        }
        if (agrupadas > 0) localidades.add(Map.<String, Object>of("nombre", "Otras localidades", "porcentaje", pct(agrupadas, conZona)));
        zona.put("localidades", localidades);

        String[] rangos = {"Menos de 25", "25 a 34", "35 a 44", "45 a 54", "55 o más"};
        List<Map<String, Object>> porEdad = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            porEdad.add(Map.<String, Object>of("rango", rangos[i], "porcentaje", pct(edades[i], conEdad)));
        }
        Map<String, Object> edad = new LinkedHashMap<>();
        edad.put("rangos", porEdad);
        edad.put("pctSinDato", pct(edadSinDato, total));

        int otrosGustos = 0;
        List<Map<String, Object>> gusto = new ArrayList<>();
        for (Map.Entry<String, Integer> e : gustos.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).toList()) {
            if (e.getValue() < 3 || gusto.size() >= 6) { otrosGustos += e.getValue(); continue; }
            gusto.add(Map.<String, Object>of("genero", e.getKey(), "porcentaje", pct(e.getValue(), conGusto)));
        }
        if (otrosGustos > 0) gusto.add(Map.<String, Object>of("genero", "Otros", "porcentaje", pct(otrosGustos, conGusto)));
        Map<String, Object> gustoMap = new LinkedHashMap<>();
        gustoMap.put("generos", gusto);
        gustoMap.put("pctSinDato", pct(gustoSinDato, total));

        r.put("zona", zona);
        r.put("edad", edad);
        r.put("gusto", gustoMap);
        cachePublico.put(cinemaId, new CachePublico(ahora, n, r));
        return r;
    }

    private static int pct(int parte, int base) {
        return base <= 0 ? 0 : (int) Math.round(100.0 * parte / base);
    }

    private static String normalizar(String texto) {
        if (texto == null) return "";
        return java.text.Normalizer.normalize(texto, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
    }

    private static List<VisitaFila> filtrar(List<VisitaFila> todas, LocalDate desde, LocalDate hasta) {
        if (desde == null) return todas;
        return todas.stream().filter(f -> !f.fecha().isBefore(desde) && !f.fecha().isAfter(hasta)).toList();
    }

    private Map<Long, String> nombresDeOperarios(List<VisitaFila> filas) {
        Set<Long> ids = filas.stream().map(VisitaFila::scannedBy).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> r = new HashMap<>();
        staffRepo.findAllById(ids).forEach(s -> r.put(s.getId(), s.getName()));
        return r;
    }
}