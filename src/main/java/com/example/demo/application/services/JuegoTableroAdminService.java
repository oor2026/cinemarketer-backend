package com.example.demo.application.services;

import com.example.demo.application.services.JuegoAdminService.JuegoException;
import com.example.demo.domain.juego.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.security.SecureRandom;
import java.util.*;

/**
 * Juego de tablero (admin): configuración, casilleros especiales, imagen del
 * tablero e historial de tiros de un jugador.
 *
 * Qué se puede cambiar y cuándo:
 * - Casilleros, tiros por día, bonus, segundos por pregunta y casilleros especiales: solo antes de
 *   que empiece la campaña (en borrador o programada sin empezar).
 * - Imagen, sonidos, estilo (tema, colores, fondo, salida y meta) y
 *   personajes: siempre (salvo archivada), porque son estética. Un personaje
 *   que ya eligió algún jugador no se puede borrar.
 */
@Service
public class JuegoTableroAdminService {

    static final long MAX_BYTES_IMAGEN = 5L * 1024 * 1024;
    static final Set<String> FORMATOS_IMAGEN = Set.of("image/jpeg", "image/png", "image/webp");
    static final Set<String> FORMATOS_AUDIO = Set.of("audio/mpeg", "audio/mp3", "audio/ogg", "audio/wav", "audio/x-wav",
            "audio/wave", "audio/webm", "audio/mp4", "audio/x-m4a", "audio/aac");
    // Acierto y error son efectos cortos; la música de fondo puede pesar más.
    static final long MAX_BYTES_EFECTO = 2L * 1024 * 1024;
    static final long MAX_BYTES_FONDO = 8L * 1024 * 1024;
    static final Set<String> SONIDOS = Set.of("acierto", "error", "fondo");
    // Imágenes del tablero: la del tablero, el fondo de la página, la salida y la meta.
    static final Set<String> IMAGENES = Set.of("tablero", "fondo", "salida", "meta");

    private final JuegoAdminService adminService;
    private final JuegoTableroConfigRepository configRepository;
    private final JuegoTableroCasilleroRepository casilleroRepository;
    private final JuegoTableroTiroRepository tiroRepository;
    private final JuegoPreguntaRepository preguntaRepository;
    private final CloudinaryService cloudinaryService;
    private final JuegoTableroPersonajeRepository personajeRepository;
    private final JuegoTableroEstadoRepository estadoRepository;

    private Random random = new SecureRandom();

    public JuegoTableroAdminService(JuegoAdminService adminService,
                                    JuegoTableroConfigRepository configRepository,
                                    JuegoTableroCasilleroRepository casilleroRepository,
                                    JuegoTableroTiroRepository tiroRepository,
                                    JuegoPreguntaRepository preguntaRepository,
                                    CloudinaryService cloudinaryService,
                                    JuegoTableroPersonajeRepository personajeRepository,
                                    JuegoTableroEstadoRepository estadoRepository) {
        this.adminService = adminService;
        this.configRepository = configRepository;
        this.casilleroRepository = casilleroRepository;
        this.tiroRepository = tiroRepository;
        this.preguntaRepository = preguntaRepository;
        this.cloudinaryService = cloudinaryService;
        this.personajeRepository = personajeRepository;
        this.estadoRepository = estadoRepository;
    }

    // Solo para pruebas.
    void usarAzar(Random random) { this.random = random; }

    // ===================================================================
    // Pedidos y respuestas
    // ===================================================================
    // Los campos que llegan en null no se tocan. Para los colores, "" vuelve al color de Cinemarketer.
    public record ConfigRequest(Integer casilleros, Integer tirosPorDia, Integer bonusMeta,
                                String sonidoAciertoUrl, String sonidoErrorUrl, String sonidoFondoUrl,
                                String tema, String fondoColor, String acentoColor, Integer segundosPorPregunta) {
        public ConfigRequest(Integer casilleros, Integer tirosPorDia, Integer bonusMeta,
                             String sonidoAciertoUrl, String sonidoErrorUrl, String sonidoFondoUrl) {
            this(casilleros, tirosPorDia, bonusMeta, sonidoAciertoUrl, sonidoErrorUrl, sonidoFondoUrl, null, null, null, null);
        }

        public ConfigRequest(Integer casilleros, Integer tirosPorDia, Integer bonusMeta,
                             String sonidoAciertoUrl, String sonidoErrorUrl, String sonidoFondoUrl,
                             String tema, String fondoColor, String acentoColor) {
            this(casilleros, tirosPorDia, bonusMeta, sonidoAciertoUrl, sonidoErrorUrl, sonidoFondoUrl, tema, fondoColor, acentoColor, null);
        }
    }

