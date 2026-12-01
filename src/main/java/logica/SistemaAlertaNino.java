package logica;

import datos.CargadorConfiguracion;
import datos.ClienteHttp;
import datos.ClienteHttpJava;
import datos.DescargadorDatos;
import datos.GeneradorDatosEjemplo;
import datos.LectorCSV;
import datos.LectorGeoJson;
import estructuras.ArbolBST;
import estructuras.ArbolGeneral;
import estructuras.ColaPrioridad;
import estructuras.ListaSimple;
import estructuras.Nodo;
import estructuras.Pila;
import estructuras.TablaHash;
import modelo.Alerta;
import modelo.AvisoSenamhi;
import modelo.ClimaDiario;
import modelo.Climatologia;
import modelo.ConfiguracionRiesgo;
import modelo.ConsultaHistorial;
import modelo.DepartamentoMapa;
import modelo.EstadoEnfen;
import modelo.FuenteDatos;
import modelo.Macrozona;
import modelo.NivelRiesgo;
import modelo.UmbralLluvia;
import modelo.Zona;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Servicio central de lógica del "Sistema de Alerta y Prevención ante El Niño".
 * Integra todas las estructuras de datos propias implementadas en el paquete {@code estructuras}:
 *
 * 1. {@link TablaHash}: Búsqueda en O(1) promedio de departamentos (Zona) por nombre normalizado,
 *    climatología por clave "DEPARTAMENTO#MES", umbrales anuales de lluvia (P50, P90, P95, P99)
 *    por departamento, series de registros diarios por departamento, polígonos GeoJSON por
 *    departamento y control de alertas activas vigentes sin duplicados.
 * 2. {@link ColaPrioridad} (Montículo Binario Max-Heap): Gestión de alertas hidrometeorológicas
 *    activas (solo niveles >= {@code nivel_minimo_alerta}, por defecto MEDIO, ALTO y CRÍTICO;
 *    los departamentos en BAJO no entran a la ColaPrioridad).
 * 3. {@link ArbolBST}: Indexación de todos los registros/pronósticos de {@link ClimaDiario}
 *    ordenados por milímetros de lluvia (precip_mm) para consultas de rango ("días con más de X mm").
 * 4. {@link Pila}: Historial cronológico inverso (LIFO) de consultas del usuario con operación
 *    de deshacer (undo) en O(1).
 * 5. {@link ArbolGeneral}: Jerarquía territorial nacional (Perú -> Región Natural -> Departamento -> Capital).
 */
public class SistemaAlertaNino {

    static {
        try {
            System.setOut(new PrintStream(System.out, true, StandardCharsets.UTF_8));
            System.setErr(new PrintStream(System.err, true, StandardCharsets.UTF_8));
        } catch (Exception ignored) {
        }
    }

    private static final DateTimeFormatter FORMATO_ACTUALIZACION =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final TablaHash<String, Zona> tablaZonasPorNombre;
    private final TablaHash<String, Climatologia> tablaClimatologia;
    private final TablaHash<String, UmbralLluvia> tablaUmbralesLluviaPorDepartamento;
    private final TablaHash<String, ListaSimple<ClimaDiario>> tablaClimaPorDepartamento;
    private final TablaHash<String, Alerta> tablaAlertasActivasPorDepartamento;
    private final TablaHash<String, Alerta> tablaEvaluacionActualPorDepartamento;
    private final TablaHash<String, DepartamentoMapa> tablaPoligonosPorDepartamento;
    private final ArbolBST<ClimaDiario> arbolPronosticosLluvia;
    private final ColaPrioridad<Alerta> colaAlertasPrioritarias;
    private final Pila<ConsultaHistorial> pilaHistorialConsultas;
    private final ArbolGeneral<String> arbolJerarquiaTerritorial;

    private final String rutaArchivoConfig;
    private final CargadorConfiguracion cargadorConfiguracion;
    private final ConfiguracionRiesgo configuracionRiesgo;
    private final CalculadorRiesgo calculadorRiesgo;

    private FuenteDatos fuenteDatosActual;
    private String ultimoMensajeEstadoDatos;
    private LocalDate fechaSeleccionada;
    private Supplier<LocalDate> proveedorFechaHoy;
    private String ultimoAvisoFechaFueraDeRango = "";
    private int totalRegistrosClima;

    private String carpetaCacheHistorial = DescargadorDatos.CARPETA_CACHE_HISTORIAL;
    private DescargadorDatos.ResultadoDescargaClimatologia ultimoResultadoClimatologia;

    /**
     * Inicializa el sistema con la configuración de riesgo por defecto y carga inicialmente los datos de ejemplo.
     */
    public SistemaAlertaNino() {
        this(LocalDate::now);
    }

    /**
     * Inicializa el sistema con la configuración y datos de ejemplo por defecto, inyectando un reloj para "hoy".
     */
    public SistemaAlertaNino(Supplier<LocalDate> proveedorFechaHoy) {
        this(
                CargadorConfiguracion.RUTA_CONFIG_DEFECTO,
                GeneradorDatosEjemplo.RUTA_ZONAS_EJEMPLO,
                GeneradorDatosEjemplo.RUTA_CLIMATOLOGIA_EJEMPLO,
                GeneradorDatosEjemplo.RUTA_CLIMA_DIARIO_EJEMPLO,
                proveedorFechaHoy
        );
    }

    /**
     * Constructor parametrizable con las rutas de configuración y de los archivos CSV.
     */
    public SistemaAlertaNino(String rutaConfig, String rutaZonas, String rutaClimatologia, String rutaClimaDiario) {
        this(rutaConfig, rutaZonas, rutaClimatologia, rutaClimaDiario, LocalDate::now);
    }

    /**
     * Constructor parametrizable con las rutas de configuración, archivos CSV y reloj inyectable para "hoy".
     */
    public SistemaAlertaNino(String rutaConfig,
                             String rutaZonas,
                             String rutaClimatologia,
                             String rutaClimaDiario,
                             Supplier<LocalDate> proveedorFechaHoy) {
        this.tablaZonasPorNombre = new TablaHash<>(53);
        this.tablaClimatologia = new TablaHash<>(607);
        this.tablaUmbralesLluviaPorDepartamento = new TablaHash<>(53);
        this.tablaClimaPorDepartamento = new TablaHash<>(53);
        this.tablaAlertasActivasPorDepartamento = new TablaHash<>(53);
        this.tablaEvaluacionActualPorDepartamento = new TablaHash<>(53);
        this.tablaPoligonosPorDepartamento = new TablaHash<>(53);
        this.arbolPronosticosLluvia = new ArbolBST<>();
        this.colaAlertasPrioritarias = new ColaPrioridad<>();
        this.pilaHistorialConsultas = new Pila<>();
        this.arbolJerarquiaTerritorial = new ArbolGeneral<>("PERÚ (SINAGERD - Monitoreo Nacional El Niño)");
        this.proveedorFechaHoy = (proveedorFechaHoy != null) ? proveedorFechaHoy : LocalDate::now;

        new GeneradorDatosEjemplo().asegurarDatosEjemplo();

        this.rutaArchivoConfig = rutaConfig;
        this.cargadorConfiguracion = new CargadorConfiguracion();
        this.configuracionRiesgo = cargadorConfiguracion.cargar(rutaConfig);
        this.calculadorRiesgo = new CalculadorRiesgo(this.configuracionRiesgo);

        this.fuenteDatosActual = FuenteDatos.EJEMPLO;
        this.ultimoMensajeEstadoDatos = "Mostrando DATOS DE EJEMPLO, no reales.";

        cargarDatosDesdeCSV(rutaZonas, rutaClimatologia, rutaClimaDiario);
    }

