package web;

import datos.CargadorConfiguracion;
import datos.ClienteHttp;
import datos.ClienteHttpJava;
import datos.DescargadorDatos;
import datos.GeneradorDatosEjemplo;
import datos.LectorCSV;
import datos.LectorGeoJson;
import estructuras.ListaSimple;
import estructuras.Nodo;
import io.javalin.Javalin;
import io.javalin.http.Context;
import io.javalin.http.HttpStatus;
import io.javalin.http.staticfiles.Location;
import logica.SistemaAlertaNino;
import modelo.Alerta;
import modelo.ClimaDiario;
import modelo.Climatologia;
import modelo.ConfiguracionRiesgo;
import modelo.FuenteDatos;
import modelo.Macrozona;
import modelo.NivelRiesgo;
import modelo.UmbralLluvia;
import modelo.Zona;
import org.eclipse.jetty.server.Connector;
import org.eclipse.jetty.server.ServerConnector;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Capa web REST basada en Javalin 6 para exponer los datos, alertas y pronósticos
 * procesados por {@link SistemaAlertaNino} sin alterar la lógica del proyecto.
 */
public class ServidorWeb {

    public static final int PUERTO_DEFECTO = 7070;
    private static final double RADIO_TIERRA_KM = 6371.0;
    private static final long JETTY_IDLE_TIMEOUT_MS = 180_000L;
    private static final long MINUTOS_CACHE_FRESCO = 10L;
    private static final long INTERVALO_ACTUALIZACION_MINUTOS = 60L;
    private static final DateTimeFormatter FORMATO_ACTUALIZACION =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final SistemaAlertaNino sistema;
    private final List<Zona> zonasUbicacion;
    private final Path rutaGeoJson;
    private final ClienteHttp clienteHttp;
    private final String rutaClimaDiarioDestino;
    private final String rutaConfigDestino;
    private final long pausaDescargaMs;
    private final long esperaBaseReintentoMs;
    private final int maxReintentos;

    private final Object sistemaLock = new Object();
    private final AtomicBoolean actualizando = new AtomicBoolean(false);
    private final ScheduledExecutorService scheduler;
    private volatile Instant ultimaActualizacionExitosaInstant;
    private volatile String ultimaActualizacionTexto;
    private volatile String ultimoErrorActualizacion;

    public ServidorWeb() {
        this(
                new SistemaAlertaNino(),
                cargarZonasEstandar(),
                Path.of(LectorGeoJson.RUTA_GEOJSON_PERU),
                new ClienteHttpJava(),
                GeneradorDatosEjemplo.RUTA_CLIMA_DIARIO_ESTANDAR,
                CargadorConfiguracion.RUTA_CONFIG_DEFECTO,
                2000L,
                60000L,
                4
        );
    }

    public ServidorWeb(SistemaAlertaNino sistema, List<Zona> zonasUbicacion, Path rutaGeoJson) {
        this(
                sistema,
                zonasUbicacion,
                rutaGeoJson,
                new ClienteHttpJava(),
                GeneradorDatosEjemplo.RUTA_CLIMA_DIARIO_ESTANDAR,
                CargadorConfiguracion.RUTA_CONFIG_DEFECTO,
                2000L,
                60000L,
                4
        );
    }