    // usos = cuántos jugadores lo eligieron (si es más de 0, no se puede borrar).
    public record PersonajeAdmin(Long id, String nombre, String imagenUrl, int orden, long usos) {}

    public record CasilleroRequest(Integer posicion, String tipo, Integer valor) {}

    // Para repartir al azar: cuántos de cada tipo y con qué valor.
    public record Pedido(String tipo, Integer cantidad, Integer valor) {}

    public record GenerarRequest(List<Pedido> pedidos) {}

    // segundosPorPregunta: el tiempo para responder (se guarda en la campaña, pero en el tablero se edita acá).
    public record TableroAdmin(JuegoTableroConfig config, boolean configurado, List<JuegoTableroCasillero> casilleros,
                               long preguntasEnBanco, boolean estructuraEditable, List<PersonajeAdmin> personajes,
                               int segundosPorPregunta) {}

    // ===================================================================
    // Ver
    // ===================================================================
    @Transactional(readOnly = true)
    public TableroAdmin ver(Long campaniaId) {
        JuegoCampania c = campaniaTablero(campaniaId);
        Optional<JuegoTableroConfig> guardada = configRepository.findById(c.getId());
        JuegoTableroConfig cfg = guardada.orElseGet(() -> nuevaConfig(c.getId()));
        return new TableroAdmin(cfg, guardada.isPresent(),
                casilleroRepository.findByCampaniaIdOrderByPosicionAsc(c.getId()),
                preguntaRepository.countByCampaniaId(c.getId()), estructuraEditable(c), personajes(c.getId()),
                c.getSegundosPorPregunta() == null ? 15 : c.getSegundosPorPregunta());
    }

    private List<PersonajeAdmin> personajes(Long campaniaId) {
        return personajeRepository.findByCampaniaIdOrderByOrdenAscIdAsc(campaniaId).stream()
                .map(p -> new PersonajeAdmin(p.getId(), p.getNombre(), p.getImagenUrl(), p.getOrden(),
                        estadoRepository.countByCampaniaIdAndPersonajeId(campaniaId, p.getId())))
                .toList();
    }

    // ===================================================================
    // Configuración
    // ===================================================================
    @Transactional
    public TableroAdmin guardarConfig(Long campaniaId, ConfigRequest req) {
        if (req == null) throw new JuegoException(400, "Faltan los datos del tablero");
        JuegoCampania c = campaniaTablero(campaniaId);
        exigirNoArchivada(c);
        JuegoTableroConfig cfg = configRepository.findById(c.getId()).orElseGet(() -> nuevaConfig(c.getId()));

        boolean cambiaEstructura = (req.casilleros() != null && !req.casilleros().equals(cfg.getCasilleros()))
                || (req.tirosPorDia() != null && !req.tirosPorDia().equals(cfg.getTirosPorDia()))
                || (req.bonusMeta() != null && !req.bonusMeta().equals(cfg.getBonusMeta()))
                || (req.segundosPorPregunta() != null && !req.segundosPorPregunta().equals(c.getSegundosPorPregunta()));
        if (cambiaEstructura) {
            exigirEstructuraEditable(c);
            if (req.segundosPorPregunta() != null) {
                entre(req.segundosPorPregunta(), 5, 120, "El tiempo por pregunta (en segundos)");
                c.setSegundosPorPregunta(req.segundosPorPregunta());
                adminService.guardarCampania(c);
            }
            if (req.casilleros() != null) entre(req.casilleros(), 10, JuegoTableroConfig.MAX_CASILLEROS, "La cantidad de casilleros");
            if (req.tirosPorDia() != null) entre(req.tirosPorDia(), 1, 50, "Los tiros por día");
            if (req.bonusMeta() != null) entre(req.bonusMeta(), 0, 10000, "El bonus por llegar a la meta");
            if (req.casilleros() != null) cfg.setCasilleros(req.casilleros());
            if (req.tirosPorDia() != null) cfg.setTirosPorDia(req.tirosPorDia());
            if (req.bonusMeta() != null) cfg.setBonusMeta(req.bonusMeta());
        }
        // Sonidos por enlace: solo si vienen en el pedido (para subir o quitar archivos están sus propios endpoints).
        if (req.sonidoAciertoUrl() != null) cfg.setSonidoAciertoUrl(url(req.sonidoAciertoUrl(), "El sonido de acierto"));
        if (req.sonidoErrorUrl() != null) cfg.setSonidoErrorUrl(url(req.sonidoErrorUrl(), "El sonido de error"));
        if (req.sonidoFondoUrl() != null) cfg.setSonidoFondoUrl(url(req.sonidoFondoUrl(), "La música de fondo"));
        // Estilo de la página
        if (req.tema() != null) {
            String tema = req.tema().trim().toUpperCase();
            if (!JuegoTableroConfig.TEMA_OSCURO.equals(tema) && !JuegoTableroConfig.TEMA_CLARO.equals(tema)) {
                throw new JuegoException(400, "El tema tiene que ser OSCURO o CLARO");
            }
            cfg.setTema(tema);
        }
        if (req.fondoColor() != null) cfg.setFondoColor(color(req.fondoColor(), "El color de fondo"));
        if (req.acentoColor() != null) cfg.setAcentoColor(color(req.acentoColor(), "El color de acento"));
        configRepository.save(cfg);

        // Si el tablero se achicó, los especiales que quedaron afuera (o en la meta) se borran.
        if (cambiaEstructura) {
            List<JuegoTableroCasillero> afuera = casilleroRepository.findByCampaniaIdOrderByPosicionAsc(c.getId()).stream()
                    .filter(x -> x.getPosicion() >= cfg.getCasilleros())
                    .toList();
            if (!afuera.isEmpty()) casilleroRepository.deleteAll(afuera);
        }
        return ver(campaniaId);
    }