    /**
     * Carga los archivos CSV usando {@link LectorCSV}, valida contra el GeoJSON
     * y puebla todas las estructuras propias (limpiando primero cualquier dato anterior para
     * no mezclar jamás datos de ejemplo con datos reales).
     */
    public final void cargarDatosDesdeCSV(String rutaZonas, String rutaClimatologia, String rutaClimaDiario) {
        LectorCSV lector = new LectorCSV();

        tablaZonasPorNombre.limpiar();
        tablaClimatologia.limpiar();
        tablaUmbralesLluviaPorDepartamento.limpiar();
        tablaClimaPorDepartamento.limpiar();
        tablaAlertasActivasPorDepartamento.limpiar();
        tablaEvaluacionActualPorDepartamento.limpiar();
        arbolPronosticosLluvia.limpiar();
        colaAlertasPrioritarias.limpiar();

        // 1. Cargar Zonas en TablaHash y construir ArbolGeneral territorial
        ArrayList<Zona> zonas = lector.leerZonas(rutaZonas);
        arbolJerarquiaTerritorial.establecerRaiz("PERÚ (25 Departamentos / Regiones)");
        arbolJerarquiaTerritorial.insertarHijo("PERÚ (25 Departamentos / Regiones)", "Región Costa");
        arbolJerarquiaTerritorial.insertarHijo("PERÚ (25 Departamentos / Regiones)", "Región Sierra");
        arbolJerarquiaTerritorial.insertarHijo("PERÚ (25 Departamentos / Regiones)", "Región Selva");

        for (Zona z : zonas) {
            String claveDep = normalizarTextoClave(z.getDepartamento());
            tablaZonasPorNombre.insertar(claveDep, z);
            tablaClimaPorDepartamento.insertar(claveDep, new ListaSimple<>());

            String nodoRegion = "Región " + z.getRegionNatural();
            String etiquetaDep = z.getDepartamento() + " (Cap: " + z.getCapital() + ")";
            if (!arbolJerarquiaTerritorial.contiene(nodoRegion)) {
                arbolJerarquiaTerritorial.insertarHijo("PERÚ (25 Departamentos / Regiones)", nodoRegion);
            }
            arbolJerarquiaTerritorial.insertarHijo(nodoRegion, etiquetaDep);
        }

        // 2. Cargar Polígonos GeoJSON y verificar coincidencias con los departamentos del CSV
        if (tablaPoligonosPorDepartamento.estaVacia()) {
            try {
                LectorGeoJson lectorGeo = new LectorGeoJson();
                ArrayList<DepartamentoMapa> poligonos = lectorGeo.leerDepartamentosGeoJson(LectorGeoJson.RUTA_GEOJSON_PERU);
                for (DepartamentoMapa pol : poligonos) {
                    tablaPoligonosPorDepartamento.insertar(normalizarTextoClave(pol.getNombreGeoJson()), pol);
                }
                lectorGeo.verificarCoincidenciasConCSV(zonas, poligonos);
            } catch (Exception ex) {
                System.out.println("[ADVERTENCIA GeoJSON] No se pudo cargar el GeoJSON: " + ex.getMessage());
            }
        }

        // 3. Cargar Climatología mensual en TablaHash
        ArrayList<Climatologia> climatologias = lector.leerClimatologia(rutaClimatologia);
        for (Climatologia c : climatologias) {
            String claveClim = generarClaveClimatologia(c.getDepartamento(), c.getMes());
            tablaClimatologia.insertar(claveClim, c);
        }

        // 4. Cargar Umbrales anuales de lluvia (P50, P90, P95, P99) en TablaHash sin volver a descargar
        cargarUmbralesLluviaCorrespondientes(rutaClimatologia, zonas, climatologias);

        // 5. Cargar Clima Diario en ArbolBST (por precip_mm) y en TablaHash por departamento
        ArrayList<ClimaDiario> registros = lector.leerClimaDiario(rutaClimaDiario);
        this.totalRegistrosClima = registros.size();
        for (ClimaDiario reg : registros) {
            arbolPronosticosLluvia.insertar(reg);
            String claveDep = normalizarTextoClave(reg.getDepartamento());
            ListaSimple<ClimaDiario> listaDep = tablaClimaPorDepartamento.obtener(claveDep);
            if (listaDep == null) {
                listaDep = new ListaSimple<>();
                tablaClimaPorDepartamento.insertar(claveDep, listaDep);
            }
            listaDep.agregarAlFinal(reg);
        }

        // 6. Seleccionar por defecto la fecha de hoy (usando el reloj inyectable) o la fecha más cercana disponible
        LocalDate hoy = obtenerFechaHoy();
        this.fechaSeleccionada = determinarFechaInicialPorDefecto(hoy);
        ListaSimple<LocalDate> disponibles = obtenerFechasDisponibles();
        if (!disponibles.estaVacia() && !disponibles.contiene(hoy)) {
            this.ultimoAvisoFechaFueraDeRango =
                    "No hay datos para esa fecha; se muestra el día más cercano: " + this.fechaSeleccionada;
        } else {
            this.ultimoAvisoFechaFueraDeRango = "";
        }

        // 7. Evaluar el Índice de Riesgo y poblar la ColaPrioridad solo con alertas >= nivel_minimo_alerta
        recalcularColaAlertas();
    }

    /**
     * Carga en {@code tablaUmbralesLluviaPorDepartamento} los percentiles anuales P50, P90, P95 y P99
     * de lluvia diaria correspondientes al modo activo (Ejemplo o Reales), generándolos desde
     * {@code datos/cache_historial} sin volver a descargar cuando se trate de datos reales.
     */
    private void cargarUmbralesLluviaCorrespondientes(String rutaClimatologia,
                                                      ArrayList<Zona> zonas,
                                                      ArrayList<Climatologia> climatologias) {
        LectorCSV lector = new LectorCSV();
        boolean esClimatologiaEjemplo = rutaClimatologia != null
                && rutaClimatologia.toUpperCase().contains("EJEMPLO");

        String rutaUmbrales = esClimatologiaEjemplo
                ? GeneradorDatosEjemplo.RUTA_UMBRALES_LLUVIA_EJEMPLO
                : GeneradorDatosEjemplo.RUTA_UMBRALES_LLUVIA_ESTANDAR;

        // Si estamos en datos reales y aún no existe datos/umbrales_lluvia.csv real, generarlo desde cache_historial sin descargar
        if (!esClimatologiaEjemplo && !esArchivoCsvRealValido(rutaUmbrales)) {
            try {
                DescargadorDatos desc = new DescargadorDatos(new ClienteHttpJava(), configuracionRiesgo);
                desc.setCarpetaCacheHistorial(carpetaCacheHistorial);
                desc.generarUmbralesDesdeCacheHistorial(zonas, rutaUmbrales);
            } catch (Exception ignored) {
            }
        }

        if (Files.exists(Path.of(rutaUmbrales))) {
            try {
                ArrayList<UmbralLluvia> umbrales = lector.leerUmbralesLluvia(rutaUmbrales);
                for (UmbralLluvia u : umbrales) {
                    tablaUmbralesLluviaPorDepartamento.insertar(normalizarTextoClave(u.getDepartamento()), u);
                }
            } catch (Exception ignored) {
            }
        }

        // Respaldo: para cualquier departamento que no estuviera en el archivo de umbrales, derivar de su climatología cargada
        DescargadorDatos auxiliar = new DescargadorDatos(new ClienteHttpJava(), configuracionRiesgo);
        for (Zona z : zonas) {
            String claveDep = normalizarTextoClave(z.getDepartamento());
            if (!tablaUmbralesLluviaPorDepartamento.contieneClave(claveDep)) {
                ArrayList<Climatologia> filasDepto = new ArrayList<>(12);
                for (Climatologia c : climatologias) {
                    if (normalizarTextoClave(c.getDepartamento()).equals(claveDep)) {
                        filasDepto.add(c);
                    }
                }
                UmbralLluvia derivado = auxiliar.derivarUmbralAnualDesdeClimatologiaCache(z.getDepartamento(), filasDepto);
                tablaUmbralesLluviaPorDepartamento.insertar(claveDep, derivado);
            }
        }
    }