    public ServidorWeb(SistemaAlertaNino sistema,
                       List<Zona> zonasUbicacion,
                       Path rutaGeoJson,
                       ClienteHttp clienteHttp,
                       String rutaClimaDiarioDestino,
                       String rutaConfigDestino,
                       long pausaDescargaMs,
                       long esperaBaseReintentoMs,
                       int maxReintentos) {
        this.sistema = sistema;
        this.zonasUbicacion = (zonasUbicacion != null && !zonasUbicacion.isEmpty())
                ? List.copyOf(zonasUbicacion)
                : extraerZonasDesdeSistema(sistema);
        this.rutaGeoJson = rutaGeoJson;
        this.clienteHttp = (clienteHttp != null) ? clienteHttp : new ClienteHttpJava();
        this.rutaClimaDiarioDestino = rutaClimaDiarioDestino;
        this.rutaConfigDestino = rutaConfigDestino;
        this.pausaDescargaMs = Math.max(0L, pausaDescargaMs);
        this.esperaBaseReintentoMs = Math.max(0L, esperaBaseReintentoMs);
        this.maxReintentos = Math.max(1, maxReintentos);
        this.ultimaActualizacionTexto = sistema.getConfiguracionRiesgo().getUltimaActualizacionReales();
        this.scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread hilo = new Thread(runnable, "jallu-openmeteo-cache");
            hilo.setDaemon(true);
            return hilo;
        });
    }

    public static void main(String[] args) {
        int puerto = resolverPuerto(System.getenv("PORT"));
        ServidorWeb servidor = new ServidorWeb();
        servidor.cargarCacheRealSiExiste();
        Javalin app = servidor.crearAplicacion();
        servidor.iniciarActualizacionProgramada();
        app.start(puerto);
    }

    /**
     * Si ya existen archivos CSV reales guardados en disco (p. ej. tras un reinicio en Render),
     * los carga de inmediato en memoria sin esperar a la descarga en segundo plano.
     */
    public void cargarCacheRealSiExiste() {
        synchronized (sistemaLock) {
            if (sistema.existenCsvRealesGuardados()) {
                sistema.cambiarFuenteDatos(FuenteDatos.REALES);
                this.ultimaActualizacionTexto = sistema.getConfiguracionRiesgo().getUltimaActualizacionReales();
            }
        }
    }

    /**
     * Inicia la actualización en segundo plano al arrancar el servidor y cada 60 minutos.
     */
    public void iniciarActualizacionProgramada() {
        scheduler.scheduleAtFixedRate(() -> {
            if (actualizando.compareAndSet(false, true)) {
                ejecutarActualizacionEnSegundoPlano();
            }
        }, 0L, INTERVALO_ACTUALIZACION_MINUTOS, TimeUnit.MINUTES);
    }

    public void detenerActualizacionProgramada() {
        scheduler.shutdownNow();
    }

    static int resolverPuerto(String valorEnvPort) {
        if (valorEnvPort == null || valorEnvPort.isBlank()) {
            return PUERTO_DEFECTO;
        }
        try {
            int puerto = Integer.parseInt(valorEnvPort.trim());
            return (puerto > 0 && puerto <= 65535) ? puerto : PUERTO_DEFECTO;
        } catch (NumberFormatException ex) {
            return PUERTO_DEFECTO;
        }
    }

    /**
     * Crea y configura la instancia de {@link Javalin} con archivos estáticos en {@code /public}
     * y los endpoints REST JSON requeridos.
     */
    public Javalin crearAplicacion() {
        Javalin app = Javalin.create(config -> {
            config.staticFiles.add(staticFiles -> {
                staticFiles.hostedPath = "/";
                staticFiles.directory = "/public";
                staticFiles.location = Location.CLASSPATH;
            });
            config.bundledPlugins.enableCors(cors -> cors.addRule(it -> it.anyHost()));
            config.jetty.modifyServer(server -> {
                for (Connector connector : server.getConnectors()) {
                    if (connector instanceof ServerConnector serverConnector) {
                        serverConnector.setIdleTimeout(JETTY_IDLE_TIMEOUT_MS);
                    }
                }
            });
        });

        app.get("/api/geojson", this::manejarGeoJson);
        app.get("/api/alertas", this::manejarAlertas);
        app.get("/api/pronostico/{departamento}", this::manejarPronosticoDepartamento);
        app.get("/api/ubicacion", this::manejarUbicacion);
        app.get("/api/estado", this::manejarEstado);
        app.post("/api/actualizar", this::manejarActualizarDatos);

        app.events(event -> event.serverStopping(this::detenerActualizacionProgramada));

        return app;
    }

    private void manejarEstado(Context ctx) {
        ctx.header("Cache-Control", "no-store, no-cache, must-revalidate");
        ctx.json(construirEstadoRespuesta(null, null));
    }

    private void manejarActualizarDatos(Context ctx) {
        if (actualizando.get()) {
            ctx.status(HttpStatus.OK).json(construirEstadoRespuesta(
                    false,
                    "Ya hay una actualización en curso en segundo plano."
            ));
            return;
        }
        if (actualizadoHaceMenosDeDiezMinutos()) {
            ctx.status(HttpStatus.OK).json(construirEstadoRespuesta(
                    false,
                    "Los datos reales se actualizaron recientemente (hace menos de 10 minutos)."
            ));
            return;
        }
        if (!actualizando.compareAndSet(false, true)) {
            ctx.status(HttpStatus.OK).json(construirEstadoRespuesta(
                    false,
                    "Ya hay una actualización en curso en segundo plano."
            ));
            return;
        }

        scheduler.execute(this::ejecutarActualizacionEnSegundoPlano);
        ctx.status(HttpStatus.ACCEPTED).json(construirEstadoRespuesta(
                true,
                "Actualización iniciada en segundo plano desde Open-Meteo."
        ));
    }

    private void ejecutarActualizacionEnSegundoPlano() {
        long inicioMs = System.currentTimeMillis();
        System.out.println("[JALLU Web] Iniciando descarga de pronóstico real desde Open-Meteo (25 departamentos)...");
        try {
            ArrayList<Zona> zonas = new ArrayList<>(zonasUbicacion);
            ConfiguracionRiesgo configActual;
            String carpetaCache;
            synchronized (sistemaLock) {
                configActual = sistema.getConfiguracionRiesgo();
                carpetaCache = sistema.getCarpetaCacheHistorial();
            }

            DescargadorDatos descargador = new DescargadorDatos(clienteHttp, configActual);
            descargador.setCarpetaCacheHistorial(carpetaCache);
            descargador.configurarTiemposEspera(pausaDescargaMs, esperaBaseReintentoMs, maxReintentos);

            ArrayList<ClimaDiario> pronosticos = descargador.descargarPronosticoNacional(
                    zonas,
                    rutaClimaDiarioDestino,
                    null,
                    () -> false
            );

            if (GeneradorDatosEjemplo.RUTA_CLIMA_DIARIO_ESTANDAR.equals(rutaClimaDiarioDestino)
                    && !sistema.existeClimatologiaRealGuardada()) {
                ArrayList<Climatologia> climBase = new ArrayList<>();
                ArrayList<UmbralLluvia> umbralesBase = new ArrayList<>();
                for (Zona z : zonas) {
                    ArrayList<ClimaDiario> deDepto = new ArrayList<>();
                    String claveZona = SistemaAlertaNino.normalizarTextoClave(z.getDepartamento());
                    for (ClimaDiario c : pronosticos) {
                        if (SistemaAlertaNino.normalizarTextoClave(c.getDepartamento()).equals(claveZona)) {
                            deDepto.add(c);
                        }
                    }
                    climBase.addAll(descargador.calcularClimatologiaDepartamento(z.getDepartamento(), deDepto));
                    umbralesBase.add(descargador.calcularUmbralLluviaDepartamento(z.getDepartamento(), deDepto));
                }
                descargador.guardarClimatologiaCsv(GeneradorDatosEjemplo.RUTA_CLIMATOLOGIA_ESTANDAR, climBase);
                descargador.guardarUmbralesLluviaCsv(GeneradorDatosEjemplo.RUTA_UMBRALES_LLUVIA_ESTANDAR, umbralesBase);
            }

            String marcaTiempo = LocalDateTime.now().format(FORMATO_ACTUALIZACION);
            synchronized (sistemaLock) {
                sistema.getConfiguracionRiesgo().setUltimaActualizacionReales(marcaTiempo);
                new CargadorConfiguracion().guardar(rutaConfigDestino, sistema.getConfiguracionRiesgo());
                sistema.cambiarFuenteDatos(FuenteDatos.REALES);
                this.ultimaActualizacionTexto = marcaTiempo;
                this.ultimaActualizacionExitosaInstant = Instant.now();
                this.ultimoErrorActualizacion = null;
            }
            long duracionSeg = Math.max(0L, (System.currentTimeMillis() - inicioMs) / 1000L);
            System.out.printf("[JALLU Web] Actualización Open-Meteo finalizada con éxito (%d registros, %d s).%n",
                    pronosticos.size(), duracionSeg);
        } catch (Throwable ex) {
            String motivo = DescargadorDatos.formatearMotivoParaUsuario(ex);
            this.ultimoErrorActualizacion = "No se pudo actualizar desde Open-Meteo: " + motivo;
            System.err.println("[JALLU Web] Actualización Open-Meteo finalizada con error: " + this.ultimoErrorActualizacion);
        } finally {
            actualizando.set(false);
            System.out.println("[JALLU Web] Estado actualizando=false restablecido.");
        }
    }

    private boolean actualizadoHaceMenosDeDiezMinutos() {
        Instant ultima = this.ultimaActualizacionExitosaInstant;
        if (ultima == null) {
            return false;
        }
        return Duration.between(ultima, Instant.now()).toMinutes() < MINUTOS_CACHE_FRESCO;
    }

    private Map<String, Object> construirEstadoRespuesta(Boolean iniciado, String mensaje) {
        Map<String, Object> estado = new LinkedHashMap<>();
        synchronized (sistemaLock) {
            estado.put("actualizando", actualizando.get());
            estado.put("ultimaActualizacion", ultimaActualizacionTexto);
            estado.put("usandoEjemplo", sistema.getFuenteDatosActual() == FuenteDatos.EJEMPLO);
            estado.put("fechaEvaluada", sistema.getFechaSeleccionada() != null
                    ? sistema.getFechaSeleccionada().toString()
                    : null);
            if (ultimoErrorActualizacion != null) {
                estado.put("ultimoError", ultimoErrorActualizacion);
            }
        }
        if (iniciado != null) {
            estado.put("iniciado", iniciado);
        }
        if (mensaje != null) {
            estado.put("mensaje", mensaje);
        }
        return estado;
    }

    private void manejarGeoJson(Context ctx) {
        if (rutaGeoJson == null || !Files.exists(rutaGeoJson)) {
            ctx.status(HttpStatus.NOT_FOUND).json(Map.of(
                    "error", "Archivo GeoJSON no encontrado en " + LectorGeoJson.RUTA_GEOJSON_PERU
            ));
            return;
        }
        try {
            String contenido = Files.readString(rutaGeoJson, StandardCharsets.UTF_8);
            ctx.contentType("application/json; charset=UTF-8").result(contenido);
        } catch (IOException ex) {
            ctx.status(HttpStatus.INTERNAL_SERVER_ERROR).json(Map.of(
                    "error", "No se pudo leer el archivo GeoJSON: " + ex.getMessage()
            ));
        }
    }

    private void manejarAlertas(Context ctx) {
        Map<String, Object> respuesta = new LinkedHashMap<>();
        synchronized (sistemaLock) {
            ConfiguracionRiesgo config = sistema.getConfiguracionRiesgo();
            LocalDate fechaEvaluada = sistema.getFechaSeleccionada();

            List<Map<String, Object>> alertasActivas = new ArrayList<>();
            ListaSimple<Alerta> colaOrdenada = sistema.obtenerAlertasPorPrioridadSinHistorial();
            Nodo<Alerta> nodoActiva = colaOrdenada.getCabeza();
            while (nodoActiva != null) {
                alertasActivas.add(mapearAlerta(nodoActiva.getDato(), true));
                nodoActiva = nodoActiva.getSiguiente();
            }

            List<Alerta> todasEvaluaciones = new ArrayList<>();
            ListaSimple<Alerta> valoresEval = sistema.getTablaEvaluacionActualPorDepartamento().obtenerValores();
            Nodo<Alerta> nodoEval = valoresEval.getCabeza();
            while (nodoEval != null) {
                todasEvaluaciones.add(nodoEval.getDato());
                nodoEval = nodoEval.getSiguiente();
            }
            todasEvaluaciones.sort(Comparator.reverseOrder());

            List<Map<String, Object>> evaluacionesDto = new ArrayList<>(todasEvaluaciones.size());
            for (Alerta evaluacion : todasEvaluaciones) {
                boolean esActiva = sistema.obtenerAlertaActivaDepartamento(evaluacion.getDepartamento()) != null;
                evaluacionesDto.add(mapearAlerta(evaluacion, esActiva));
            }

            Map<String, Object> resumen = new LinkedHashMap<>();
            resumen.put("critico", sistema.contarAlertasActivasPorNivel(NivelRiesgo.CRITICO));
            resumen.put("alto", sistema.contarAlertasActivasPorNivel(NivelRiesgo.ALTO));
            resumen.put("medio", sistema.contarAlertasActivasPorNivel(NivelRiesgo.MEDIO));
            resumen.put("totalAlertasActivas", alertasActivas.size());
            resumen.put("totalDepartamentos", evaluacionesDto.size());

            respuesta.put("fechaEvaluada", fechaEvaluada != null ? fechaEvaluada.toString() : null);
            respuesta.put("fuenteDatos", sistema.getFuenteDatosActual().name());
            respuesta.put("fuenteDatosEtiqueta", sistema.getFuenteDatosActual().getEtiqueta());
            respuesta.put("mensajeEstadoDatos", sistema.getUltimoMensajeEstadoDatos());
            respuesta.put("estadoEnfen", config.getEstadoEnfenActual().name());
            respuesta.put("estadoEnfenEtiqueta", config.getEstadoEnfenActual().getEtiqueta());
            respuesta.put("comunicadoEnfen", config.getNumeroComunicadoEnfen());
            respuesta.put("fechaComunicadoEnfen", config.getFechaComunicadoEnfen());
            respuesta.put("nivelMinimoAlerta", config.getNivelMinimoAlerta().name());
            respuesta.put("resumen", resumen);
            respuesta.put("alertasActivas", alertasActivas);
            respuesta.put("evaluaciones", evaluacionesDto);
        }

        ctx.json(respuesta);
    }

    private void manejarPronosticoDepartamento(Context ctx) {
        String nombreParam = ctx.pathParam("departamento");
        Map<String, Object> detalle;
        synchronized (sistemaLock) {
            Zona zona = sistema.obtenerZonaSinHistorial(nombreParam);
            if (zona == null) {
                ctx.status(HttpStatus.NOT_FOUND).json(Map.of(
                        "error", "Departamento no encontrado: " + nombreParam
                ));
                return;
            }
            detalle = construirDetalleDepartamento(zona);
        }

        ctx.json(detalle);
    }

    private void manejarUbicacion(Context ctx) {
        Double lat = parsearCoordenada(ctx.queryParam("lat"), -90.0, 90.0);
        Double lon = parsearCoordenada(ctx.queryParam("lon"), -180.0, 180.0);
        if (lat == null || lon == null) {
            ctx.status(HttpStatus.BAD_REQUEST).json(Map.of(
                    "error", "Parámetros 'lat' y 'lon' requeridos y válidos (lat en [-90, 90], lon en [-180, 180])."
            ));
            return;
        }

        ZonaMasCercana masCercana = buscarZonaMasCercana(lat, lon);
        if (masCercana == null) {
            ctx.status(HttpStatus.NOT_FOUND).json(Map.of(
                    "error", "No hay zonas registradas para determinar la ubicación más cercana."
            ));
            return;
        }

        Map<String, Object> respuesta = new LinkedHashMap<>();
        synchronized (sistemaLock) {
            Zona zonaCsv = masCercana.zona();
            Zona zonaSistema = sistema.obtenerZonaSinHistorial(zonaCsv.getDepartamento());
            Zona zonaEfectiva = (zonaSistema != null) ? zonaSistema : zonaCsv;

            Alerta evalActual = sistema.obtenerEvaluacionActualDepartamento(zonaEfectiva.getDepartamento());
            boolean alertaActiva = sistema.obtenerAlertaActivaDepartamento(zonaEfectiva.getDepartamento()) != null;
            Macrozona macrozona = sistema.getConfiguracionRiesgo()
                    .obtenerMacrozonaDepartamento(zonaEfectiva.getDepartamento());

            int mesReferencia = determinarMesReferencia(evalActual);
            Climatologia climActual = sistema.buscarClimatologia(zonaEfectiva.getDepartamento(), mesReferencia);

            Map<String, Object> consulta = new LinkedHashMap<>();
            consulta.put("lat", lat);
            consulta.put("lon", lon);

            respuesta.put("consulta", consulta);
            respuesta.put("departamento", zonaEfectiva.getDepartamento());
            respuesta.put("capital", zonaEfectiva.getCapital());
            respuesta.put("regionNatural", zonaEfectiva.getRegionNatural());
            respuesta.put("macrozona", macrozona.getEtiqueta());
            respuesta.put("latitud", zonaCsv.getLatitud());
            respuesta.put("longitud", zonaCsv.getLongitud());
            respuesta.put("distanciaKm", redondear2Decimales(masCercana.distanciaKm()));
            respuesta.put("alertaActiva", alertaActiva);
            respuesta.put("alertaActual", evalActual != null ? mapearAlerta(evalActual, alertaActiva) : null);
            respuesta.put("climatologiaMesActual", climActual != null ? mapearClimatologia(climActual) : null);
            respuesta.put("pronosticoDiario", construirSerieDiariaDepartamento(zonaEfectiva.getDepartamento()));
        }

        ctx.json(respuesta);
    }

    private Map<String, Object> construirDetalleDepartamento(Zona zona) {
        Alerta evalActual = sistema.obtenerEvaluacionActualDepartamento(zona.getDepartamento());
        boolean alertaActiva = sistema.obtenerAlertaActivaDepartamento(zona.getDepartamento()) != null;
        Macrozona macrozona = sistema.getConfiguracionRiesgo().obtenerMacrozonaDepartamento(zona.getDepartamento());
        UmbralLluvia umbral = sistema.buscarUmbralLluvia(zona.getDepartamento());

        int mesReferencia = determinarMesReferencia(evalActual);
        Climatologia climMesActual = sistema.buscarClimatologia(zona.getDepartamento(), mesReferencia);

        List<Map<String, Object>> climatologiaMensual = new ArrayList<>(12);
        for (int mes = 1; mes <= 12; mes++) {
            Climatologia clim = sistema.buscarClimatologia(zona.getDepartamento(), mes);
            if (clim != null) {
                climatologiaMensual.add(mapearClimatologia(clim));
            }
        }

        Map<String, Object> respuesta = new LinkedHashMap<>();
        respuesta.put("departamento", zona.getDepartamento());
        respuesta.put("capital", zona.getCapital());
        respuesta.put("latitud", zona.getLatitud());
        respuesta.put("longitud", zona.getLongitud());
        respuesta.put("altitudMsnm", zona.getAltitudMsnm());
        respuesta.put("regionNatural", zona.getRegionNatural());
        respuesta.put("macrozona", macrozona.getEtiqueta());
        respuesta.put("fuenteDatos", sistema.getFuenteDatosActual().name());
        respuesta.put("fechaSeleccionada", sistema.getFechaSeleccionada() != null
                ? sistema.getFechaSeleccionada().toString()
                : null);
        respuesta.put("alertaActiva", alertaActiva);
        respuesta.put("alertaActual", evalActual != null ? mapearAlerta(evalActual, alertaActiva) : null);
        respuesta.put("umbralesLluvia", umbral != null ? mapearUmbral(umbral) : null);
        respuesta.put("climatologiaMesActual", climMesActual != null ? mapearClimatologia(climMesActual) : null);
        respuesta.put("climatologiaMensual", climatologiaMensual);
        respuesta.put("pronosticoDiario", construirSerieDiariaDepartamento(zona.getDepartamento()));
        return respuesta;
    }

    private List<Map<String, Object>> construirSerieDiariaDepartamento(String nombreDepartamento) {
        String clave = SistemaAlertaNino.normalizarTextoClave(nombreDepartamento);
        ListaSimple<ClimaDiario> todosRegistros = sistema.getArbolPronosticosLluvia().recorridoInOrden();
        Map<LocalDate, ClimaDiario> porFecha = new LinkedHashMap<>();
        Nodo<ClimaDiario> nodoReg = todosRegistros.getCabeza();
        while (nodoReg != null) {
            ClimaDiario reg = nodoReg.getDato();
            if (SistemaAlertaNino.normalizarTextoClave(reg.getDepartamento()).equals(clave)) {
                porFecha.put(reg.getFecha(), reg);
            }
            nodoReg = nodoReg.getSiguiente();
        }

        List<Map<String, Object>> serie = new ArrayList<>();
        ListaSimple<Alerta> historial = sistema.evaluarHistorialDepartamento(nombreDepartamento);
        Nodo<Alerta> nodo = historial.getCabeza();
        while (nodo != null) {
            Alerta a = nodo.getDato();
            ClimaDiario crudo = porFecha.get(a.getFecha());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("fecha", a.getFecha().toString());
            item.put("precip24Mm", a.getPrecip24Mm());
            item.put("precip72Mm", a.getPrecip72Mm());
            item.put("tmaxC", a.getTmaxC());
            item.put("tminC", crudo != null ? crudo.getTminC() : null);
            item.put("fuente", crudo != null ? crudo.getFuente() : null);
            item.put("indiceRiesgo", redondear2Decimales(a.getIndiceRiesgo()));
            item.put("nivelRiesgo", a.getNivelRiesgo().name());
            item.put("nivelRiesgoEtiqueta", a.getNivelRiesgo().getEtiqueta());
            item.put("colorSenamhi", a.getNivelRiesgo().getColorSenamhi());
            item.put("categoriaLluvia", a.getCategoriaLluvia().getEtiqueta());
            item.put("recomendacion", a.getRecomendacion());
            serie.add(item);
            nodo = nodo.getSiguiente();
        }
        return serie;
    }

    private Map<String, Object> mapearAlerta(Alerta alerta, boolean alertaActiva) {
        Macrozona macrozona = sistema.getConfiguracionRiesgo()
                .obtenerMacrozonaDepartamento(alerta.getDepartamento());

        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("departamento", alerta.getDepartamento());
        dto.put("regionNatural", alerta.getRegionNatural());
        dto.put("macrozona", macrozona.getEtiqueta());
        dto.put("fecha", alerta.getFecha().toString());
        dto.put("indiceRiesgo", redondear2Decimales(alerta.getIndiceRiesgo()));
        dto.put("nivelRiesgo", alerta.getNivelRiesgo().name());
        dto.put("nivelRiesgoEtiqueta", alerta.getNivelRiesgo().getEtiqueta());
        dto.put("colorSenamhi", alerta.getNivelRiesgo().getColorSenamhi());
        dto.put("nivelCalculadoSistema", alerta.getNivelCalculadoSistema().name());
        dto.put("nivelSinLimitacion", alerta.getNivelSinLimitacion().name());
        dto.put("limitadoPorCategoriaLluvia", alerta.isLimitadoPorCategoriaLluvia());
        dto.put("limitadoPorPisoAbsoluto", alerta.isLimitadoPorPisoAbsoluto());
        dto.put("categoriaLluvia", alerta.getCategoriaLluvia().getEtiqueta());
        dto.put("fraseSenamhiLluvia", alerta.getCategoriaLluvia().getFraseSenamhi());
        dto.put("precip24Mm", alerta.getPrecip24Mm());
        dto.put("precip72Mm", alerta.getPrecip72Mm());
        dto.put("tmaxC", alerta.getTmaxC());
        dto.put("p24Normalizado", redondear2Decimales(alerta.getP24Normalizado()));
        dto.put("p72Normalizado", redondear2Decimales(alerta.getP72Normalizado()));
        dto.put("anomTNormalizado", redondear2Decimales(alerta.getAnomTNormalizado()));
        dto.put("estadoEnfen", alerta.getEstadoEnfen().getEtiqueta());
        dto.put("establecidoPorAvisoSenamhi", alerta.isEstablecidoPorAvisoSenamhi());
        dto.put("mensajeAvisoSenamhi", alerta.getMensajeAvisoSenamhi());
        dto.put("alertaActiva", alertaActiva);
        dto.put("recomendacion", alerta.getRecomendacion());
        return dto;
    }

    private Map<String, Object> mapearClimatologia(Climatologia c) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("departamento", c.getDepartamento());
        dto.put("mes", c.getMes());
        dto.put("precipMediaMm", c.getPrecipMedia());
        dto.put("precipDesvMm", c.getPrecipDesv());
        dto.put("p90Mm", c.getP90());
        dto.put("p95Mm", c.getP95());
        dto.put("tmaxMediaC", c.getTmaxMedia());
        dto.put("tmaxDesvC", c.getTmaxDesv());
        return dto;
    }

    private Map<String, Object> mapearUmbral(UmbralLluvia u) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("departamento", u.getDepartamento());
        dto.put("p50Mm", u.getP50());
        dto.put("p90Mm", u.getP90());
        dto.put("p95Mm", u.getP95());
        dto.put("p99Mm", u.getP99());
        return dto;
    }

    private int determinarMesReferencia(Alerta evalActual) {
        if (evalActual != null && evalActual.getFecha() != null) {
            return evalActual.getFecha().getMonthValue();
        }
        if (sistema.getFechaSeleccionada() != null) {
            return sistema.getFechaSeleccionada().getMonthValue();
        }
        return LocalDate.now().getMonthValue();
    }

    ZonaMasCercana buscarZonaMasCercana(double lat, double lon) {
        Zona mejorZona = null;
        double menorDistancia = Double.POSITIVE_INFINITY;
        for (Zona z : zonasUbicacion) {
            double distancia = calcularDistanciaHaversineKm(lat, lon, z.getLatitud(), z.getLongitud());
            if (distancia < menorDistancia) {
                menorDistancia = distancia;
                mejorZona = z;
            }
        }
        return (mejorZona != null) ? new ZonaMasCercana(mejorZona, menorDistancia) : null;
    }

    /**
     * Calcula la distancia ortodrómica en kilómetros entre dos coordenadas geográficas
     * usando la fórmula de Haversine.
     */
    public static double calcularDistanciaHaversineKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double radLat1 = Math.toRadians(lat1);
        double radLat2 = Math.toRadians(lat2);

        double a = Math.sin(dLat / 2.0) * Math.sin(dLat / 2.0)
                + Math.cos(radLat1) * Math.cos(radLat2)
                * Math.sin(dLon / 2.0) * Math.sin(dLon / 2.0);
        double c = 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(1.0 - a));
        return RADIO_TIERRA_KM * c;
    }

    private static Double parsearCoordenada(String valor, double min, double max) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        try {
            double num = Double.parseDouble(valor.trim());
            if (!Double.isFinite(num) || num < min || num > max) {
                return null;
            }
            return num;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static double redondear2Decimales(double valor) {
        return Math.round(valor * 100.0) / 100.0;
    }

    private static List<Zona> cargarZonasEstandar() {
        Path rutaEstandar = Path.of(GeneradorDatosEjemplo.RUTA_ZONAS_ESTANDAR);
        if (Files.exists(rutaEstandar)) {
            return new LectorCSV().leerZonas(GeneradorDatosEjemplo.RUTA_ZONAS_ESTANDAR);
        }
        return List.of();
    }

    private static List<Zona> extraerZonasDesdeSistema(SistemaAlertaNino sistema) {
        List<Zona> lista = new ArrayList<>();
        ListaSimple<Zona> valores = sistema.getTablaZonasPorNombre().obtenerValores();
        Nodo<Zona> actual = valores.getCabeza();
        while (actual != null) {
            lista.add(actual.getDato());
            actual = actual.getSiguiente();
        }
        return lista;
    }

    record ZonaMasCercana(Zona zona, double distanciaKm) {
    }
}