    // ===================================================================
    // Casilleros especiales
    // ===================================================================

    // Reparte al azar los casilleros pedidos. Reemplaza los que había.
    @Transactional
    public TableroAdmin generar(Long campaniaId, GenerarRequest req) {
        if (req == null || req.pedidos() == null) throw new JuegoException(400, "Faltan los casilleros a repartir");
        JuegoCampania c = campaniaTablero(campaniaId);
        exigirEstructuraEditable(c);
        JuegoTableroConfig cfg = configGuardada(c);

        Map<String, Integer> cantidades = new HashMap<>();
        Map<String, Integer> valores = new HashMap<>();
        for (Pedido p : req.pedidos()) {
            if (p == null || p.cantidad() == null || p.cantidad() == 0) continue;
            if (p.cantidad() < 0) throw new JuegoException(400, "La cantidad no puede ser negativa");
            TableroReglas.validarValor(p.tipo(), p.valor());
            cantidades.merge(p.tipo(), p.cantidad(), Integer::sum);
            valores.put(p.tipo(), JuegoTableroCasillero.TIRA_DE_NUEVO.equals(p.tipo()) ? 0 : p.valor());
        }
        SortedMap<Integer, String> reparto = TableroReglas.repartir(cfg.getCasilleros(), cantidades, random);

        casilleroRepository.borrarDeCampania(c.getId());
        List<JuegoTableroCasillero> nuevos = new ArrayList<>();
        reparto.forEach((pos, tipo) -> nuevos.add(casillero(c.getId(), pos, tipo, valores.get(tipo))));
        casilleroRepository.saveAll(nuevos);
        return ver(campaniaId);
    }

    // Guarda la lista completa de casilleros especiales tal como la dejó el admin (edición uno por uno).
    @Transactional
    public TableroAdmin guardarCasilleros(Long campaniaId, List<CasilleroRequest> lista) {
        if (lista == null) throw new JuegoException(400, "Faltan los casilleros");
        JuegoCampania c = campaniaTablero(campaniaId);
        exigirEstructuraEditable(c);
        JuegoTableroConfig cfg = configGuardada(c);

        Set<Integer> usadas = new HashSet<>();
        List<JuegoTableroCasillero> nuevos = new ArrayList<>();
        for (CasilleroRequest r : lista) {
            if (r == null || r.posicion() == null) throw new JuegoException(400, "Falta la posición de un casillero");
            if (r.posicion() < 1 || r.posicion() >= cfg.getCasilleros()) {
                throw new JuegoException(400, "El casillero " + r.posicion() + " no puede ser especial: van del 1 al "
                        + (cfg.getCasilleros() - 1) + " (la salida y la meta no)");
            }
            if (!usadas.add(r.posicion())) throw new JuegoException(400, "El casillero " + r.posicion() + " está repetido");
            TableroReglas.validarValor(r.tipo(), r.valor());
            nuevos.add(casillero(c.getId(), r.posicion(), r.tipo(),
                    JuegoTableroCasillero.TIRA_DE_NUEVO.equals(r.tipo()) ? 0 : r.valor()));
        }
        casilleroRepository.borrarDeCampania(c.getId());
        casilleroRepository.saveAll(nuevos);
        return ver(campaniaId);
    }