    /**
     * Obtiene la fecha de "hoy" a partir del reloj inyectable ({@code Supplier<LocalDate>}).
     */
    public LocalDate obtenerFechaHoy() {
        return (proveedorFechaHoy != null && proveedorFechaHoy.get() != null)
                ? proveedorFechaHoy.get()
                : LocalDate.now();
    }

    /**
     * Configura el reloj inyectable para obtener la fecha de "hoy".
     */
    public void setProveedorFechaHoy(Supplier<LocalDate> proveedorFechaHoy) {
        if (proveedorFechaHoy != null) {
            this.proveedorFechaHoy = proveedorFechaHoy;
        }
    }

    public Supplier<LocalDate> getProveedorFechaHoy() {
        return proveedorFechaHoy;
    }

    /**
     * Determina la fecha inicial por defecto usando el reloj inyectable configurado en el sistema.
     */
    public LocalDate determinarFechaInicialPorDefecto() {
        return determinarFechaInicialPorDefecto(obtenerFechaHoy());
    }

    /**
     * Determina la fecha inicial a mostrar al cargar un conjunto de datos:
     * si la fecha de hoy ({@code fechaHoy}) existe en los datos cargados, abre en la fecha de hoy;
     * de lo contrario, selecciona la fecha disponible más cercana a hoy.
     */
    public LocalDate determinarFechaInicialPorDefecto(LocalDate fechaHoy) {
        ListaSimple<LocalDate> disponibles = obtenerFechasDisponibles();
        if (disponibles.estaVacia()) {
            return fechaHoy;
        }
        Nodo<LocalDate> actual = disponibles.getCabeza();
        LocalDate mejorCandidata = actual.getDato();
        long menorDiferenciaDias = Math.abs(actual.getDato().toEpochDay() - fechaHoy.toEpochDay());

        while (actual != null) {
            LocalDate f = actual.getDato();
            if (f.equals(fechaHoy)) {
                return fechaHoy;
            }
            long diff = Math.abs(f.toEpochDay() - fechaHoy.toEpochDay());
            if (diff < menorDiferenciaDias) {
                menorDiferenciaDias = diff;
                mejorCandidata = f;
            }
            actual = actual.getSiguiente();
        }
        return mejorCandidata;
    }

    /**
     * Verifica si existen en disco los archivos CSV de datos reales ({@code datos/clima_diario.csv}
     * y {@code datos/climatologia.csv}) con datos reales de Open-Meteo (no marcados como ejemplo).
     */
    public boolean existenCsvRealesGuardados() {
        return esArchivoCsvRealValido(GeneradorDatosEjemplo.RUTA_CLIMA_DIARIO_ESTANDAR)
                && esArchivoCsvRealValido(GeneradorDatosEjemplo.RUTA_CLIMATOLOGIA_ESTANDAR);
    }

    /**
     * Verifica si existe al menos climatología real (completa o parcial) guardada en disco.
     */
    public boolean existeClimatologiaRealGuardada() {
        return esArchivoCsvRealValido(GeneradorDatosEjemplo.RUTA_CLIMATOLOGIA_ESTANDAR);
    }

