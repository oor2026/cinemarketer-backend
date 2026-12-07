package com.example.demo.web.controllers;

import com.example.demo.application.services.AgendaDeCineBusquedaService;
import com.example.demo.application.services.AgendaDeCineScraperService;
import com.example.demo.application.services.RecomendacionEspirituService;
import com.example.demo.domain.user.User;
import com.example.demo.domain.user.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/cartelera")
public class CarteleraController {

    private final AgendaDeCineScraperService agendaDeCineScraperService;
    private final AgendaDeCineBusquedaService agendaDeCineBusquedaService;
    private final com.example.demo.application.services.CarteleraPreciosService carteleraPreciosService;
    private final RecomendacionEspirituService recomendacionEspirituService;
    private final UserRepository userRepository;
    private final com.example.demo.application.services.NacionalidadPeliculaService nacionalidadPeliculaService;
    private final com.example.demo.application.services.UbicacionReferenciaService ubicacionReferenciaService;

    public CarteleraController(AgendaDeCineScraperService agendaDeCineScraperService,
                               AgendaDeCineBusquedaService agendaDeCineBusquedaService,
                               com.example.demo.application.services.CarteleraPreciosService carteleraPreciosService,
                               RecomendacionEspirituService recomendacionEspirituService,
                               UserRepository userRepository,
                               com.example.demo.application.services.NacionalidadPeliculaService nacionalidadPeliculaService, com.example.demo.application.services.UbicacionReferenciaService ubicacionReferenciaService) {
        this.agendaDeCineScraperService = agendaDeCineScraperService;
        this.agendaDeCineBusquedaService = agendaDeCineBusquedaService;
        this.carteleraPreciosService = carteleraPreciosService;
        this.recomendacionEspirituService = recomendacionEspirituService;
        this.userRepository = userRepository;
        this.nacionalidadPeliculaService = nacionalidadPeliculaService;
        this.ubicacionReferenciaService = ubicacionReferenciaService;
    }

    // GET /api/cartelera/peliculas — películas en cartelera (agendadecine.com/en-cartel).
    @GetMapping("/peliculas")
    public ResponseEntity<?> getPeliculasEnCartelera() {
        return ResponseEntity.ok(agendaDeCineScraperService.obtenerPeliculasEnCartelera());
    }