    // ===================================================================
    // Imágenes: tablero, fondo de la página, salida y meta
    // ===================================================================
    @Transactional
    public TableroAdmin subirImagen(Long campaniaId, MultipartFile archivo) {
        return subirImagen(campaniaId, "tablero", archivo);
    }

    @Transactional
    public TableroAdmin quitarImagen(Long campaniaId) {
        return quitarImagen(campaniaId, "tablero");
    }

    @Transactional
    public TableroAdmin subirImagen(Long campaniaId, String cual, MultipartFile archivo) {
        JuegoCampania c = campaniaTablero(campaniaId);
        exigirNoArchivada(c);
        if (!IMAGENES.contains(cual)) throw new JuegoException(404, "Imagen desconocida: " + cual);
        validarImagen(archivo);

        JuegoTableroConfig cfg = configRepository.findById(c.getId()).orElseGet(() -> nuevaConfig(c.getId()));
        String url = subirACloudinary(archivo, JuegoImagenService.CARPETA + "/tablero");
        String anterior = imagen(cfg, cual);
        ponerImagen(cfg, cual, url);
        configRepository.save(cfg);
        borrarDeCloudinary(anterior);
        return ver(campaniaId);
    }

    @Transactional
    public TableroAdmin quitarImagen(Long campaniaId, String cual) {
        JuegoCampania c = campaniaTablero(campaniaId);
        exigirNoArchivada(c);
        if (!IMAGENES.contains(cual)) throw new JuegoException(404, "Imagen desconocida: " + cual);
        configRepository.findById(c.getId()).ifPresent(cfg -> {
            String anterior = imagen(cfg, cual);
            ponerImagen(cfg, cual, null);
            configRepository.save(cfg);
            borrarDeCloudinary(anterior);
        });
        return ver(campaniaId);
    }

    private static String imagen(JuegoTableroConfig cfg, String cual) {
        return switch (cual) {
            case "fondo" -> cfg.getFondoImagenUrl();
            case "salida" -> cfg.getSalidaImagenUrl();
            case "meta" -> cfg.getMetaImagenUrl();
            default -> cfg.getImagenUrl();
        };
    }

    private static void ponerImagen(JuegoTableroConfig cfg, String cual, String url) {
        switch (cual) {
            case "fondo" -> cfg.setFondoImagenUrl(url);
            case "salida" -> cfg.setSalidaImagenUrl(url);
            case "meta" -> cfg.setMetaImagenUrl(url);
            default -> cfg.setImagenUrl(url);
        }
    }