    private boolean esArchivoCsvRealValido(String ruta) {
        try {
            Path p = Path.of(ruta);
            if (!Files.exists(p) || Files.size(p) < 60) {
                return false;
            }
            String primeraLinea = Files.readAllLines(p, StandardCharsets.UTF_8).get(0);
            return !primeraLinea.toUpperCase().contains("DATOS DE EJEMPLO");
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Cambia la fuente activa de datos entre {@link FuenteDatos#EJEMPLO} y {@link FuenteDatos#REALES}.
     */
    public FuenteDatos cambiarFuenteDatos(FuenteDatos fuenteSolicitada) {
        if (fuenteSolicitada == FuenteDatos.REALES) {
            if (existenCsvRealesGuardados()) {
                cargarDatosDesdeCSV(
                        GeneradorDatosEjemplo.RUTA_ZONAS_ESTANDAR,
                        GeneradorDatosEjemplo.RUTA_CLIMATOLOGIA_ESTANDAR,
                        GeneradorDatosEjemplo.RUTA_CLIMA_DIARIO_ESTANDAR
                );
                this.fuenteDatosActual = FuenteDatos.REALES;
                if (tieneClimatologiaIncompleta()) {
                    this.ultimoMensajeEstadoDatos = ultimoResultadoClimatologia.getMensajeResumenUsuario();
                } else {
                    this.ultimoMensajeEstadoDatos = "Datos reales cargados desde disco (Open-Meteo). Última actualización: "
                            + configuracionRiesgo.getUltimaActualizacionReales();
                }
                registrarEnHistorial("Cambio Fuente de Datos", "REALES (Open-Meteo)",
                        totalRegistrosClima + " registros reales cargados");
            } else if (existeClimatologiaRealGuardada()) {
                cargarClimatologiaRealEnMemoria(GeneradorDatosEjemplo.RUTA_CLIMATOLOGIA_ESTANDAR);
                this.fuenteDatosActual = FuenteDatos.REALES;
                if (tieneClimatologiaIncompleta()) {
                    this.ultimoMensajeEstadoDatos = ultimoResultadoClimatologia.getMensajeResumenUsuario();
                } else {
                    this.ultimoMensajeEstadoDatos = "Climatología real cargada desde disco. Use 'Actualizar pronóstico' para descargar los 16 días.";
                }
            } else {
                cargarDatosDesdeCSV(
                        GeneradorDatosEjemplo.RUTA_ZONAS_EJEMPLO,
                        GeneradorDatosEjemplo.RUTA_CLIMATOLOGIA_EJEMPLO,
                        GeneradorDatosEjemplo.RUTA_CLIMA_DIARIO_EJEMPLO
                );
                this.fuenteDatosActual = FuenteDatos.EJEMPLO;
                this.ultimoMensajeEstadoDatos = "No existen archivos CSV reales guardados en /datos. "
                        + "Se mantienen los DATOS DE EJEMPLO (no reales). Use 'Actualizar pronóstico' o 'Recalcular climatología'.";
                registrarEnHistorial("Fallback Fuente de Datos", "Sin CSV reales -> EJEMPLO",
                        "Se mantienen datos de ejemplo sin mezclar");
            }
        } else {
            cargarDatosDesdeCSV(
                    GeneradorDatosEjemplo.RUTA_ZONAS_EJEMPLO,
                    GeneradorDatosEjemplo.RUTA_CLIMATOLOGIA_EJEMPLO,
                    GeneradorDatosEjemplo.RUTA_CLIMA_DIARIO_EJEMPLO
            );
            this.fuenteDatosActual = FuenteDatos.EJEMPLO;
            this.ultimoMensajeEstadoDatos = "Mostrando DATOS DE EJEMPLO, no reales.";
            registrarEnHistorial("Cambio Fuente de Datos", "EJEMPLO (No reales)",
                    totalRegistrosClima + " registros de ejemplo cargados");
        }
        return this.fuenteDatosActual;
    }

    /**
     * Descarga el pronóstico real de 16 días (+ 7 días pasados) desde Open-Meteo para los 25
     * departamentos utilizando las pausas oficiales (2 s entre peticiones normales, 60 s ante 429, 4 reintentos).
     */
    public boolean actualizarPronosticoDesdeOpenMeteo(ClienteHttp clienteHttp,
                                                      DescargadorDatos.ListenerProgreso listenerProgreso,
                                                      BooleanSupplier cancelado) {
        return actualizarPronosticoDesdeOpenMeteo(clienteHttp, listenerProgreso, cancelado, 2000L, 60000L, 4);
    }

    /**
     * Sobrecarga con tiempo de pausa configurable (permite pausa de 0 ms en pruebas unitarias JUnit).
     */
    public boolean actualizarPronosticoDesdeOpenMeteo(ClienteHttp clienteHttp,
                                                      DescargadorDatos.ListenerProgreso listenerProgreso,
                                                      BooleanSupplier cancelado,
                                                      long pausaMs) {
        return actualizarPronosticoDesdeOpenMeteo(
                clienteHttp, listenerProgreso, cancelado,
                pausaMs, Math.min(pausaMs, 500L), 4
        );
    }

    public boolean actualizarPronosticoDesdeOpenMeteo(ClienteHttp clienteHttp,
                                                      DescargadorDatos.ListenerProgreso listenerProgreso,
                                                      BooleanSupplier cancelado,
                                                      long pausaNormalesMs,
                                                      long esperaBaseReintentoMs,
                                                      int maxReintentos) {
        LectorCSV lector = new LectorCSV();
        ArrayList<Zona> zonas = lector.leerZonas(GeneradorDatosEjemplo.RUTA_ZONAS_ESTANDAR);
        DescargadorDatos descargador = new DescargadorDatos(
                clienteHttp != null ? clienteHttp : new ClienteHttpJava(),
                configuracionRiesgo
        );
        descargador.setCarpetaCacheHistorial(carpetaCacheHistorial);
        descargador.configurarTiemposEspera(pausaNormalesMs, esperaBaseReintentoMs, maxReintentos);

        try {
            ArrayList<ClimaDiario> pronosticos = descargador.descargarPronosticoNacional(
                    zonas,
                    GeneradorDatosEjemplo.RUTA_CLIMA_DIARIO_ESTANDAR,
                    listenerProgreso,
                    cancelado
            );

            // Si aún no existe un climatologia.csv real en disco, calculamos una climatología base a partir de la serie descargada
            if (!esArchivoCsvRealValido(GeneradorDatosEjemplo.RUTA_CLIMATOLOGIA_ESTANDAR)) {
                ArrayList<Climatologia> climBase = new ArrayList<>();
                ArrayList<UmbralLluvia> umbralesBase = new ArrayList<>();
                for (Zona z : zonas) {
                    ArrayList<ClimaDiario> deDepto = new ArrayList<>();
                    for (ClimaDiario c : pronosticos) {
                        if (normalizarTextoClave(c.getDepartamento()).equals(normalizarTextoClave(z.getDepartamento()))) {
                            deDepto.add(c);
                        }
                    }
                    climBase.addAll(descargador.calcularClimatologiaDepartamento(z.getDepartamento(), deDepto));
                    umbralesBase.add(descargador.calcularUmbralLluviaDepartamento(z.getDepartamento(), deDepto));
                }
                descargador.guardarClimatologiaCsv(GeneradorDatosEjemplo.RUTA_CLIMATOLOGIA_ESTANDAR, climBase);
                if (!esArchivoCsvRealValido(GeneradorDatosEjemplo.RUTA_UMBRALES_LLUVIA_ESTANDAR)) {
                    descargador.guardarUmbralesLluviaCsv(GeneradorDatosEjemplo.RUTA_UMBRALES_LLUVIA_ESTANDAR, umbralesBase);
                }
            }

            String marcaTiempo = LocalDateTime.now().format(FORMATO_ACTUALIZACION);
            configuracionRiesgo.setUltimaActualizacionReales(marcaTiempo);
            cargadorConfiguracion.guardar(rutaArchivoConfig, configuracionRiesgo);

            cargarDatosDesdeCSV(
                    GeneradorDatosEjemplo.RUTA_ZONAS_ESTANDAR,
                    GeneradorDatosEjemplo.RUTA_CLIMATOLOGIA_ESTANDAR,
                    GeneradorDatosEjemplo.RUTA_CLIMA_DIARIO_ESTANDAR
            );
            this.fuenteDatosActual = FuenteDatos.REALES;
            this.ultimoMensajeEstadoDatos = "Pronóstico real descargado exitosamente de Open-Meteo ("
                    + marcaTiempo + ").";
            registrarEnHistorial("Actualización Open-Meteo", "Pronóstico 25 deptos",
                    pronosticos.size() + " registros reales descargados");
            return true;

        } catch (IOException ex) {
            String motivoReal = DescargadorDatos.formatearMotivoParaUsuario(ex);
            aplicarFallbackPorErrorDeRed("Error al descargar pronóstico de Open-Meteo (" + motivoReal + ")");
            return false;
        } catch (Exception ex) {
            aplicarFallbackPorErrorDeRed("Error al descargar pronóstico de Open-Meteo (" + ex.getMessage() + ")");
            return false;
        }
    }

    /**
     * Descarga el historial 1995-2025 desde Open-Meteo por tramos de 5 años con las pausas oficiales:
     * - 2 segundos entre tramos normales.
     * - 5 segundos entre departamentos.
     * - 60 segundos de espera base ante HTTP 429 (o Retry-After) con hasta 4 reintentos con espera creciente.
     * - Guardado inmediato por departamento en {@code datos/cache_historial} y reanudación automática.
     */
    public boolean recalcularClimatologiaDesdeOpenMeteo(ClienteHttp clienteHttp,
                                                        DescargadorDatos.ListenerProgreso listenerProgreso,
                                                        BooleanSupplier cancelado) {
        return recalcularClimatologiaDesdeOpenMeteo(
                clienteHttp, listenerProgreso, cancelado,
                2000L, 5000L, 60000L, 4
        );
    }

    /**
     * Sobrecarga con pausa uniforme configurable (para pruebas JUnit rápidas sin esperas).
     */
    public boolean recalcularClimatologiaDesdeOpenMeteo(ClienteHttp clienteHttp,
                                                        DescargadorDatos.ListenerProgreso listenerProgreso,
                                                        BooleanSupplier cancelado,
                                                        long pausaMs) {
        return recalcularClimatologiaDesdeOpenMeteo(
                clienteHttp, listenerProgreso, cancelado,
                pausaMs, pausaMs, Math.min(pausaMs, 500L), 4
        );
    }

    /**
     * Ejecuta la descarga y cálculo de climatología histórica con reanudación por departamento,
     * manejo de límite HTTP 429 y soporte de datos reales parciales sin volver a modo Ejemplo.
     */
    public boolean recalcularClimatologiaDesdeOpenMeteo(ClienteHttp clienteHttp,
                                                        DescargadorDatos.ListenerProgreso listenerProgreso,
                                                        BooleanSupplier cancelado,
                                                        long pausaTramosMs,
                                                        long pausaDepartamentosMs,
                                                        long esperaBase429Ms,
                                                        int maxReintentos) {
        LectorCSV lector = new LectorCSV();
        ArrayList<Zona> zonas = lector.leerZonas(GeneradorDatosEjemplo.RUTA_ZONAS_ESTANDAR);
        DescargadorDatos descargador = new DescargadorDatos(
                clienteHttp != null ? clienteHttp : new ClienteHttpJava(),
                configuracionRiesgo
        );
        descargador.setCarpetaCacheHistorial(carpetaCacheHistorial);
        descargador.configurarTiemposHistorial(pausaTramosMs, pausaDepartamentosMs, esperaBase429Ms, maxReintentos);

        try {
            DescargadorDatos.ResultadoDescargaClimatologia resultado =
                    descargador.descargarYCalcularClimatologiaConReanudacion(
                            zonas,
                            GeneradorDatosEjemplo.RUTA_CLIMATOLOGIA_ESTANDAR,
                            listenerProgreso,
                            cancelado
                    );
            this.ultimoResultadoClimatologia = resultado;

            if (!resultado.getDepartamentosCompletados().isEmpty()) {
                String marcaTiempo = LocalDateTime.now().format(FORMATO_ACTUALIZACION);
                configuracionRiesgo.setUltimaActualizacionReales(marcaTiempo);
                cargadorConfiguracion.guardar(rutaArchivoConfig, configuracionRiesgo);

                if (esArchivoCsvRealValido(GeneradorDatosEjemplo.RUTA_CLIMA_DIARIO_ESTANDAR)) {
                    cargarDatosDesdeCSV(
                            GeneradorDatosEjemplo.RUTA_ZONAS_ESTANDAR,
                            GeneradorDatosEjemplo.RUTA_CLIMATOLOGIA_ESTANDAR,
                            GeneradorDatosEjemplo.RUTA_CLIMA_DIARIO_ESTANDAR
                    );
                } else {
                    cargarClimatologiaRealEnMemoria(GeneradorDatosEjemplo.RUTA_CLIMATOLOGIA_ESTANDAR);
                }
                this.fuenteDatosActual = FuenteDatos.REALES;
                this.ultimoMensajeEstadoDatos = resultado.getMensajeResumenUsuario();

                registrarEnHistorial(
                        resultado.estaCompleta() ? "Recálculo Climatología ERA5" : "Climatología Parcial Guardada",
                        resultado.getDepartamentosCompletados().size() + " de " + zonas.size() + " completados",
                        resultado.getMensajeResumenUsuario()
                );
                return resultado.estaCompleta();
            } else {
                if (resultado.isDetenidoPorLimite429()) {
                    this.ultimoMensajeEstadoDatos = resultado.getMensajeResumenUsuario();
                    return false;
                }
                aplicarFallbackPorErrorDeRed(resultado.getMensajeResumenUsuario());
                return false;
            }

        } catch (Exception ex) {
            aplicarFallbackPorErrorDeRed("Error al recalcular climatología desde Open-Meteo (" + ex.getMessage() + ")");
            return false;
        }
    }

    private void cargarClimatologiaRealEnMemoria(String rutaClimatologia) {
        LectorCSV lector = new LectorCSV();
        ArrayList<Zona> zonas = lector.leerZonas(GeneradorDatosEjemplo.RUTA_ZONAS_ESTANDAR);
        ArrayList<Climatologia> climatologias = lector.leerClimatologia(rutaClimatologia);
        for (Climatologia c : climatologias) {
            String claveClim = generarClaveClimatologia(c.getDepartamento(), c.getMes());
            tablaClimatologia.insertar(claveClim, c);
        }
        cargarUmbralesLluviaCorrespondientes(rutaClimatologia, zonas, climatologias);
        recalcularColaAlertas();
    }

    /**
     * Aplica la regla de contingencia cuando ocurre un error en Open-Meteo:
     * 1) Si ya existen CSV reales (o climatología real parcial) guardados en disco, mantiene REALES y avisa el motivo real.
     * 2) Solo si no existe ningún dato real guardado en disco, vuelve a los CSV de ejemplo indicando el motivo real.
     */
    private void aplicarFallbackPorErrorDeRed(String detalleError) {
        if (existenCsvRealesGuardados()) {
            cargarDatosDesdeCSV(
                    GeneradorDatosEjemplo.RUTA_ZONAS_ESTANDAR,
                    GeneradorDatosEjemplo.RUTA_CLIMATOLOGIA_ESTANDAR,
                    GeneradorDatosEjemplo.RUTA_CLIMA_DIARIO_ESTANDAR
            );
            this.fuenteDatosActual = FuenteDatos.REALES;
            this.ultimoMensajeEstadoDatos = detalleError
                    + ". Se mantienen los archivos CSV REALES ya guardados en disco (Última actualización: "
                    + configuracionRiesgo.getUltimaActualizacionReales() + ").";
            registrarEnHistorial("Fallback Datos Reales", "CSV Reales en Caché",
                    "Se mantienen datos reales guardados previamente");
        } else if (existeClimatologiaRealGuardada()) {
            cargarClimatologiaRealEnMemoria(GeneradorDatosEjemplo.RUTA_CLIMATOLOGIA_ESTANDAR);
            this.fuenteDatosActual = FuenteDatos.REALES;
            this.ultimoMensajeEstadoDatos = detalleError
                    + ". Se conserva la climatología real parcial guardada en disco.";
            registrarEnHistorial("Climatología Parcial Conservada", "Datos Reales Parciales",
                    "No se cambia a modo Ejemplo mientras existan datos reales parciales");
        } else {
            cargarDatosDesdeCSV(
                    GeneradorDatosEjemplo.RUTA_ZONAS_EJEMPLO,
                    GeneradorDatosEjemplo.RUTA_CLIMATOLOGIA_EJEMPLO,
                    GeneradorDatosEjemplo.RUTA_CLIMA_DIARIO_EJEMPLO
            );
            this.fuenteDatosActual = FuenteDatos.EJEMPLO;
            this.ultimoMensajeEstadoDatos = detalleError
                    + ". Sin CSV reales previos: se mantiene el modo DATOS DE EJEMPLO (no reales).";
            registrarEnHistorial("Fallback a Ejemplo", "Vuelta a DATOS DE EJEMPLO",
                    detalleError);
        }
    }

    /**
     * Indica si la última descarga de climatología quedó incompleta (con departamentos pendientes por reintentar).
     */
    public boolean tieneClimatologiaIncompleta() {
        return ultimoResultadoClimatologia != null
                && !ultimoResultadoClimatologia.getDepartamentosFaltantes().isEmpty();
    }

    public DescargadorDatos.ResultadoDescargaClimatologia getUltimoResultadoClimatologia() {
        return ultimoResultadoClimatologia;
    }

    public void setCarpetaCacheHistorial(String carpetaCacheHistorial) {
        this.carpetaCacheHistorial = carpetaCacheHistorial;
    }

    public String getCarpetaCacheHistorial() {
        return carpetaCacheHistorial;
    }

    /**
     * Actualiza el estado oficial del ENFEN junto con el número y fecha del comunicado,
     * persiste inmediatamente los cambios en el archivo de configuración (.properties)
     * y recalcula las alertas nacionales.
     */
    public void actualizarComunicadoEnfen(EstadoEnfen nuevoEstado, String numeroComunicado, String fechaComunicado) {
        if (nuevoEstado != null) {
            configuracionRiesgo.setEstadoEnfenActual(nuevoEstado);
        }
        if (numeroComunicado != null && !numeroComunicado.isBlank()) {
            configuracionRiesgo.setNumeroComunicadoEnfen(numeroComunicado.trim());
        }
        if (fechaComunicado != null && !fechaComunicado.isBlank()) {
            configuracionRiesgo.setFechaComunicadoEnfen(fechaComunicado.trim());
        }
        cargadorConfiguracion.guardar(rutaArchivoConfig, configuracionRiesgo);
        recalcularColaAlertas();
        registrarEnHistorial(
                "Actualización Comunicado ENFEN",
                configuracionRiesgo.getEstadoEnfenActual().getEtiqueta() + " | " + configuracionRiesgo.getNumeroComunicadoEnfen(),
                "Fecha: " + configuracionRiesgo.getFechaComunicadoEnfen() + " | Alertas: " + colaAlertasPrioritarias.getTamano()
        );
    }

    /**
     * Registra un Aviso Meteorológico Oficial de SENAMHI (por departamento o por macrozona),
     * lo guarda inmediatamente en el archivo de configuración (.properties) y recalcula las alertas.
     */
    public void registrarAvisoSenamhi(AvisoSenamhi aviso) {
        if (aviso == null) {
            return;
        }
        configuracionRiesgo.registrarAvisoSenamhi(aviso);
        cargadorConfiguracion.guardar(rutaArchivoConfig, configuracionRiesgo);
        recalcularColaAlertas();
        registrarEnHistorial(
                "Registro Aviso Oficial SENAMHI",
                "N° " + aviso.getNumeroAviso() + " (" + aviso.getColorSenamhi() + ") - " + aviso.getAmbitoTexto(),
                "Vigencia: " + aviso.getFechaInicio() + " a " + aviso.getFechaFin() + " | Alertas: " + colaAlertasPrioritarias.getTamano()
        );
    }

    /**
     * Elimina el aviso oficial de SENAMHI registrado para un departamento específico,
     * guarda la configuración y recalcula las alertas.
     */
    public boolean eliminarAvisoSenamhiDepartamento(String departamento) {
        boolean eliminado = configuracionRiesgo.eliminarAvisoSenamhiDepartamento(departamento);
        if (eliminado) {
            cargadorConfiguracion.guardar(rutaArchivoConfig, configuracionRiesgo);
            recalcularColaAlertas();
            registrarEnHistorial("Eliminación Aviso SENAMHI", "Departamento: " + departamento,
                    "Alertas activas: " + colaAlertasPrioritarias.getTamano());
        }
        return eliminado;
    }

    /**
     * Elimina el aviso oficial de SENAMHI registrado para una macrozona específica,
     * guarda la configuración y recalcula las alertas.
     */
    public boolean eliminarAvisoSenamhiMacrozona(Macrozona macrozona) {
        boolean eliminado = configuracionRiesgo.eliminarAvisoSenamhiMacrozona(macrozona);
        if (eliminado) {
            cargadorConfiguracion.guardar(rutaArchivoConfig, configuracionRiesgo);
            recalcularColaAlertas();
            registrarEnHistorial("Eliminación Aviso SENAMHI", "Macrozona: " + macrozona.getEtiqueta(),
                    "Alertas activas: " + colaAlertasPrioritarias.getTamano());
        }
        return eliminado;
    }

    /**
     * Elimina todos los avisos oficiales de SENAMHI registrados, guarda la configuración y recalcula las alertas.
     */
    public void limpiarAvisosSenamhi() {
        configuracionRiesgo.limpiarAvisosSenamhi();
        cargadorConfiguracion.guardar(rutaArchivoConfig, configuracionRiesgo);
        recalcularColaAlertas();
        registrarEnHistorial("Limpieza Avisos SENAMHI", "Todos los avisos eliminados",
                "Alertas activas: " + colaAlertasPrioritarias.getTamano());
    }

    /**
     * Persiste la configuración actual en el archivo .properties y recalcula las alertas.
     */
    public void guardarConfiguracionYRecalcular() {
        cargadorConfiguracion.guardar(rutaArchivoConfig, configuracionRiesgo);
        recalcularColaAlertas();
    }

    /**
     * Devuelve una lista simple ordenada cronológicamente con todas las fechas distintas disponibles
     * en los registros meteorológicos cargados actualmente.
     */
    public ListaSimple<LocalDate> obtenerFechasDisponibles() {
        ArbolBST<LocalDate> bstFechas = new ArbolBST<>();
        ListaSimple<String> claves = tablaClimaPorDepartamento.obtenerClaves();
        Nodo<String> nodoClave = claves.getCabeza();
        while (nodoClave != null) {
            ListaSimple<ClimaDiario> serie = tablaClimaPorDepartamento.obtener(nodoClave.getDato());
            if (serie != null) {
                Nodo<ClimaDiario> actual = serie.getCabeza();
                while (actual != null) {
                    LocalDate f = actual.getDato().getFecha();
                    if (!bstFechas.contiene(f)) {
                        bstFechas.insertar(f);
                    }
                    actual = actual.getSiguiente();
                }
            }
            nodoClave = nodoClave.getSiguiente();
        }
        return bstFechas.recorridoInOrden();
    }

    /**
     * Verifica si una fecha específica se encuentra dentro de las fechas disponibles en los datos cargados.
     */
    public boolean contieneFechaDisponible(LocalDate fecha) {
        if (fecha == null) {
            return false;
        }
        return obtenerFechasDisponibles().contiene(fecha);
    }

    /**
     * Devuelve el último aviso generado cuando se solicitó una fecha fuera del rango disponible
     * (formato: {@code "No hay datos para esa fecha; se muestra el día más cercano: X"}),
     * o cadena vacía si la última fecha solicitada sí existía en los datos.
     */
    public String getUltimoAvisoFechaFueraDeRango() {
        return ultimoAvisoFechaFueraDeRango;
    }

    /**
     * Cambia la fecha activa de visualización en el mapa y recalcula las evaluaciones y la
     * {@link ColaPrioridad} de alertas para esa fecha.
     * Si la fecha solicitada está fuera del rango de datos disponibles, selecciona el día más cercano
     * y registra el aviso {@code "No hay datos para esa fecha; se muestra el día más cercano: X"}
     * para que la interfaz lo notifique al usuario sin cambiarla en silencio.
     */
    public void seleccionarFecha(LocalDate nuevaFecha) {
        if (nuevaFecha == null) {
            return;
        }
        ListaSimple<LocalDate> disponibles = obtenerFechasDisponibles();
        if (!disponibles.estaVacia() && !disponibles.contiene(nuevaFecha)) {
            LocalDate masCercana = determinarFechaInicialPorDefecto(nuevaFecha);
            this.fechaSeleccionada = masCercana;
            this.ultimoAvisoFechaFueraDeRango =
                    "No hay datos para esa fecha; se muestra el día más cercano: " + masCercana;
            System.out.println("[AVISO Fecha] " + this.ultimoAvisoFechaFueraDeRango);
        } else {
            this.fechaSeleccionada = nuevaFecha;
            this.ultimoAvisoFechaFueraDeRango = "";
        }
        recalcularColaAlertas();
        registrarEnHistorial(
                "Cambio de Fecha en Mapa",
                this.fechaSeleccionada.toString(),
                colaAlertasPrioritarias.getTamano() + " alertas activas en esa fecha"
        );
    }

    /**
     * Registra un nuevo dato diario o pronóstico meteorológico para un departamento,
     * lo indexa en el {@link ArbolBST} y en la {@link TablaHash}, y recalcula la
     * {@link ColaPrioridad} sin duplicados.
     */
    public void registrarNuevoDatoClima(ClimaDiario nuevoRegistro) {
        if (nuevoRegistro == null) {
            return;
        }
        arbolPronosticosLluvia.insertar(nuevoRegistro);
        String claveDep = normalizarTextoClave(nuevoRegistro.getDepartamento());
        ListaSimple<ClimaDiario> serie = tablaClimaPorDepartamento.obtener(claveDep);
        if (serie == null) {
            serie = new ListaSimple<>();
            tablaClimaPorDepartamento.insertar(claveDep, serie);
        }
        Nodo<ClimaDiario> actual = serie.getCabeza();
        boolean actualizadoEnMismaFecha = false;
        while (actual != null) {
            if (actual.getDato().getFecha().equals(nuevoRegistro.getFecha())) {
                actual.setDato(nuevoRegistro);
                actualizadoEnMismaFecha = true;
                break;
            }
            actual = actual.getSiguiente();
        }
        if (!actualizadoEnMismaFecha) {
            serie.agregarAlFinal(nuevoRegistro);
            totalRegistrosClima++;
        }
        if (this.fechaSeleccionada == null || nuevoRegistro.getFecha().isAfter(this.fechaSeleccionada)) {
            this.fechaSeleccionada = nuevoRegistro.getFecha();
        }
        recalcularColaAlertas();
    }

    /**
     * Registra o actualiza manualmente el umbral anual de lluvia de un departamento en la TablaHash
     * y recalcula las alertas.
     */
    public void registrarUmbralLluviaDepartamento(UmbralLluvia umbral) {
        if (umbral == null) {
            return;
        }
        tablaUmbralesLluviaPorDepartamento.insertar(normalizarTextoClave(umbral.getDepartamento()), umbral);
        recalcularColaAlertas();
    }

    /**
     * Recalcula el Índice de Riesgo para cada uno de los 25 departamentos en la {@code fechaSeleccionada}.
     */
    public void recalcularColaAlertas() {
        ListaSimple<String> clavesDepartamentos = tablaZonasPorNombre.obtenerClaves();
        Nodo<String> nodoClave = clavesDepartamentos.getCabeza();

        while (nodoClave != null) {
            String claveDep = nodoClave.getDato();
            Zona zona = tablaZonasPorNombre.obtener(claveDep);
            ListaSimple<ClimaDiario> serie = tablaClimaPorDepartamento.obtener(claveDep);

            if (serie != null && !serie.estaVacia()) {
                ClimaDiario regFecha = obtenerRegistroHastaFecha(serie, this.fechaSeleccionada);
                if (regFecha != null) {
                    double precip72 = calcularAcumulado72Horas(serie, regFecha.getFecha());
                    LocalDate fechaEvaluada = (this.fechaSeleccionada != null)
                            ? this.fechaSeleccionada
                            : regFecha.getFecha();
                    ClimaDiario regParaEvaluar = regFecha.getFecha().equals(fechaEvaluada)
                            ? regFecha
                            : new ClimaDiario(
                                    fechaEvaluada,
                                    regFecha.getDepartamento(),
                                    regFecha.getPrecipMm(),
                                    regFecha.getTmaxC(),
                                    regFecha.getTminC(),
                                    regFecha.getFuente()
                            );
                    Climatologia clim = buscarClimatologia(regParaEvaluar.getDepartamento(), fechaEvaluada.getMonthValue());
                    UmbralLluvia umbral = tablaUmbralesLluviaPorDepartamento.obtener(claveDep);

                    Alerta evaluacionCompleta = calculadorRiesgo.evaluarRiesgoDiario(regParaEvaluar, precip72, clim, zona, umbral);
                    tablaEvaluacionActualPorDepartamento.insertar(claveDep, evaluacionCompleta);

                    Alerta alertaActiva = calculadorRiesgo.evaluarAlerta(regParaEvaluar, precip72, clim, zona, umbral);
                    if (alertaActiva != null) {
                        tablaAlertasActivasPorDepartamento.insertar(claveDep, alertaActiva);
                    } else {
                        tablaAlertasActivasPorDepartamento.eliminar(claveDep);
                    }
                }
            }
            nodoClave = nodoClave.getSiguiente();
        }

        colaAlertasPrioritarias.limpiar();
        ListaSimple<Alerta> activas = tablaAlertasActivasPorDepartamento.obtenerValores();
        Nodo<Alerta> nodoAlerta = activas.getCabeza();
        while (nodoAlerta != null) {
            colaAlertasPrioritarias.insertar(nodoAlerta.getDato());
            nodoAlerta = nodoAlerta.getSiguiente();
        }
    }

    /**
     * Evalúa todas las fechas registradas de un departamento específico (incluyendo días en nivel BAJO).
     */
    public ListaSimple<Alerta> evaluarHistorialDepartamento(String nombreDepartamento) {
        ListaSimple<Alerta> resultado = new ListaSimple<>();
        String clave = normalizarTextoClave(nombreDepartamento);
        Zona zona = tablaZonasPorNombre.obtener(clave);
        ListaSimple<ClimaDiario> serie = tablaClimaPorDepartamento.obtener(clave);
        if (zona == null || serie == null) {
            return resultado;
        }
        UmbralLluvia umbral = tablaUmbralesLluviaPorDepartamento.obtener(clave);
        Nodo<ClimaDiario> actual = serie.getCabeza();
        while (actual != null) {
            ClimaDiario reg = actual.getDato();
            double p72 = calcularAcumulado72Horas(serie, reg.getFecha());
            Climatologia clim = buscarClimatologia(zona.getDepartamento(), reg.getFecha().getMonthValue());
            resultado.agregarAlFinal(calculadorRiesgo.evaluarRiesgoDiario(reg, p72, clim, zona, umbral));
            actual = actual.getSiguiente();
        }
        return resultado;
    }

    public Alerta obtenerAlertaActivaDepartamento(String nombreDepartamento) {
        return tablaAlertasActivasPorDepartamento.obtener(normalizarTextoClave(nombreDepartamento));
    }

    public Alerta obtenerEvaluacionActualDepartamento(String nombreDepartamento) {
        return tablaEvaluacionActualPorDepartamento.obtener(normalizarTextoClave(nombreDepartamento));
    }

    public Zona obtenerZonaSinHistorial(String nombreDepartamento) {
        return tablaZonasPorNombre.obtener(normalizarTextoClave(nombreDepartamento));
    }

    public UmbralLluvia buscarUmbralLluvia(String nombreDepartamento) {
        return tablaUmbralesLluviaPorDepartamento.obtener(normalizarTextoClave(nombreDepartamento));
    }

    public int contarAlertasActivasPorNivel(NivelRiesgo nivel) {
        int contador = 0;
        ListaSimple<Alerta> activas = tablaAlertasActivasPorDepartamento.obtenerValores();
        Nodo<Alerta> actual = activas.getCabeza();
        while (actual != null) {
            if (actual.getDato().getNivelRiesgo() == nivel) {
                contador++;
            }
            actual = actual.getSiguiente();
        }
        return contador;
    }

    public Zona buscarDepartamentoPorNombre(String nombreDepartamento) {
        String clave = normalizarTextoClave(nombreDepartamento);
        Zona encontrada = tablaZonasPorNombre.obtener(clave);
        String resumen;
        if (encontrada != null) {
            Alerta eval = tablaEvaluacionActualPorDepartamento.obtener(clave);
            String estadoAlerta = (tablaAlertasActivasPorDepartamento.contieneClave(clave))
                    ? "CON ALERTA ACTIVA (" + (eval != null ? eval.getNivelRiesgo().getEtiqueta() : "") + ")"
                    : "SIN ALERTA (Nivel " + (eval != null ? eval.getNivelRiesgo().getEtiqueta() : "BAJO") + ")";
            resumen = "Encontrado: " + encontrada.getDepartamento() + " [" + estadoAlerta + "]";
        } else {
            resumen = "No encontrado";
        }
        registrarEnHistorial("Búsqueda TablaHash Depto", nombreDepartamento, resumen);
        return encontrada;
    }

    public Climatologia buscarClimatologia(String departamento, int mes) {
        String clave = generarClaveClimatologia(departamento, mes);
        return tablaClimatologia.obtener(clave);
    }

    public ListaSimple<ClimaDiario> consultarDiasConMasDeXmm(double milimetrosMinimos) {
        ClimaDiario umbral = ClimaDiario.crearUmbralPrecipitacion(milimetrosMinimos);
        ListaSimple<ClimaDiario> encontrados = arbolPronosticosLluvia.buscarMayoresOIguales(umbral);
        registrarEnHistorial(
                "Consulta Rango BST (>= X mm)",
                String.format(">= %.1f mm", milimetrosMinimos),
                encontrados.getTamano() + " registros encontrados"
        );
        return encontrados;
    }

    public ListaSimple<ClimaDiario> consultarDiasEnRangoMm(double minMm, double maxMm) {
        ClimaDiario cotaInf = ClimaDiario.crearUmbralPrecipitacion(minMm);
        ClimaDiario cotaSup = ClimaDiario.crearUmbralPrecipitacion(maxMm);
        ListaSimple<ClimaDiario> encontrados = arbolPronosticosLluvia.buscarEnRango(cotaInf, cotaSup);
        registrarEnHistorial(
                "Consulta Rango BST [min,max]",
                String.format("[%.1f - %.1f mm]", minMm, maxMm),
                encontrados.getTamano() + " registros encontrados"
        );
        return encontrados;
    }

    public ListaSimple<Alerta> obtenerAlertasPorPrioridad() {
        ListaSimple<Alerta> ordenadas = colaAlertasPrioritarias.obtenerElementosOrdenados();
        registrarEnHistorial(
                "Listado ColaPrioridad Alertas",
                "ENFEN=" + configuracionRiesgo.getEstadoEnfenActual().getEtiqueta(),
                ordenadas.getTamano() + " alertas activas"
        );
        return ordenadas;
    }

    public ListaSimple<Alerta> obtenerAlertasPorPrioridadSinHistorial() {
        return colaAlertasPrioritarias.obtenerElementosOrdenados();
    }

    public Alerta atenderSiguienteAlertaCritica() {
        if (colaAlertasPrioritarias.estaVacia()) {
            return null;
        }
        Alerta atendida = colaAlertasPrioritarias.extraerMaximo();
        tablaAlertasActivasPorDepartamento.eliminar(normalizarTextoClave(atendida.getDepartamento()));
        registrarEnHistorial(
                "Atención Alerta (Max-Heap)",
                atendida.getDepartamento(),
                String.format("Nivel %s (R=%.1f)", atendida.getNivelRiesgo().getEtiqueta(), atendida.getIndiceRiesgo())
        );
        return atendida;
    }

    public void cambiarEstadoEnfen(EstadoEnfen nuevoEstado) {
        EstadoEnfen anterior = configuracionRiesgo.getEstadoEnfenActual();
        configuracionRiesgo.setEstadoEnfenActual(nuevoEstado);
        cargadorConfiguracion.guardar(rutaArchivoConfig, configuracionRiesgo);
        recalcularColaAlertas();
        registrarEnHistorial(
                "Cambio Estado ENFEN",
                anterior.getEtiqueta() + " -> " + nuevoEstado.getEtiqueta(),
                "Alertas activas: " + colaAlertasPrioritarias.getTamano()
        );
    }

    public void cambiarNivelMinimoAlerta(NivelRiesgo nuevoNivelMinimo) {
        configuracionRiesgo.setNivelMinimoAlerta(nuevoNivelMinimo);
        recalcularColaAlertas();
    }

    public void registrarEnHistorial(String tipoOperacion, String parametro, String resumenResultado) {
        pilaHistorialConsultas.apilar(new ConsultaHistorial(tipoOperacion, parametro, resumenResultado));
    }

    public ConsultaHistorial deshacerUltimaConsulta() {
        if (pilaHistorialConsultas.estaVacia()) {
            return null;
        }
        return pilaHistorialConsultas.desapilar();
    }

    public ListaSimple<ConsultaHistorial> obtenerHistorialConsultas() {
        return pilaHistorialConsultas.obtenerElementos();
    }

    public double calcularAcumulado72Horas(ListaSimple<ClimaDiario> serieDepartamento, LocalDate fechaReferencia) {
        double suma = 0.0;
        LocalDate fechaInicio = fechaReferencia.minusDays(2);
        Nodo<ClimaDiario> actual = serieDepartamento.getCabeza();
        while (actual != null) {
            ClimaDiario reg = actual.getDato();
            if (!reg.getFecha().isBefore(fechaInicio) && !reg.getFecha().isAfter(fechaReferencia)) {
                suma += reg.getPrecipMm();
            }
            actual = actual.getSiguiente();
        }
        return suma;
    }

    private ClimaDiario obtenerRegistroHastaFecha(ListaSimple<ClimaDiario> serie, LocalDate fechaObjetivo) {
        Nodo<ClimaDiario> actual = serie.getCabeza();
        ClimaDiario candidato = null;
        while (actual != null) {
            ClimaDiario reg = actual.getDato();
            if (fechaObjetivo == null || !reg.getFecha().isAfter(fechaObjetivo)) {
                if (candidato == null || reg.getFecha().isAfter(candidato.getFecha())) {
                    candidato = reg;
                }
            }
            actual = actual.getSiguiente();
        }
        if (candidato == null && serie.getCabeza() != null) {
            candidato = serie.getCabeza().getDato();
        }
        return candidato;
    }

    public static String normalizarTextoClave(String texto) {
        if (texto == null) {
            return "";
        }
        String sinTildes = Normalizer.normalize(texto.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return sinTildes.toUpperCase();
    }

    private String generarClaveClimatologia(String departamento, int mes) {
        return normalizarTextoClave(departamento) + "#" + mes;
    }

    public FuenteDatos getFuenteDatosActual() {
        return fuenteDatosActual;
    }

    public String getUltimoMensajeEstadoDatos() {
        return ultimoMensajeEstadoDatos;
    }

    public LocalDate getFechaSeleccionada() {
        return fechaSeleccionada;
    }

    public TablaHash<String, Zona> getTablaZonasPorNombre() {
        return tablaZonasPorNombre;
    }

    public TablaHash<String, Climatologia> getTablaClimatologia() {
        return tablaClimatologia;
    }

    public TablaHash<String, UmbralLluvia> getTablaUmbralesLluviaPorDepartamento() {
        return tablaUmbralesLluviaPorDepartamento;
    }

    public TablaHash<String, Alerta> getTablaAlertasActivasPorDepartamento() {
        return tablaAlertasActivasPorDepartamento;
    }

    public TablaHash<String, Alerta> getTablaEvaluacionActualPorDepartamento() {
        return tablaEvaluacionActualPorDepartamento;
    }

    public TablaHash<String, DepartamentoMapa> getTablaPoligonosPorDepartamento() {
        return tablaPoligonosPorDepartamento;
    }

    public ArbolBST<ClimaDiario> getArbolPronosticosLluvia() {
        return arbolPronosticosLluvia;
    }

    public ColaPrioridad<Alerta> getColaAlertasPrioritarias() {
        return colaAlertasPrioritarias;
    }

    public Pila<ConsultaHistorial> getPilaHistorialConsultas() {
        return pilaHistorialConsultas;
    }

    public ArbolGeneral<String> getArbolJerarquiaTerritorial() {
        return arbolJerarquiaTerritorial;
    }

    public ConfiguracionRiesgo getConfiguracionRiesgo() {
        return configuracionRiesgo;
    }

    public CalculadorRiesgo getCalculadorRiesgo() {
        return calculadorRiesgo;
    }

    public int getTotalRegistrosClima() {
        return totalRegistrosClima;
    }
}