    // GET /api/cartelera/peliculas/{slug}/funciones — todas las funciones
    // reales de una película puntual (cine, día, horario, formato).
    @GetMapping("/peliculas/{slug}/funciones")
    public ResponseEntity<?> getFunciones(@PathVariable String slug) {
        try {
            return ResponseEntity.ok(agendaDeCineScraperService.obtenerFunciones(slug));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "No pudimos traer las funciones de esta película"));
        }
    }

    // GET /api/cartelera/peliculas/{slug}/funciones-por-geografia?provincia=X&localidad=Y
    // Mismas funciones que el endpoint anterior, pero acotadas a una
    // provincia/localidad — el paso "¿Dónde estás?" que se agrega antes
    // de mostrar resultados, tanto viniendo de "Ya sé qué quiero ver"
    // como de "¿Alguna recomendación?".
    // Con &cadena=Espacios INCAA (opcional) solo cuenta los cines de esa cadena: lo usa "Cine argentino".
    @GetMapping("/peliculas/{slug}/funciones-por-geografia")
    public ResponseEntity<?> getFuncionesPorGeografia(
            @PathVariable String slug,
            @RequestParam String provincia,
            @RequestParam(required = false) String localidad,
            @RequestParam(required = false) String cadena) {
        try {
            var zona = agendaDeCineScraperService.obtenerFuncionesPorPeliculaYGeografiaConZona(slug, provincia, localidad, cadena);
            return ResponseEntity.ok(zona.funciones().stream().map(f -> conPrecio(f, zona.zonaAmpliada())).toList());
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "No pudimos traer las funciones de esta película en esa zona"));
        }
    }

    // GET /api/cartelera/cines-cercanos — con lat+lng, ordena por distancia
    // real; con texto (sin lat/lng), filtra por nombre/ciudad/dirección;
    // sin ninguno de los dos, devuelve todos los cines activos.
    @GetMapping("/cines-cercanos")
    public ResponseEntity<?> getCinesCercanos(
            @RequestParam(required = false) Double lat,
            @RequestParam(required = false) Double lng,
            @RequestParam(required = false) String texto) {
        if (lat != null && lng != null) {
            return ResponseEntity.ok(agendaDeCineBusquedaService.obtenerCinesCercanos(lat, lng));
        }
        return ResponseEntity.ok(agendaDeCineBusquedaService.obtenerCinesPorTexto(texto));
    }

    // GET /api/cartelera/cadenas — cadenas disponibles en el directorio.
    @GetMapping("/cadenas")
    public ResponseEntity<?> getCadenas() {
        // Todavía no están cargadas las funciones (recién arrancó el backend): no se sabe qué
        // cadenas tienen funciones, y mostrarlas todas sería incorrecto. Se responde 503 para que
        // el front siga mostrando "Cargando" y reintente en unos segundos.
        if (!agendaDeCineScraperService.cadenasListas()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .header("Retry-After", "3")
                    .body(Map.of("estado", "cargando"));
        }
        return ResponseEntity.ok(agendaDeCineScraperService.obtenerCadenasDisponibles());
    }

    // GET /api/cartelera/logos-propios — logos de los cines cargados a mano (nombre del cine → URL).
    @GetMapping("/logos-propios")
    public ResponseEntity<?> getLogosPropios() {
        return ResponseEntity.ok(agendaDeCineScraperService.obtenerLogosPropios());
    }

    // GET /api/cartelera/pelicula-info?titulo=Guardianes del Museo 2 — datos de una película en
    // cartelera. Por ahora la sinopsis (null si agendadecine no la tiene).
    @GetMapping("/pelicula-info")
    public ResponseEntity<?> getPeliculaInfo(@RequestParam String titulo) {
        Map<String, Object> info = new java.util.LinkedHashMap<>();
        info.put("titulo", titulo);
        info.put("sinopsis", agendaDeCineScraperService.obtenerSinopsis(titulo));
        return ResponseEntity.ok(info);
    }

    // GET /api/cartelera/funciones?cadena=Cinemark — todas las funciones
    // (de cualquier película) en cines de esa cadena.
    @GetMapping("/funciones")
    public ResponseEntity<?> getFuncionesPorCadena(@RequestParam String cadena) {
        return ResponseEntity.ok(agendaDeCineScraperService.obtenerFuncionesPorCadena(cadena)
                .stream().map(this::conPrecio).toList());
    }

    // Sucursal de una cadena tal como la espera el front (campo "nombre"). Se
    // devuelve esto y no la entidad Cinema: el front lee "nombre", no "name", y
    // la entidad trae colecciones (imágenes, sorteos) que se cargaban con una
    // consulta por cine.
    public record CineDeCadena(Long id, String nombre, String nombreVisible, String cadena, String ciudad, String provincia, String direccion) {}

    // GET /api/cartelera/cadenas/{cadena}/cines — sucursales de una cadena, por nombre.
    @GetMapping("/cadenas/{cadena}/cines")
    public ResponseEntity<?> getCinesPorCadena(@PathVariable String cadena) {
        var cines = agendaDeCineScraperService.obtenerCinesPorCadena(cadena).stream()
                .map(c -> new CineDeCadena(c.getId(), c.getName(), agendaDeCineScraperService.nombreVisibleDe(c), agendaDeCineScraperService.cadenaDe(c), c.getCity(), c.getProvince(), c.getAddress()))
                .sorted(java.util.Comparator.comparing(CineDeCadena::nombre, java.util.Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();
        return ResponseEntity.ok(cines);
    }

    // GET /api/cartelera/cadenas/{cadena}/peliculas?provincia=X&localidad=Y — películas que se dan en los
    // cines de esa cadena dentro de la zona, con póster, sinopsis y en cuántas salas están. Lo usa
    // "Cine argentino" con la cadena "Espacios INCAA". Responde { peliculas: [...], zonaAmpliada }.
    // Con &soloArgentinas=true deja solo las películas argentinas (coproducciones incluidas).
    @GetMapping("/cadenas/{cadena}/peliculas")
    public ResponseEntity<?> getPeliculasDeCadenaEnZona(
            @PathVariable String cadena,
            @RequestParam String provincia,
            @RequestParam(required = false) String localidad,
            @RequestParam(defaultValue = "false") boolean soloArgentinas) {
        try {
            java.util.function.Predicate<AgendaDeCineScraperService.PeliculaEnCartelera> filtro = soloArgentinas
                    ? p -> nacionalidadPeliculaService.esArgentina(p.tmdbId(), p.paisesOrigen())
                    : null;
            return ResponseEntity.ok(agendaDeCineScraperService.obtenerPeliculasDeCadenaEnZona(cadena, provincia, localidad, filtro));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "No pudimos traer las películas de esa zona"));
        }
    }

    // GET /api/cartelera/funciones-por-cine?cine=NombreExacto&cineId=123 — funciones de una
    // sucursal puntual (de cualquier película). Con cineId se cruzan por id de complejo; sin él,
    // por nombre.
    @GetMapping("/funciones-por-cine")
    public ResponseEntity<?> getFuncionesPorCine(@RequestParam String cine,
                                                 @RequestParam(required = false) Long cineId) {
        return ResponseEntity.ok(agendaDeCineScraperService.obtenerFuncionesPorCine(cine, cineId)
                .stream().map(this::conPrecio).toList());
    }

    // GET /api/cartelera/organizar-salida?provincia=X&localidad=Y&fecha=YYYY-MM-DD&horario=manana|tarde|noche
    @GetMapping("/organizar-salida")
    public ResponseEntity<?> organizarSalida(
            @RequestParam String provincia,
            @RequestParam(required = false) String localidad,
            @RequestParam String fecha,
            @RequestParam(required = false) String horario,
            @RequestParam(required = false, defaultValue = "false") boolean cerca) {
        try {
            java.time.LocalDate fechaParsed = java.time.LocalDate.parse(fecha);
            // Punto de referencia de la zona que la persona cargó en su perfil: el CENTRO de su localidad o
            // barrio. Desde ahí se mide la distancia a cada cine. No es su casa: por eso el front la muestra
            // como "a ~2,4 km de Belgrano". Si esa localidad no tiene punto, no hay distancia y todo queda como antes.
            var referencia = ubicacionReferenciaService.resolver(provincia, localidad);

            // "Cerca tuyo" (cerca=true: lo manda solo Hoy cerca tuyo): todo lo que hay hasta RADIO_CERCA_KM del punto
            // de la zona, de la función más cercana a la más lejana. Las otras pantallas que usan este endpoint (como
            // Organizar una salida) no mandan "cerca" y siguen igual, con su zona ampliada; y si la localidad no tiene
            // punto de referencia no se puede medir, así que tampoco hay radio.
            var zona = (cerca && referencia.isPresent())
                    ? agendaDeCineScraperService.organizarSalidaCerca(provincia, localidad,
                    referencia.get().lat(), referencia.get().lng(),
                    com.example.demo.application.services.UbicacionReferenciaService.RADIO_CERCA_KM,
                    fechaParsed, horario)
                    : agendaDeCineScraperService.organizarSalidaConZona(provincia, localidad, fechaParsed, horario);

            var resultado = zona.funciones().stream().map(f -> {
                Map<String, Object> dto = conPrecio(f, zona.zonaAmpliada());

                // Distancia en línea recta, con un decimal. Null si falta el punto de la zona o la posición del cine.
                Double distanciaKm = null;
                if (referencia.isPresent() && f.cineLat() != null && f.cineLng() != null) {
                    double km = com.example.demo.application.services.UbicacionReferenciaService.distanciaKm(
                            referencia.get().lat(), referencia.get().lng(), f.cineLat(), f.cineLng());
                    distanciaKm = Math.round(km * 10) / 10.0;
                }
                dto.put("distanciaKm", distanciaKm);
                dto.put("distanciaDesde", distanciaKm == null ? null : referencia.get().localidad());
                return dto;
            }).toList();

            return ResponseEntity.ok(resultado);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "No pudimos armar los resultados"));
        }
    }

    // Una función con todo lo que el front necesita para mostrarla: sus datos de
    // siempre más el precio de ESA función según su día y horario. Lo usan todos
    // los endpoints que devuelven funciones, así que cada atajo de Cartelera
    // recibe lo mismo.
    // - precioReferencia: lo que cuesta la entrada ese día; null si no hay precio.
    // - precioRegular: la tarifa regular de ese día.
    // - tarifaReducida: el precio de referencia es una tarifa reducida.
    // - promocion: "2X1" cuando esa tarifa es un 2x1 (el precio es por entrada,
    //   pero comprando de a dos); null en cualquier otro caso.
    // - tarifaDescripcion: cuándo rige esa tarifa ("Lun a mié"); null si no hay.
    // - precioOnline: si comprando por web o boletería electrónica sale menos,
    //   ese precio; null si no.
    // - precioDesde: la sucursal tiene salas premium (Premier, Comfort, Atmos...)
    //   que la función no distingue, así que el precio es el de la sala base.
    // - zonaAmpliada: en la localidad pedida no había funciones y se muestran las
    //   de toda la provincia (en CABA, de toda la ciudad). Es igual para todas
    //   las funciones de una misma respuesta.
    private Map<String, Object> conPrecio(AgendaDeCineScraperService.FuncionScrapeada f) {
        return conPrecio(f, false);
    }

    private Map<String, Object> conPrecio(AgendaDeCineScraperService.FuncionScrapeada f, boolean zonaAmpliada) {
        Map<String, Object> dto = new java.util.HashMap<>();
        dto.put("peliculaTitulo", f.peliculaTitulo());
        dto.put("provincia", f.provincia());
        dto.put("cineNombre", f.cineNombre());
        dto.put("dia", f.dia());
        dto.put("esHoy", f.esHoy());
        dto.put("horario", f.horario());
        dto.put("formato", f.formato());
        dto.put("idioma", f.idioma());
        dto.put("poster", f.poster());
        dto.put("genero", f.genero());
        dto.put("duracionMinutos", f.duracionMinutos());

        var precio = carteleraPreciosService.obtenerPrecioDelDia(f.cineNombre(), f.formato(), f.dia(), f.horario());
        dto.put("precioReferencia", precio == null ? null : precio.precio());
        dto.put("precioRegular", precio == null ? null : precio.precioRegular());
        dto.put("tarifaReducida", precio != null && precio.tarifaReducida());
        dto.put("promocion", precio != null && precio.dosPorUno() ? "2X1" : null);
        dto.put("tarifaDescripcion", precio == null ? null : precio.tarifaDescripcion());
        dto.put("precioOnline", precio == null ? null : precio.precioOnline());
        dto.put("precioDesde", precio != null && precio.precioDesde());
        dto.put("zonaAmpliada", zonaAmpliada);
        return dto;
    }

    // DIAGNÓSTICO TEMPORAL: qué trae agendadecine de una película (para detectar si es argentina).
    // GET /api/cartelera/diagnostico/agendadecine?slug=la-casa — se borra cuando se defina.
    @GetMapping("/diagnostico/agendadecine")
    public ResponseEntity<?> diagnosticoAgendaDeCine(@RequestParam String slug) {
        try {
            return ResponseEntity.ok(agendaDeCineScraperService.diagnosticoPelicula(slug));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", String.valueOf(e.getMessage())));
        }
    }

    @GetMapping("/precio-referencia")
    public ResponseEntity<?> getPrecioReferencia(@RequestParam String cine, @RequestParam String formato) {
        Double precio = carteleraPreciosService.obtenerPrecioReferencia(cine, formato);
        if (precio == null) {
            return ResponseEntity.ok(Map.of("disponible", false));
        }
        Map<String, Object> respuesta = new java.util.HashMap<>();
        respuesta.put("disponible", true);
        respuesta.put("precio", precio);
        // Si el precio de este cine está cargado a mano, se informa desde
        // qué fecha rige (ej. la del PDF de Cines Dino).
        String fechaManual = carteleraPreciosService.obtenerFechaPrecioManual(cine);
        if (fechaManual != null) {
            respuesta.put("actualizadoAl", fechaManual);
        }
        return ResponseEntity.ok(respuesta);
    }

    // GET /api/cartelera/recomendacion-espiritu — "¿Alguna recomendación?"
    @GetMapping("/recomendacion-espiritu")
    public ResponseEntity<?> getRecomendacionEspiritu(Authentication authentication) {
        try {
            User user = userRepository.findByEmail(authentication.getName())
                    .orElseThrow(() -> new RuntimeException("Usuario no encontrado"));
            return ResponseEntity.ok(recomendacionEspirituService.recomendar(user.getId()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "No pudimos armar tu recomendación"));
        }
    }
}