    private static void validarImagen(MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) throw new JuegoException(400, "No llegó ninguna imagen");
        if (archivo.getSize() > MAX_BYTES_IMAGEN) throw new JuegoException(400, "La imagen pesa más de 5 MB");
        String formato = archivo.getContentType() == null ? "" : archivo.getContentType().toLowerCase();
        if (!FORMATOS_IMAGEN.contains(formato)) throw new JuegoException(400, "La imagen tiene que ser JPG, PNG o WEBP");
    }

    private String subirACloudinary(MultipartFile archivo, String carpeta) {
        try {
            return cloudinaryService.uploadImage(archivo, carpeta);
        } catch (Exception e) {
            throw new JuegoException(502, "No se pudo subir la imagen. Probá de nuevo.");
        }
    }

    // ===================================================================
    // Personajes (fichas)
    // ===================================================================
    @Transactional
    public TableroAdmin agregarPersonaje(Long campaniaId, String nombre, MultipartFile archivo) {
        JuegoCampania c = campaniaTablero(campaniaId);
        exigirNoArchivada(c);
        String limpio = nombre == null ? "" : nombre.trim();
        if (limpio.isEmpty()) throw new JuegoException(400, "Poné el nombre del personaje");
        if (limpio.length() > JuegoTableroPersonaje.MAX_NOMBRE) {
            throw new JuegoException(400, "El nombre del personaje no puede pasar los " + JuegoTableroPersonaje.MAX_NOMBRE + " caracteres");
        }
        List<JuegoTableroPersonaje> actuales = personajeRepository.findByCampaniaIdOrderByOrdenAscIdAsc(c.getId());
        if (actuales.size() >= JuegoTableroPersonaje.MAX_POR_CAMPANIA) {
            throw new JuegoException(400, "Ya hay " + JuegoTableroPersonaje.MAX_POR_CAMPANIA + " personajes, que es el máximo");
        }
        if (actuales.stream().anyMatch(p -> p.getNombre().equalsIgnoreCase(limpio))) {
            throw new JuegoException(400, "Ya hay un personaje con ese nombre");
        }
        validarImagen(archivo);

        JuegoTableroPersonaje p = new JuegoTableroPersonaje();
        p.setCampaniaId(c.getId());
        p.setNombre(limpio);
        p.setImagenUrl(subirACloudinary(archivo, JuegoImagenService.CARPETA + "/tablero/personajes"));
        p.setOrden(actuales.stream().mapToInt(JuegoTableroPersonaje::getOrden).max().orElse(0) + 1);
        personajeRepository.save(p);
        return ver(campaniaId);
    }

    @Transactional
    public TableroAdmin quitarPersonaje(Long campaniaId, Long personajeId) {
        JuegoCampania c = campaniaTablero(campaniaId);
        exigirNoArchivada(c);
        JuegoTableroPersonaje p = personajeRepository.findByIdAndCampaniaId(personajeId, c.getId())
                .orElseThrow(() -> new JuegoException(404, "No existe ese personaje"));
        long usos = estadoRepository.countByCampaniaIdAndPersonajeId(c.getId(), p.getId());
        if (usos > 0) {
            throw new JuegoException(409, "No se puede borrar: ya lo " + (usos == 1 ? "eligió 1 jugador" : "eligieron " + usos + " jugadores"));
        }
        personajeRepository.delete(p);
        borrarDeCloudinary(p.getImagenUrl());
        return ver(campaniaId);
    }

    // ===================================================================
    // Sonidos (acierto, error y música de fondo)
    // ===================================================================
    @Transactional
    public TableroAdmin subirSonido(Long campaniaId, String cual, MultipartFile archivo) {
        JuegoCampania c = campaniaTablero(campaniaId);
        exigirNoArchivada(c);
        if (!SONIDOS.contains(cual)) throw new JuegoException(404, "Sonido desconocido: " + cual);
        if (archivo == null || archivo.isEmpty()) throw new JuegoException(400, "No llegó ningún archivo de sonido");
        long max = "fondo".equals(cual) ? MAX_BYTES_FONDO : MAX_BYTES_EFECTO;
        if (archivo.getSize() > max) throw new JuegoException(400, "El sonido pesa más de " + (max / (1024 * 1024)) + " MB");
        String formato = archivo.getContentType() == null ? "" : archivo.getContentType().toLowerCase();
        if (!FORMATOS_AUDIO.contains(formato)) throw new JuegoException(400, "El sonido tiene que ser MP3, OGG, WAV o M4A");

        JuegoTableroConfig cfg = configRepository.findById(c.getId()).orElseGet(() -> nuevaConfig(c.getId()));
        String url;
        try {
            url = cloudinaryService.uploadAudio(archivo, JuegoImagenService.CARPETA + "/tablero/sonidos");
        } catch (Exception e) {
            throw new JuegoException(502, "No se pudo subir el sonido. Probá de nuevo.");
        }
        String anterior = sonido(cfg, cual);
        ponerSonido(cfg, cual, url);
        configRepository.save(cfg);
        borrarAudioDeCloudinary(anterior);
        return ver(campaniaId);
    }

    @Transactional
    public TableroAdmin quitarSonido(Long campaniaId, String cual) {
        JuegoCampania c = campaniaTablero(campaniaId);
        exigirNoArchivada(c);
        if (!SONIDOS.contains(cual)) throw new JuegoException(404, "Sonido desconocido: " + cual);
        configRepository.findById(c.getId()).ifPresent(cfg -> {
            String anterior = sonido(cfg, cual);
            ponerSonido(cfg, cual, null);
            configRepository.save(cfg);
            borrarAudioDeCloudinary(anterior);
        });
        return ver(campaniaId);
    }

    private static String sonido(JuegoTableroConfig cfg, String cual) {
        return switch (cual) {
            case "acierto" -> cfg.getSonidoAciertoUrl();
            case "error" -> cfg.getSonidoErrorUrl();
            default -> cfg.getSonidoFondoUrl();
        };
    }

    private static void ponerSonido(JuegoTableroConfig cfg, String cual, String url) {
        switch (cual) {
            case "acierto" -> cfg.setSonidoAciertoUrl(url);
            case "error" -> cfg.setSonidoErrorUrl(url);
            default -> cfg.setSonidoFondoUrl(url);
        }
    }

    private void borrarAudioDeCloudinary(String url) {
        if (url == null || !url.contains("res.cloudinary.com")) return;
        try { cloudinaryService.deleteAudio(url); } catch (Exception ignorado) { /* queda huérfano, no traba nada */ }
    }

    // ===================================================================
    // Historial de un jugador (para revisar reclamos)
    // ===================================================================
    @Transactional(readOnly = true)
    public List<JuegoTableroTiro> historial(Long campaniaId, Long participanteId) {
        JuegoCampania c = campaniaTablero(campaniaId);
        return tiroRepository.findByCampaniaIdAndParticipanteIdOrderByNumeroAsc(c.getId(), participanteId);
    }

    // ===================================================================
    // Auxiliares
    // ===================================================================
    private JuegoCampania campaniaTablero(Long id) {
        JuegoCampania c = adminService.buscar(id);
        adminService.sincronizarEstado(c);
        if (!c.esTablero()) throw new JuegoException(409, "Esta campaña no es de tablero");
        return c;
    }

    private JuegoTableroConfig configGuardada(JuegoCampania c) {
        return configRepository.findById(c.getId())
                .orElseThrow(() -> new JuegoException(409, "Primero guardá la configuración del tablero (cantidad de casilleros)"));
    }

    private boolean estructuraEditable(JuegoCampania c) {
        return !adminService.empezo(c)
                && (JuegoCampania.BORRADOR.equals(c.getEstado()) || JuegoCampania.PROGRAMADA.equals(c.getEstado()));
    }

    private void exigirEstructuraEditable(JuegoCampania c) {
        if (!estructuraEditable(c)) {
            throw new JuegoException(409, "La campaña ya empezó: el tablero (casilleros, tiros, bonus y tiempo por pregunta) no se puede cambiar");
        }
    }

    private static void exigirNoArchivada(JuegoCampania c) {
        if (JuegoCampania.ARCHIVADA.equals(c.getEstado())) throw new JuegoException(409, "La campaña está archivada");
    }

    private static JuegoTableroConfig nuevaConfig(Long campaniaId) {
        JuegoTableroConfig cfg = new JuegoTableroConfig();
        cfg.setCampaniaId(campaniaId);
        return cfg;
    }

    private static JuegoTableroCasillero casillero(Long campaniaId, int posicion, String tipo, Integer valor) {
        JuegoTableroCasillero x = new JuegoTableroCasillero();
        x.setCampaniaId(campaniaId);
        x.setPosicion(posicion);
        x.setTipo(tipo);
        x.setValor(valor == null ? 0 : valor);
        return x;
    }

    private static void entre(Integer valor, int min, int max, String que) {
        if (valor == null || valor < min || valor > max) {
            throw new JuegoException(400, que + " tiene que estar entre " + min + " y " + max);
        }
    }

    // "#RRGGBB" en mayúsculas; vacío = sin color propio (usa el de Cinemarketer).
    private static String color(String valor, String que) {
        String v = valor.trim();
        if (v.isEmpty()) return null;
        if (!v.matches("#[0-9a-fA-F]{6}")) throw new JuegoException(400, que + " tiene que tener el formato #RRGGBB");
        return v.toUpperCase();
    }

    private static String url(String valor, String que) {
        if (valor == null || valor.isBlank()) return null;
        String u = valor.trim();
        if (u.length() > 500) throw new JuegoException(400, que + ": el enlace es demasiado largo");
        if (!u.startsWith("https://")) throw new JuegoException(400, que + ": el enlace tiene que empezar con https://");
        return u;
    }

    private void borrarDeCloudinary(String url) {
        if (url == null || !url.contains("res.cloudinary.com")) return;
        try { cloudinaryService.deleteImage(url); } catch (Exception ignorado) { /* queda huérfana, no traba nada */ }
    }
}
