package logica;

import datos.CargadorConfiguracion;
import datos.ClienteHttp;
import datos.DescargadorDatos;
import datos.GeneradorDatosEjemplo;
import datos.LectorCSV;
import estructuras.ListaSimple;
import estructuras.Nodo;
import modelo.Alerta;
import modelo.AvisoSenamhi;
import modelo.CategoriaLluvia;
import modelo.ClimaDiario;
import modelo.Climatologia;
import modelo.ConfiguracionRiesgo;
import modelo.ConsultaHistorial;
import modelo.EstadoEnfen;
import modelo.Macrozona;
import modelo.NivelRiesgo;
import modelo.UmbralLluvia;
import modelo.Zona;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pruebas unitarias JUnit 5 para {@link CalculadorRiesgo}, {@link LectorCSV},
 * {@link GeneradorDatosEjemplo} y {@link SistemaAlertaNino}, incluyendo la verificación
 * del umbral configurable {@code nivel_minimo_alerta}, la exclusión de departamentos
 * en nivel BAJO de la {@code ColaPrioridad}, la recalibración sin duplicados,
 * los factores ENFEN por macrozona y las categorías de intensidad de lluvia por percentiles
 * (P50, P90, P95, P99) según la metodología de SENAMHI Cajamarca (sección 5.4).
 */
@Timeout(value = 5, unit = TimeUnit.SECONDS)
public class CalculadorYSistemaTest {

    private static Path dirDatosPrueba;
    private static String rutaZonasPrueba;
    private static String rutaClimatologiaPrueba;
    private static String rutaClimaDiarioPrueba;
    private static String rutaConfigDefectoPrueba;

    @BeforeAll
    static void prepararArchivosDeEjemplo() throws IOException {
        GeneradorDatosEjemplo generador = new GeneradorDatosEjemplo();
        generador.asegurarDatosEjemplo();

        // Generar datos de prueba propios aislados (con fechas 2026-03-11 a 2026-03-15)
        // para que ninguna prueba dependa del archivo compartido en disco ni del reloj del sistema
        dirDatosPrueba = Files.createTempDirectory("jallu_datos_prueba_aislados");
        rutaZonasPrueba = dirDatosPrueba.resolve("zonas_DATOS_DE_EJEMPLO_NO_REALES.csv").toString();
        rutaClimatologiaPrueba = dirDatosPrueba.resolve("climatologia_DATOS_DE_EJEMPLO_NO_REALES.csv").toString();
        rutaClimaDiarioPrueba = dirDatosPrueba.resolve("clima_diario_DATOS_DE_EJEMPLO_NO_REALES.csv").toString();
        rutaConfigDefectoPrueba = dirDatosPrueba.resolve("config_defecto_prueba.properties").toString();

        generador.generarTodosLosArchivos(rutaZonasPrueba, rutaClimatologiaPrueba, rutaClimaDiarioPrueba);
    }

    /**
     * Crea una instancia de {@link SistemaAlertaNino} usando los datos de prueba propios (2026-03-11 a 2026-03-15)
     * y un reloj inyectable {@code Supplier<LocalDate>} para no depender de {@code LocalDate.now()}.
     */
    private SistemaAlertaNino crearSistemaConDatosDePrueba(String rutaConfig, Supplier<LocalDate> relojHoy) {
        return new SistemaAlertaNino(
                rutaConfig,
                rutaZonasPrueba,
                rutaClimatologiaPrueba,
                rutaClimaDiarioPrueba,
                relojHoy
        );
    }

    private SistemaAlertaNino crearSistemaConDatosDePrueba() {
        return crearSistemaConDatosDePrueba(rutaConfigDefectoPrueba, () -> LocalDate.of(2026, 3, 15));
    }

    @Test
    void testGeneradorYLectorCSV25Departamentos() {
        LectorCSV lector = new LectorCSV();
        ArrayList<Zona> zonas = lector.leerZonas(GeneradorDatosEjemplo.RUTA_ZONAS_EJEMPLO);
        ArrayList<Climatologia> clims = lector.leerClimatologia(GeneradorDatosEjemplo.RUTA_CLIMATOLOGIA_EJEMPLO);
        ArrayList<ClimaDiario> diarios = lector.leerClimaDiario(GeneradorDatosEjemplo.RUTA_CLIMA_DIARIO_EJEMPLO);
        ArrayList<UmbralLluvia> umbrales = lector.leerUmbralesLluvia(GeneradorDatosEjemplo.RUTA_UMBRALES_LLUVIA_EJEMPLO);

        assertEquals(25, zonas.size(), "Deben existir exactamente los 25 departamentos del Perú");
        assertEquals(25 * 12, clims.size(), "Deben existir 12 meses de climatología por cada uno de los 25 departamentos");
        assertEquals(25 * 5, diarios.size(), "Deben existir 125 registros diarios de ejemplo (5 días x 25 departamentos)");
        assertEquals(25, umbrales.size(), "Deben existir los 25 umbrales anuales de lluvia de ejemplo");
    }

    @Test
    void testCalculadorRiesgoNivelesBajoMedioAltoCritico() {
        ConfiguracionRiesgo config = new ConfiguracionRiesgo();
        config.setEstadoEnfenActual(EstadoEnfen.NO_ACTIVO);
        CalculadorRiesgo calc = new CalculadorRiesgo(config);

        Zona piura = new Zona("Piura", "Piura", -5.1945, -80.6328, 36, "Costa");
        Climatologia climMarzo = new Climatologia("Piura", 3, 8.5, 5.0, 26.0, 42.0, 31.5, 1.6);
        UmbralLluvia umbralPiura = new UmbralLluvia("Piura", 10.0, 28.0, 45.0, 68.0);

        // Caso 1: Nivel BAJO (precipitación menor a la media, sin anomalía térmica)
        ClimaDiario diaBajo = new ClimaDiario(LocalDate.of(2026, 3, 15), "Piura", 2.0, 31.0, 22.0, "EJEMPLO");
        Alerta alertaBajo = calc.evaluarRiesgoDiario(diaBajo, 5.0, climMarzo, piura, umbralPiura);
        assertEquals(NivelRiesgo.BAJO, alertaBajo.getNivelRiesgo());
        assertEquals(CategoriaLluvia.LIGERA, alertaBajo.getCategoriaLluvia());
        assertTrue(alertaBajo.getIndiceRiesgo() <= 25.0);

        // Caso 2: Nivel MEDIO (precipitación moderada entre P50 y P90)
        ClimaDiario diaMedio = new ClimaDiario(LocalDate.of(2026, 3, 15), "Piura", 20.0, 32.8, 23.0, "EJEMPLO");
        Alerta alertaMedio = calc.evaluarRiesgoDiario(diaMedio, 42.0, climMarzo, piura, umbralPiura);
        assertEquals(NivelRiesgo.MEDIO, alertaMedio.getNivelRiesgo());
        assertEquals(CategoriaLluvia.MODERADA, alertaMedio.getCategoriaLluvia());
        assertTrue(alertaMedio.getIndiceRiesgo() > 25.0 && alertaMedio.getIndiceRiesgo() <= 50.0);

        // Caso 3: Nivel ALTO (precipitación Fuerte entre P90=28 y P95=45)
        ClimaDiario diaAlto = new ClimaDiario(LocalDate.of(2026, 3, 15), "Piura", 38.0, 34.0, 24.0, "EJEMPLO");
        Alerta alertaAlto = calc.evaluarRiesgoDiario(diaAlto, 85.0, climMarzo, piura, umbralPiura);
        assertEquals(NivelRiesgo.ALTO, alertaAlto.getNivelRiesgo());
        assertEquals(CategoriaLluvia.FUERTE, alertaAlto.getCategoriaLluvia());
        assertTrue(alertaAlto.getIndiceRiesgo() > 50.0 && alertaAlto.getIndiceRiesgo() <= 75.0);

        // Caso 4: Nivel CRÍTICO (precipitación Extraordinaria >= P99=68)
        ClimaDiario diaCritico = new ClimaDiario(LocalDate.of(2026, 3, 15), "Piura", 95.0, 36.5, 25.0, "EJEMPLO");
        Alerta alertaCritico = calc.evaluarRiesgoDiario(diaCritico, 210.0, climMarzo, piura, umbralPiura);
        assertEquals(NivelRiesgo.CRITICO, alertaCritico.getNivelRiesgo());
        assertEquals(CategoriaLluvia.EXTRAORDINARIA, alertaCritico.getCategoriaLluvia());
        assertTrue(alertaCritico.getIndiceRiesgo() > 75.0);
    }

    @Test
    void testFactorEnfenIncrementaPuntajeSinSuperar100() {
        ConfiguracionRiesgo config = new ConfiguracionRiesgo();
        CalculadorRiesgo calc = new CalculadorRiesgo(config);

        config.setEstadoEnfenActual(EstadoEnfen.NO_ACTIVO);
        double rNoActivo = calc.calcularPuntajeRiesgo(60.0, 50.0, 50.0); // 30 + 15 + 10 = 55.0
        assertEquals(55.0, rNoActivo, 0.001);

        config.setEstadoEnfenActual(EstadoEnfen.VIGILANCIA);
        double rVigilancia = calc.calcularPuntajeRiesgo(60.0, 50.0, 50.0); // 55 * 1.10 = 60.5
        assertEquals(60.5, rVigilancia, 0.001);

        config.setEstadoEnfenActual(EstadoEnfen.ALERTA);
        double rAlerta = calc.calcularPuntajeRiesgo(60.0, 50.0, 50.0); // 55 * 1.25 = 68.75
        assertEquals(68.75, rAlerta, 0.001);

        // Tope máximo en 100.0
        double rTope = calc.calcularPuntajeRiesgo(95.0, 95.0, 95.0);
        assertEquals(100.0, rTope, 0.001);
    }

    @Test
    void testDepartamentoEnNivelBajoNoGeneraAlertaYEnMedioSi() {
        ConfiguracionRiesgo config = new ConfiguracionRiesgo();
        config.setEstadoEnfenActual(EstadoEnfen.NO_ACTIVO);
        // Por defecto nivel_minimo_alerta es MEDIO
        assertEquals(NivelRiesgo.MEDIO, config.getNivelMinimoAlerta());

        CalculadorRiesgo calc = new CalculadorRiesgo(config);
        Zona tacna = new Zona("Tacna", "Tacna", -18.0146, -70.2536, 562, "Costa");
        Climatologia climTacna = new Climatologia("Tacna", 3, 1.8, 0.8, 6.5, 11.0, 27.5, 1.5);
        UmbralLluvia umbralTacna = new UmbralLluvia("Tacna", 3.0, 8.0, 15.0, 24.0);

        // 1. Departamento en nivel BAJO -> evaluarAlerta debe devolver null (no genera alerta)
        ClimaDiario diaBajo = new ClimaDiario(LocalDate.of(2026, 3, 15), "Tacna", 0.5, 25.0, 15.0, "EJEMPLO");
        Alerta evalBajo = calc.evaluarRiesgoDiario(diaBajo, 1.2, climTacna, tacna, umbralTacna);
        assertEquals(NivelRiesgo.BAJO, evalBajo.getNivelRiesgo());
        assertNull(calc.evaluarAlerta(diaBajo, 1.2, climTacna, tacna, umbralTacna),
                "Un departamento en nivel BAJO NO debe generar alerta para la ColaPrioridad");

        // 2. Departamento en nivel MEDIO -> evaluarAlerta debe devolver una instancia de Alerta válida
        ClimaDiario diaMedio = new ClimaDiario(LocalDate.of(2026, 3, 15), "Tacna", 5.2, 29.0, 18.0, "EJEMPLO");
        Alerta evalMedio = calc.evaluarRiesgoDiario(diaMedio, 11.0, climTacna, tacna, umbralTacna);
        assertEquals(NivelRiesgo.MEDIO, evalMedio.getNivelRiesgo());
        Alerta alertaGenerada = calc.evaluarAlerta(diaMedio, 11.0, climTacna, tacna, umbralTacna);
        assertNotNull(alertaGenerada, "Un departamento en nivel MEDIO SÍ debe generar alerta cuando el umbral es MEDIO");
        assertEquals(NivelRiesgo.MEDIO, alertaGenerada.getNivelRiesgo());
    }

    @Test
    void testCambiarUmbralNivelMinimoEnConfiguracionCambiaResultado(@TempDir Path dirTemp) {
        Path archivoConfigTemp = dirTemp.resolve("config_umbral_test.properties");
        CargadorConfiguracion cargador = new CargadorConfiguracion();

        ConfiguracionRiesgo configGuardar = new ConfiguracionRiesgo();
        configGuardar.setNivelMinimoAlerta(NivelRiesgo.ALTO);
        cargador.guardar(archivoConfigTemp.toString(), configGuardar);

        ConfiguracionRiesgo configCargada = cargador.cargar(archivoConfigTemp.toString());
        assertEquals(NivelRiesgo.ALTO, configCargada.getNivelMinimoAlerta(),
                "El parámetro nivel_minimo_alerta debe leerse correctamente desde el archivo .properties");

        SistemaAlertaNino sistema = crearSistemaConDatosDePrueba(
                archivoConfigTemp.toString(),
                () -> LocalDate.of(2026, 3, 15)
        );

        int alertasConUmbralAlto = sistema.getColaAlertasPrioritarias().getTamano();
        assertEquals(0, sistema.contarAlertasActivasPorNivel(NivelRiesgo.BAJO));
        assertEquals(0, sistema.contarAlertasActivasPorNivel(NivelRiesgo.MEDIO),
                "Con nivel_minimo_alerta=ALTO, ningún departamento en MEDIO debe entrar en la ColaPrioridad");

        // Cambiar el umbral a MEDIO: ahora deben entrar también los departamentos en nivel MEDIO
        sistema.cambiarNivelMinimoAlerta(NivelRiesgo.MEDIO);
        int alertasConUmbralMedio = sistema.getColaAlertasPrioritarias().getTamano();
        assertTrue(alertasConUmbralMedio > alertasConUmbralAlto,
                "Al bajar el umbral mínimo de ALTO a MEDIO, el total de alertas activas debe aumentar");
        assertTrue(sistema.contarAlertasActivasPorNivel(NivelRiesgo.MEDIO) > 0);
        assertEquals(0, sistema.contarAlertasActivasPorNivel(NivelRiesgo.BAJO),
                "Los departamentos en BAJO nunca entran a la ColaPrioridad con umbral MEDIO");

        // Cambiar el umbral a CRITICO: solo deben quedar las alertas CRÍTICAS
        sistema.cambiarNivelMinimoAlerta(NivelRiesgo.CRITICO);
        int alertasConUmbralCritico = sistema.getColaAlertasPrioritarias().getTamano();
        assertTrue(alertasConUmbralCritico < alertasConUmbralAlto);
        assertEquals(0, sistema.contarAlertasActivasPorNivel(NivelRiesgo.ALTO));
        assertEquals(0, sistema.contarAlertasActivasPorNivel(NivelRiesgo.MEDIO));
        assertEquals(alertasConUmbralCritico, sistema.contarAlertasActivasPorNivel(NivelRiesgo.CRITICO));
    }

    @Test
    void testDepartamentosEnBajoSiguenEnTablaHashPeroNoEnColaPrioridad() {
        SistemaAlertaNino sistema = crearSistemaConDatosDePrueba();

        // Tacna tiene precipitaciones muy bajas en los datos de ejemplo -> Nivel BAJO
        Zona tacna = sistema.buscarDepartamentoPorNombre("Tacna");
        assertNotNull(tacna, "Tacna (en nivel BAJO) debe seguir apareciendo en la consulta por nombre (TablaHash)");

        Alerta evalTacna = sistema.obtenerEvaluacionActualDepartamento("Tacna");
        assertNotNull(evalTacna);
        assertEquals(NivelRiesgo.BAJO, evalTacna.getNivelRiesgo());

        assertNull(sistema.obtenerAlertaActivaDepartamento("Tacna"),
                "Tacna está en nivel BAJO, por lo que no debe tener alerta activa");

        // Verificar que ninguna alerta en la ColaPrioridad sea de Tacna ni de nivel BAJO
        ListaSimple<Alerta> enCola = sistema.obtenerAlertasPorPrioridadSinHistorial();
        Nodo<Alerta> actual = enCola.getCabeza();
        while (actual != null) {
            assertNotEquals(NivelRiesgo.BAJO, actual.getDato().getNivelRiesgo(),
                    "Ningún elemento de la ColaPrioridad puede tener nivel BAJO");
            assertNotEquals("Tacna", actual.getDato().getDepartamento());
            actual = actual.getSiguiente();
        }
    }

    @Test
    void testRecalculoSinDuplicadosAlSubirYBajarDeNivelConNuevosDatosYEnfen() {
        SistemaAlertaNino sistema = crearSistemaConDatosDePrueba();
        sistema.cambiarEstadoEnfen(EstadoEnfen.NO_ACTIVO);

        // Tacna inicia en BAJO (fuera de la ColaPrioridad)
        assertNull(sistema.obtenerAlertaActivaDepartamento("Tacna"));
        int totalInicial = sistema.getColaAlertasPrioritarias().getTamano();

        // 1. Llega un dato nuevo extremo para Tacna (sube a CRÍTICO) -> debe agregarse a la ColaPrioridad
        ClimaDiario lluviaExtremaTacna = new ClimaDiario(
                LocalDate.of(2026, 3, 16), "Tacna", 48.0, 32.5, 20.0, "DATOS_DE_EJEMPLO_NO_REALES"
        );
        sistema.registrarNuevoDatoClima(lluviaExtremaTacna);
        assertNotNull(sistema.obtenerAlertaActivaDepartamento("Tacna"));
        assertEquals(NivelRiesgo.CRITICO, sistema.obtenerAlertaActivaDepartamento("Tacna").getNivelRiesgo());
        assertEquals(totalInicial + 1, sistema.getColaAlertasPrioritarias().getTamano());

        // 2. Cambiar el estado ENFEN varias veces: no debe duplicar alertas (máximo 1 por departamento)
        sistema.cambiarEstadoEnfen(EstadoEnfen.ALERTA);
        sistema.cambiarEstadoEnfen(EstadoEnfen.VIGILANCIA);
        sistema.cambiarEstadoEnfen(EstadoEnfen.NO_ACTIVO);

        ListaSimple<Alerta> alertasTrasEnfen = sistema.obtenerAlertasPorPrioridadSinHistorial();
        int ocurrenciasTacna = 0;
        Nodo<Alerta> nodo = alertasTrasEnfen.getCabeza();
        while (nodo != null) {
            if ("Tacna".equalsIgnoreCase(nodo.getDato().getDepartamento())) {
                ocurrenciasTacna++;
            }
            nodo = nodo.getSiguiente();
        }
        assertEquals(1, ocurrenciasTacna, "Solo debe existir una alerta activa para Tacna sin duplicados");

        // 3. Llega un nuevo reporte seco en fecha posterior para Tacna y además actualizamos los días previos -> baja a BAJO y se retira de la cola
        sistema.registrarNuevoDatoClima(new ClimaDiario(
                LocalDate.of(2026, 3, 19), "Tacna", 0.1, 21.0, 12.0, "DATOS_DE_EJEMPLO_NO_REALES"
        ));
        assertNull(sistema.obtenerAlertaActivaDepartamento("Tacna"),
                "Al bajar Tacna a nivel BAJO, su alerta debe retirarse automáticamente de la ColaPrioridad");
        assertEquals(totalInicial, sistema.getColaAlertasPrioritarias().getTamano());
    }

    @Test
    void testIntegracionCompletaSistemaAlertaNino() {
        SistemaAlertaNino sistema = crearSistemaConDatosDePrueba();

        // 1. Verificar TablaHash de Zonas (búsqueda O(1) con y sin tildes / mayúsculas)
        assertEquals(25, sistema.getTablaZonasPorNombre().getTamano());
        Zona ancash = sistema.buscarDepartamentoPorNombre("Áncash");
        assertNotNull(ancash);
        assertEquals("Huaraz", ancash.getCapital());

        Zona sanMartin = sistema.buscarDepartamentoPorNombre("san martín");
        assertNotNull(sanMartin);
        assertEquals("Moyobamba", sanMartin.getCapital());

        // 2. Verificar ColaPrioridad de Alertas (el máximo debe ser nivel CRÍTICO)
        ListaSimple<Alerta> alertas = sistema.obtenerAlertasPorPrioridad();
        assertTrue(alertas.getTamano() > 0 && alertas.getTamano() < 25,
                "Solo los departamentos con nivel >= MEDIO deben estar en la ColaPrioridad");
        Alerta primera = alertas.getCabeza().getDato();
        assertEquals(NivelRiesgo.CRITICO, primera.getNivelRiesgo());

        // 3. Verificar ArbolBST de pronósticos por precipitación ("días con más de X mm")
        ListaSimple<ClimaDiario> masDe70mm = sistema.consultarDiasConMasDeXmm(70.0);
        assertFalse(masDe70mm.estaVacia());
        Nodo<ClimaDiario> nodo = masDe70mm.getCabeza();
        double anteriorMm = -1.0;
        while (nodo != null) {
            assertTrue(nodo.getDato().getPrecipMm() >= 70.0);
            assertTrue(nodo.getDato().getPrecipMm() >= anteriorMm);
            anteriorMm = nodo.getDato().getPrecipMm();
            nodo = nodo.getSiguiente();
        }

        // 4. Verificar Pila de Historial y operación Deshacer (Undo)
        int consultasRegistradas = sistema.getPilaHistorialConsultas().getTamano();
        assertTrue(consultasRegistradas >= 4);
        ConsultaHistorial ultima = sistema.deshacerUltimaConsulta();
        assertNotNull(ultima);
        assertEquals("Consulta Rango BST (>= X mm)", ultima.getTipoOperacion());
        assertEquals(consultasRegistradas - 1, sistema.getPilaHistorialConsultas().getTamano());
    }

    @Test
    void testSeleccionFechaActualizaMapaYColaPrioridad() {
        SistemaAlertaNino sistema = crearSistemaConDatosDePrueba();

        ListaSimple<LocalDate> fechas = sistema.obtenerFechasDisponibles();
        assertEquals(5, fechas.getTamano(), "Deben existir las 5 fechas diarias del conjunto de ejemplo");

        LocalDate primeraFecha = fechas.getCabeza().getDato();
        assertEquals(LocalDate.of(2026, 3, 11), primeraFecha);

        // Seleccionar el primer día (2026-03-11): Piura tiene 65.0 mm
        sistema.seleccionarFecha(primeraFecha);
        assertEquals(primeraFecha, sistema.getFechaSeleccionada());
        Alerta evalPiuraDia1 = sistema.obtenerEvaluacionActualDepartamento("Piura");
        assertNotNull(evalPiuraDia1);
        assertEquals(primeraFecha, evalPiuraDia1.getFecha());
        assertEquals(65.0, evalPiuraDia1.getPrecip24Mm(), 0.01);

        // Seleccionar el quinto día (2026-03-15): Piura sube a 113.0 mm
        LocalDate ultimaFecha = LocalDate.of(2026, 3, 15);
        sistema.seleccionarFecha(ultimaFecha);
        Alerta evalPiuraDia5 = sistema.obtenerEvaluacionActualDepartamento("Piura");
        assertNotNull(evalPiuraDia5);
        assertEquals(ultimaFecha, evalPiuraDia5.getFecha());
        assertEquals(113.0, evalPiuraDia5.getPrecip24Mm(), 0.01);
        assertTrue(evalPiuraDia5.getPrecip72Mm() > evalPiuraDia1.getPrecip72Mm());
    }

    @Test
    void testReglaDiaSecoPuntajeLluviaCeroEnCalculadorRiesgo() {
        ConfiguracionRiesgo config = new ConfiguracionRiesgo();
        config.setEstadoEnfenActual(EstadoEnfen.ALERTA); // Incluso con ENFEN en Alerta (1.25)
        config.setUmbralDiaLluvioso(1.0); // Umbral por defecto: 1.0 mm

        CalculadorRiesgo calc = new CalculadorRiesgo(config);
        Zona lima = new Zona("Lima", "Lima", -12.0464, -77.0428, 154, "Costa");
        Climatologia climLima = new Climatologia("Lima", 11, 0.5, 0.3, 8.0, 15.0, 22.0, 1.5);

        // Si llueve menos del umbral de día lluvioso (ej. 0.4 mm < 1.0 mm), el puntaje de lluvia P24 debe ser 0.0
        assertEquals(0.0, calc.normalizarPrecipitacion24h(0.0, climLima), 0.0001);
        assertEquals(0.0, calc.normalizarPrecipitacion24h(0.4, climLima), 0.0001);
        assertEquals(0.0, calc.normalizarPrecipitacion24h(0.99, climLima), 0.0001);
        assertEquals(0.0, calc.normalizarPrecipitacion72h(0.8, climLima), 0.0001);

        // En un día seco en Lima (0.0 mm en 24h y 0.2 mm en 72h) con temperatura normal, R debe ser 0 (BAJO)
        ClimaDiario diaSecoLima = new ClimaDiario(LocalDate.of(2026, 11, 10), "Lima", 0.0, 22.0, 16.0, "OPEN_METEO");
        Alerta evalLima = calc.evaluarRiesgoDiario(diaSecoLima, 0.2, climLima, lima);
        assertEquals(0.0, evalLima.getP24Normalizado(), 0.0001);
        assertEquals(0.0, evalLima.getP72Normalizado(), 0.0001);
        assertEquals(NivelRiesgo.BAJO, evalLima.getNivelRiesgo());
        assertNull(calc.evaluarAlerta(diaSecoLima, 0.2, climLima, lima),
                "Un día seco en Lima o Ica jamás debe generar alerta alta ni crítica");
    }

    @Test
    void testPersistenciaComunicadoEnfenYFechaInicialPorDefecto(@TempDir Path dirTemp) {
        Path archivoConfig = dirTemp.resolve("config_enfen_test.properties");
        SistemaAlertaNino sistema = crearSistemaConDatosDePrueba(
                archivoConfig.toString(),
                () -> LocalDate.of(2026, 3, 13)
        );

        // Verificar que con el reloj inyectado en 2026-03-13 (dentro del rango 2026-03-11..2026-03-15), abre en 2026-03-13
        assertEquals(LocalDate.of(2026, 3, 13), sistema.getFechaSeleccionada());

        // Verificar valor inicial por defecto solicitado en Fase 3
        assertEquals(EstadoEnfen.ALERTA, sistema.getConfiguracionRiesgo().getEstadoEnfenActual());
        assertTrue(sistema.getConfiguracionRiesgo().getNumeroComunicadoEnfen().contains("Comunicado ENFEN N° 19-2026"));

        // Cambiar estado, número y fecha de comunicado y verificar que se guarde en disco
        sistema.actualizarComunicadoEnfen(EstadoEnfen.VIGILANCIA, "Comunicado ENFEN N° 20-2026", "2026-11-15");

        CargadorConfiguracion cargador = new CargadorConfiguracion();
        ConfiguracionRiesgo recargada = cargador.cargar(archivoConfig.toString());
        assertEquals(EstadoEnfen.VIGILANCIA, recargada.getEstadoEnfenActual());
        assertEquals("Comunicado ENFEN N° 20-2026", recargada.getNumeroComunicadoEnfen());
        assertEquals("2026-11-15", recargada.getFechaComunicadoEnfen());

        // Verificar selección de fecha inicial: si hoy está en el rango disponible (2026-03-13), abre en hoy
        assertEquals(LocalDate.of(2026, 3, 13),
                sistema.determinarFechaInicialPorDefecto(LocalDate.of(2026, 3, 13)));
        // Si hoy es posterior al rango de ejemplo (ej. 2026-11-10), abre en la fecha más cercana (2026-03-15)
        assertEquals(LocalDate.of(2026, 3, 15),
                sistema.determinarFechaInicialPorDefecto(LocalDate.of(2026, 11, 10)));
    }

    @Test
    void testFactorEnfenDiferenciadoPorMacrozonaEnCalculadorRiesgo() {
        ConfiguracionRiesgo config = new ConfiguracionRiesgo();
        config.setEstadoEnfenActual(EstadoEnfen.ALERTA);

        // Por defecto, en estado ALERTA:
        // - NORTE (Tumbes, Piura, Lambayeque, La Libertad, Cajamarca) aplica 1.25
        // - CENTRO, SUR y AMAZONÍA aplican 1.00
        assertEquals(Macrozona.NORTE, config.obtenerMacrozonaDepartamento("Piura"));
        assertEquals(Macrozona.NORTE, config.obtenerMacrozonaDepartamento("La Libertad"));
        assertEquals(Macrozona.NORTE, config.obtenerMacrozonaDepartamento("Cajamarca"));
        assertEquals(Macrozona.CENTRO, config.obtenerMacrozonaDepartamento("Áncash"));
        assertEquals(Macrozona.CENTRO, config.obtenerMacrozonaDepartamento("Lima"));
        assertEquals(Macrozona.SUR, config.obtenerMacrozonaDepartamento("Cusco"));
        assertEquals(Macrozona.SUR, config.obtenerMacrozonaDepartamento("Puno"));
        assertEquals(Macrozona.AMAZONIA, config.obtenerMacrozonaDepartamento("Loreto"));

        assertEquals(1.25, config.obtenerFactorDepartamento("Piura"), 0.0001);
        assertEquals(1.00, config.obtenerFactorDepartamento("Cusco"), 0.0001);
        assertEquals(1.00, config.obtenerFactorDepartamento("Lima"), 0.0001);
        assertEquals(1.00, config.obtenerFactorDepartamento("Loreto"), 0.0001);

        CalculadorRiesgo calc = new CalculadorRiesgo(config);
        // Con los mismos puntajes base (P24=60, P72=40, AnomT=40 -> R_base = 30 + 12 + 8 = 50.0):
        // En Cusco (SUR, factor 1.00) queda en 50.0 (MEDIO), mientras que en Piura (NORTE, factor 1.25) sube a 62.5 (ALTO)
        double rCusco = calc.calcularPuntajeRiesgoParaDepartamento(60.0, 40.0, 40.0, "Cusco");
        double rPiura = calc.calcularPuntajeRiesgoParaDepartamento(60.0, 40.0, 40.0, "Piura");

        assertEquals(50.0, rCusco, 0.001, "En la macrozona SUR el factor ENFEN por defecto es 1.00");
        assertEquals(62.5, rPiura, 0.001, "En la macrozona NORTE el factor ENFEN en ALERTA es 1.25");
    }

    @Test
    void testEdicionYPersistenciaDeMacrozonasEnProperties(@TempDir Path dirTemp) {
        Path archivoConfig = dirTemp.resolve("config_macrozonas_test.properties");
        CargadorConfiguracion cargador = new CargadorConfiguracion();

        ConfiguracionRiesgo config = new ConfiguracionRiesgo();
        config.setEstadoEnfenActual(EstadoEnfen.ALERTA);
        // Editar el factor de CENTRO en ALERTA a 1.15 y de SUR en ALERTA a 0.95
        config.setFactorMacrozona(Macrozona.CENTRO, EstadoEnfen.ALERTA, 1.15);
        config.setFactorMacrozona(Macrozona.SUR, EstadoEnfen.ALERTA, 0.95);
        cargador.guardar(archivoConfig.toString(), config);

        ConfiguracionRiesgo recargada = cargador.cargar(archivoConfig.toString());
        assertEquals(1.25, recargada.obtenerFactorDepartamento("Tumbes"), 0.001);
        assertEquals(1.15, recargada.obtenerFactorDepartamento("Lima"), 0.001);
        assertEquals(0.95, recargada.obtenerFactorDepartamento("Arequipa"), 0.001);
        assertEquals(1.00, recargada.obtenerFactorDepartamento("Ucayali"), 0.001);
    }

    @Test
    void testCalculoPercentilesAnualesP50P90P95P99ConValoresConocidos(@TempDir Path dirTemp) {
        ConfiguracionRiesgo config = new ConfiguracionRiesgo();
        config.setUmbralDiaLluvioso(1.0); // Solo días >= 1.0 mm entran al cálculo

        ClienteHttp clienteNoUsado = url -> {
            throw new AssertionError("No debe realizar descargas por red al calcular umbrales locales");
        };
        DescargadorDatos descargador = new DescargadorDatos(clienteNoUsado, config);

        ArrayList<ClimaDiario> historial = new ArrayList<>();
        LocalDate base = LocalDate.of(2024, 1, 1);

        // 15 días secos (< 1.0 mm) que DEBEN ser ignorados por completo
        for (int i = 0; i < 15; i++) {
            historial.add(new ClimaDiario(base.plusDays(i), "Cajamarca", (i % 3) * 0.4, 20.0, 10.0, "ERA5"));
        }

        // 101 días lluviosos (>= 1.0 mm) con valores exactos conocidos: 1.0, 2.0, 3.0, ..., 101.0 mm
        // Con 101 elementos ordenados (índices 0..100):
        // - P50 está en pos = 0.50 * 100 = índice 50 -> valor 51.0 mm
        // - P90 está en pos = 0.90 * 100 = índice 90 -> valor 91.0 mm
        // - P95 está en pos = 0.95 * 100 = índice 95 -> valor 96.0 mm
        // - P99 está en pos = 0.99 * 100 = índice 99 -> valor 100.0 mm
        for (int k = 1; k <= 101; k++) {
            historial.add(new ClimaDiario(base.plusDays(20 + k), "Cajamarca", (double) k, 20.0, 10.0, "ERA5"));
        }

        UmbralLluvia umbral = descargador.calcularUmbralLluviaDepartamento("Cajamarca", historial);
        assertEquals("Cajamarca", umbral.getDepartamento());
        assertEquals(51.0, umbral.getP50(), 0.01, "El percentil P50 sobre los 101 días lluviosos debe ser 51.0 mm");
        assertEquals(91.0, umbral.getP90(), 0.01, "El percentil P90 sobre los 101 días lluviosos debe ser 91.0 mm");
        assertEquals(96.0, umbral.getP95(), 0.01, "El percentil P95 sobre los 101 días lluviosos debe ser 96.0 mm");
        assertEquals(100.0, umbral.getP99(), 0.01, "El percentil P99 sobre los 101 días lluviosos debe ser 100.0 mm");

        // Verificar guardado y lectura en CSV sin tocar climatologia.csv
        Path archivoUmbrales = dirTemp.resolve("umbrales_lluvia.csv");
        ArrayList<UmbralLluvia> lista = new ArrayList<>();
        lista.add(umbral);
        descargador.guardarUmbralesLluviaCsv(archivoUmbrales.toString(), lista);
        assertTrue(Files.exists(archivoUmbrales));

        ArrayList<UmbralLluvia> leidos = new LectorCSV().leerUmbralesLluvia(archivoUmbrales.toString());
        assertEquals(1, leidos.size());
        assertEquals(51.0, leidos.get(0).getP50(), 0.01);
        assertEquals(91.0, leidos.get(0).getP90(), 0.01);
        assertEquals(96.0, leidos.get(0).getP95(), 0.01);
        assertEquals(100.0, leidos.get(0).getP99(), 0.01);
    }

    @Test
    void testClasificacionEnLasCincoCategoriasDeIntensidadSenamhi() {
        // Umbrales conocidos para un departamento: P50=6.0, P90=18.0, P95=25.0, P99=35.0 mm
        UmbralLluvia umbral = new UmbralLluvia("Cajamarca", 6.0, 18.0, 25.0, 35.0);

        // 1. Ligera (hasta P50: <= 6.0 mm)
        assertEquals(CategoriaLluvia.LIGERA, umbral.clasificarPrecipitacion24h(0.0));
        assertEquals(CategoriaLluvia.LIGERA, umbral.clasificarPrecipitacion24h(3.5));
        assertEquals(CategoriaLluvia.LIGERA, umbral.clasificarPrecipitacion24h(6.0));
        assertEquals("Lluvia ligera para esta zona", CategoriaLluvia.LIGERA.getFraseSenamhi());

        // 2. Moderada (P50 a P90: > 6.0 y < 18.0 mm)
        assertEquals(CategoriaLluvia.MODERADA, umbral.clasificarPrecipitacion24h(6.1));
        assertEquals(CategoriaLluvia.MODERADA, umbral.clasificarPrecipitacion24h(12.0));
        assertEquals(CategoriaLluvia.MODERADA, umbral.clasificarPrecipitacion24h(17.99));
        assertEquals("Lluvia moderada para esta zona", CategoriaLluvia.MODERADA.getFraseSenamhi());

        // 3. Fuerte (P90 a P95: >= 18.0 y < 25.0 mm)
        assertEquals(CategoriaLluvia.FUERTE, umbral.clasificarPrecipitacion24h(18.0));
        assertEquals(CategoriaLluvia.FUERTE, umbral.clasificarPrecipitacion24h(21.5));
        assertEquals(CategoriaLluvia.FUERTE, umbral.clasificarPrecipitacion24h(24.99));
        assertEquals("Lluvia fuerte para esta zona", CategoriaLluvia.FUERTE.getFraseSenamhi());

        // 4. Muy fuerte (P95 a P99: >= 25.0 y < 35.0 mm)
        assertEquals(CategoriaLluvia.MUY_FUERTE, umbral.clasificarPrecipitacion24h(25.0));
        assertEquals(CategoriaLluvia.MUY_FUERTE, umbral.clasificarPrecipitacion24h(30.0));
        assertEquals(CategoriaLluvia.MUY_FUERTE, umbral.clasificarPrecipitacion24h(34.99));
        assertEquals("Lluvia muy fuerte para esta zona", CategoriaLluvia.MUY_FUERTE.getFraseSenamhi());

        // 5. Extraordinaria (desde P99: >= 35.0 mm)
        assertEquals(CategoriaLluvia.EXTRAORDINARIA, umbral.clasificarPrecipitacion24h(35.0));
        assertEquals(CategoriaLluvia.EXTRAORDINARIA, umbral.clasificarPrecipitacion24h(60.0));
        assertEquals("Lluvia extraordinaria para esta zona", CategoriaLluvia.EXTRAORDINARIA.getFraseSenamhi());
    }

    @Test
    void testTopePorCategoriaDeLluviaYConfigurabilidad(@TempDir Path dirTemp) {
        ConfiguracionRiesgo config = new ConfiguracionRiesgo();
        config.setEstadoEnfenActual(EstadoEnfen.ALERTA); // Factor Norte = 1.25
        CalculadorRiesgo calc = new CalculadorRiesgo(config);

        Zona piura = new Zona("Piura", "Piura", -5.1945, -80.6328, 36, "Costa");
        // Climatología de un mes seco donde pocos mm disparan el índice R por encima de 76 (CRÍTICO)
        Climatologia climMesSeco = new Climatologia("Piura", 8, 0.2, 0.3, 3.0, 4.5, 28.5, 1.4);
        // Umbrales anuales del departamento: P50=4.5, P90=14.9, P95=21.5, P99=33.6 mm
        UmbralLluvia umbralAnual = new UmbralLluvia("Piura", 4.5, 14.9, 21.5, 33.6);

        // 1. Categoría LIGERA (4.0 mm <= P50=4.5): aunque R bruto sea > 75 (CRÍTICO), se limita a MEDIO
        ClimaDiario diaLigera = new ClimaDiario(LocalDate.of(2026, 8, 10), "Piura", 4.0, 34.0, 22.0, "OPEN_METEO");
        Alerta evalLigera = calc.evaluarRiesgoDiario(diaLigera, 15.0, climMesSeco, piura, umbralAnual);
        assertEquals(CategoriaLluvia.LIGERA, evalLigera.getCategoriaLluvia());
        assertEquals(NivelRiesgo.CRITICO, evalLigera.getNivelSinLimitacion());
        assertEquals(NivelRiesgo.MEDIO, evalLigera.getNivelRiesgo(), "Ligera debe limitar el nivel a MEDIO");
        assertTrue(evalLigera.isLimitadoPorCategoriaLluvia());
        assertEquals("Nivel limitado: la lluvia es de categoría Ligera para este departamento",
                evalLigera.getMensajeLimitacionCategoria());

        // 2. Categoría MODERADA (10.0 mm entre P50=4.5 y P90=14.9): aunque R bruto sea CRÍTICO, se limita a MEDIO
        ClimaDiario diaModerada = new ClimaDiario(LocalDate.of(2026, 8, 10), "Piura", 10.0, 34.0, 22.0, "OPEN_METEO");
        Alerta evalModerada = calc.evaluarRiesgoDiario(diaModerada, 25.0, climMesSeco, piura, umbralAnual);
        assertEquals(CategoriaLluvia.MODERADA, evalModerada.getCategoriaLluvia());
        assertEquals(NivelRiesgo.CRITICO, evalModerada.getNivelSinLimitacion());
        assertEquals(NivelRiesgo.MEDIO, evalModerada.getNivelRiesgo(), "Moderada debe limitar el nivel a MEDIO");
        assertTrue(evalModerada.isLimitadoPorCategoriaLluvia());
        assertEquals("Nivel limitado: la lluvia es de categoría Moderada para este departamento",
                evalModerada.getMensajeLimitacionCategoria());

        // 3. Categoría FUERTE (18.0 mm entre P90=14.9 y P95=21.5): limita CRÍTICO a ALTO
        ClimaDiario diaFuerte = new ClimaDiario(LocalDate.of(2026, 8, 10), "Piura", 18.0, 34.0, 22.0, "OPEN_METEO");
        Alerta evalFuerte = calc.evaluarRiesgoDiario(diaFuerte, 40.0, climMesSeco, piura, umbralAnual);
        assertEquals(CategoriaLluvia.FUERTE, evalFuerte.getCategoriaLluvia());
        assertEquals(NivelRiesgo.CRITICO, evalFuerte.getNivelSinLimitacion());
        assertEquals(NivelRiesgo.ALTO, evalFuerte.getNivelRiesgo(), "Fuerte debe limitar el nivel a ALTO");
        assertTrue(evalFuerte.isLimitadoPorCategoriaLluvia());
        assertEquals("Nivel limitado: la lluvia es de categoría Fuerte para este departamento",
                evalFuerte.getMensajeLimitacionCategoria());

        // 4. Categorías MUY_FUERTE (25.0 mm) y EXTRAORDINARIA (40.0 mm) permiten CRÍTICO sin limitación
        ClimaDiario diaMuyFuerte = new ClimaDiario(LocalDate.of(2026, 8, 10), "Piura", 25.0, 34.0, 22.0, "OPEN_METEO");
        Alerta evalMuyFuerte = calc.evaluarRiesgoDiario(diaMuyFuerte, 50.0, climMesSeco, piura, umbralAnual);
        assertEquals(CategoriaLluvia.MUY_FUERTE, evalMuyFuerte.getCategoriaLluvia());
        assertEquals(NivelRiesgo.CRITICO, evalMuyFuerte.getNivelRiesgo());
        assertFalse(evalMuyFuerte.isLimitadoPorCategoriaLluvia());

        ClimaDiario diaExtraordinaria = new ClimaDiario(LocalDate.of(2026, 8, 10), "Piura", 40.0, 34.0, 22.0, "OPEN_METEO");
        Alerta evalExtraordinaria = calc.evaluarRiesgoDiario(diaExtraordinaria, 80.0, climMesSeco, piura, umbralAnual);
        assertEquals(CategoriaLluvia.EXTRAORDINARIA, evalExtraordinaria.getCategoriaLluvia());
        assertEquals(NivelRiesgo.CRITICO, evalExtraordinaria.getNivelRiesgo());
        assertFalse(evalExtraordinaria.isLimitadoPorCategoriaLluvia());

        // 5. Verificar que los topes por categoría son configurables y persistentes en .properties
        Path rutaProps = dirTemp.resolve("config_topes.properties");
        config.setTopeCategoria(CategoriaLluvia.FUERTE, NivelRiesgo.CRITICO);
        new CargadorConfiguracion().guardar(rutaProps.toString(), config);
        ConfiguracionRiesgo recargada = new CargadorConfiguracion().cargar(rutaProps.toString());
        assertEquals(NivelRiesgo.CRITICO, recargada.getTopeCategoria(CategoriaLluvia.FUERTE));
    }

    @Test
    void testLluvia5Punto5MmEnDepartamentoConP90AnualMayorA5Punto5NoPasaDeMedio() {
        ConfiguracionRiesgo config = new ConfiguracionRiesgo();
        config.setEstadoEnfenActual(EstadoEnfen.ALERTA); // Factor NORTE = 1.25
        CalculadorRiesgo calc = new CalculadorRiesgo(config);

        Zona laLibertad = new Zona("La Libertad", "Trujillo", -8.1160, -79.0300, 34, "Costa");
        // En septiembre/octubre, la climatología mensual de La Libertad tiene percentiles bajos (P90=4.66, P95=5.32),
        // por lo que 5.5 mm daba antes ALTO o CRÍTICO por índice R (> 50)
        Climatologia climOctubre = new Climatologia("La Libertad", 10, 0.16, 0.63, 4.66, 5.32, 22.38, 1.55);
        // Pero el umbral anual de La Libertad tiene P90 = 7.30 mm (> 5.5 mm):
        UmbralLluvia umbralAnualLaLibertad = new UmbralLluvia("La Libertad", 2.58, 7.30, 10.10, 15.28);

        ClimaDiario dia55mm = new ClimaDiario(LocalDate.of(2026, 10, 15), "La Libertad", 5.5, 25.5, 17.0, "OPEN_METEO");
        Alerta eval = calc.evaluarRiesgoDiario(dia55mm, 12.0, climOctubre, laLibertad, umbralAnualLaLibertad);

        // El valor R original se mantiene alto (> 50, nivel sin limitación ALTO o CRÍTICO)
        assertTrue(eval.getIndiceRiesgo() > 50.0,
                "El valor R original no debe cambiar (sigue siendo > 50)");
        assertTrue(eval.getNivelSinLimitacion() == NivelRiesgo.ALTO || eval.getNivelSinLimitacion() == NivelRiesgo.CRITICO);

        // Pero como 5.5 mm es menor al P90 anual (7.30 mm), su categoría es MODERADA y NO pasa de MEDIO:
        assertEquals(CategoriaLluvia.MODERADA, eval.getCategoriaLluvia());
        assertEquals(NivelRiesgo.MEDIO, eval.getNivelRiesgo(),
                "5.5 mm en un departamento con P90 anual mayor a 5.5 mm no debe pasar de MEDIO");
        assertTrue(eval.isLimitadoPorCategoriaLluvia());
        assertEquals("Nivel limitado: la lluvia es de categoría Moderada para este departamento",
                eval.getMensajeLimitacionCategoria());
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    void testMaximoEntreNivelCalculadoYAvisoOficialSenamhiVigente(@TempDir Path dirTemp) {
        Path archivoConfig = dirTemp.resolve("config_aviso_senamhi.properties");
        SistemaAlertaNino sistema = crearSistemaConDatosDePrueba(
                archivoConfig.toString(),
                () -> LocalDate.of(2026, 3, 15)
        );

        // En la fecha seleccionada por defecto (2026-03-15), Tacna tiene nivel calculado BAJO
        Alerta evalTacnaInicial = sistema.obtenerEvaluacionActualDepartamento("Tacna");
        assertNotNull(evalTacnaInicial);
        assertEquals(NivelRiesgo.BAJO, evalTacnaInicial.getNivelRiesgo());
        assertNull(sistema.obtenerAlertaActivaDepartamento("Tacna"));

        // 1. Registrar aviso oficial vigente Naranja (ALTO) para Tacna del 2026-03-14 al 2026-03-18
        AvisoSenamhi avisoNaranjaTacna = AvisoSenamhi.porDepartamento(
                "Tacna", "245", NivelRiesgo.desdeTexto("Naranja"),
                LocalDate.of(2026, 3, 14), LocalDate.of(2026, 3, 18)
        );
        sistema.registrarAvisoSenamhi(avisoNaranjaTacna);

        // El nivel en el mapa y en la cola de alertas debe ser el MÁXIMO(BAJO, ALTO) = ALTO
        Alerta evalTacnaConAviso = sistema.obtenerEvaluacionActualDepartamento("Tacna");
        assertEquals(NivelRiesgo.ALTO, evalTacnaConAviso.getNivelRiesgo(),
                "El nivel mostrado debe ser el máximo entre el calculado (BAJO) y el oficial vigente (ALTO)");
        assertEquals(NivelRiesgo.BAJO, evalTacnaConAviso.getNivelCalculadoSistema(),
                "Debe conservar aparte el nivel calculado por el sistema (BAJO)");
        assertTrue(evalTacnaConAviso.isEstablecidoPorAvisoSenamhi());
        assertEquals("Nivel establecido por Aviso Senamhi N° 245 (vigente hasta 2026-03-18)",
                evalTacnaConAviso.getMensajeAvisoSenamhi());

        // Tacna ahora debe figurar también en la ColaPrioridad de alertas activas con nivel ALTO
        Alerta alertaEnCola = sistema.obtenerAlertaActivaDepartamento("Tacna");
        assertNotNull(alertaEnCola, "Al subir a ALTO por aviso oficial vigente, debe entrar en la ColaPrioridad");
        assertEquals(NivelRiesgo.ALTO, alertaEnCola.getNivelRiesgo());

        // 2. Caso inverso: Piura en 2026-03-15 tiene nivel calculado CRÍTICO; si hay un aviso Amarillo (MEDIO)
        // para la macrozona NORTE, el máximo entre CRÍTICO y MEDIO sigue siendo CRÍTICO (definido por el modelo)
        sistema.registrarAvisoSenamhi(AvisoSenamhi.porMacrozona(
                Macrozona.NORTE, "246", NivelRiesgo.desdeTexto("Amarillo"),
                LocalDate.of(2026, 3, 14), LocalDate.of(2026, 3, 18)
        ));
        Alerta evalPiura = sistema.obtenerEvaluacionActualDepartamento("Piura");
        assertEquals(NivelRiesgo.CRITICO, evalPiura.getNivelRiesgo(),
                "El máximo entre calculado CRÍTICO y aviso oficial MEDIO debe ser CRÍTICO");
        assertEquals(NivelRiesgo.CRITICO, evalPiura.getNivelCalculadoSistema());
        assertFalse(evalPiura.isEstablecidoPorAvisoSenamhi(),
                "Como el nivel calculado supera al aviso Amarillo, no lo establece el aviso");

        // 3. Verificar que los avisos se guardaron en el archivo de configuración .properties
        ConfiguracionRiesgo recargada = new CargadorConfiguracion().cargar(archivoConfig.toString());
        assertEquals(2, recargada.getAvisosSenamhi().size());
        AvisoSenamhi recargadoTacna = recargada.obtenerAvisoSenamhiVigenteParaDepartamento("Tacna", LocalDate.of(2026, 3, 15));
        assertNotNull(recargadoTacna);
        assertEquals("245", recargadoTacna.getNumeroAviso());
        assertEquals(NivelRiesgo.ALTO, recargadoTacna.getNivel());
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    void testAvisoSenamhiVencidoNoSeAplicaYSeMuestraComoVencido(@TempDir Path dirTemp) {
        Path archivoConfig = dirTemp.resolve("config_aviso_vencido.properties");
        SistemaAlertaNino sistema = crearSistemaConDatosDePrueba(
                archivoConfig.toString(),
                () -> LocalDate.of(2026, 3, 15)
        );

        // Fecha evaluada actual en el sistema: 2026-03-15
        LocalDate fechaEvaluada = sistema.getFechaSeleccionada();
        assertEquals(LocalDate.of(2026, 3, 15), fechaEvaluada);

        // Registrar un aviso Rojo (CRÍTICO) para Tacna cuya fecha de fin (2026-03-10) es anterior a 2026-03-15
        AvisoSenamhi avisoVencido = AvisoSenamhi.porDepartamento(
                "Tacna", "199", NivelRiesgo.desdeTexto("Rojo"),
                LocalDate.of(2026, 3, 8), LocalDate.of(2026, 3, 10)
        );
        assertTrue(avisoVencido.estaVencido(fechaEvaluada), "El aviso debe detectarse como vencido en 2026-03-15");
        assertFalse(avisoVencido.estaVigente(fechaEvaluada), "Un aviso vencido no está vigente");

        sistema.registrarAvisoSenamhi(avisoVencido);

        // Verificar que NO se aplica al nivel de Tacna (sigue en BAJO y fuera de la ColaPrioridad)
        Alerta evalTacna = sistema.obtenerEvaluacionActualDepartamento("Tacna");
        assertNotNull(evalTacna);
        assertEquals(NivelRiesgo.BAJO, evalTacna.getNivelRiesgo(),
                "Un aviso vencido NO debe aplicarse al nivel de riesgo");
        assertFalse(evalTacna.isEstablecidoPorAvisoSenamhi());
        assertNull(sistema.obtenerAlertaActivaDepartamento("Tacna"),
                "Un aviso vencido NO debe meter al departamento en la ColaPrioridad");

        // Verificar que se informa y se muestra como vencido
        assertTrue(evalTacna.tieneAvisoSenamhiVencido(), "La evaluación debe registrar que existe un aviso vencido");
        assertTrue(evalTacna.getMensajeAvisoSenamhiVencido().toUpperCase().contains("VENCIDO"),
                "El mensaje del aviso debe indicar claramente que está VENCIDO");
        assertTrue(evalTacna.getMensajeAvisoSenamhiVencido().contains("199"));
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    void testAdvertenciaCuandoModeloDaBajoConAvisoOficialRojo() {
        ConfiguracionRiesgo config = new ConfiguracionRiesgo();
        config.setEstadoEnfenActual(EstadoEnfen.NO_ACTIVO);
        CalculadorRiesgo calc = new CalculadorRiesgo(config);

        Zona moquegua = new Zona("Moquegua", "Moquegua", -17.1934, -70.9350, 1410, "Costa");
        Climatologia climMoquegua = new Climatologia("Moquegua", 11, 1.0, 0.5, 5.0, 9.0, 26.0, 1.4);
        UmbralLluvia umbralMoquegua = new UmbralLluvia("Moquegua", 2.5, 6.5, 10.0, 16.0);

        // Día seco en Moquegua -> el modelo calcula nivel BAJO
        ClimaDiario diaSeco = new ClimaDiario(LocalDate.of(2026, 11, 10), "Moquegua", 0.0, 25.5, 14.0, "OPEN_METEO");
        Alerta evalSinAviso = calc.evaluarRiesgoDiario(diaSeco, 0.0, climMoquegua, moquegua, umbralMoquegua);
        assertEquals(NivelRiesgo.BAJO, evalSinAviso.getNivelCalculadoSistema());
        assertFalse(evalSinAviso.tieneAdvertenciaDiscrepanciaSenamhi());

        // Registrar un aviso oficial ROJO (CRÍTICO) vigente para la macrozona SUR (que incluye a Moquegua)
        config.registrarAvisoSenamhi(AvisoSenamhi.porMacrozona(
                Macrozona.SUR, "310", NivelRiesgo.desdeTexto("Rojo"),
                LocalDate.of(2026, 11, 9), LocalDate.of(2026, 11, 12)
        ));

        Alerta evalConAvisoRojo = calc.evaluarRiesgoDiario(diaSeco, 0.0, climMoquegua, moquegua, umbralMoquegua);
        assertEquals(NivelRiesgo.BAJO, evalConAvisoRojo.getNivelCalculadoSistema(),
                "El nivel calculado por el modelo sigue siendo BAJO");
        assertEquals(NivelRiesgo.CRITICO, evalConAvisoRojo.getNivelRiesgo(),
                "El nivel final mostrado es CRÍTICO (Rojo) por el aviso oficial vigente");
        assertTrue(evalConAvisoRojo.tieneAdvertenciaDiscrepanciaSenamhi(),
                "Cuando el modelo da BAJO y hay aviso oficial Rojo o Naranja, debe activarse la advertencia");
        assertEquals(
                "El pronóstico del modelo no refleja el aviso oficial. Siga las indicaciones de Senamhi e INDECI.",
                evalConAvisoRojo.getMensajeAdvertenciaSenamhi()
        );
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    void testPisosAbsolutosDeLluviaDistintosPorMacrozonaYPersistencia(@TempDir Path dirTemp) {
        ConfiguracionRiesgo config = new ConfiguracionRiesgo();
        config.setEstadoEnfenActual(EstadoEnfen.NO_ACTIVO);

        // Verificar que existen pisos iniciales provisionales distintos por macrozona
        // (SUR: 8.0 / 18.0 / 30.0 mm; NORTE: 15.0 / 25.0 / 45.0 mm; AMAZONÍA: 25.0 / 45.0 / 80.0 mm)
        assertTrue(config.getLluvia24hMinimaAlto(Macrozona.SUR) < config.getLluvia24hMinimaAlto(Macrozona.NORTE));
        assertTrue(config.getLluvia24hMinimaAlto(Macrozona.NORTE) < config.getLluvia24hMinimaAlto(Macrozona.AMAZONIA));

        CalculadorRiesgo calc = new CalculadorRiesgo(config);
        // Climatología de época seca donde 20.0 mm en 24h y 35.0 mm en 72h producen un índice R > 75 (CRÍTICO bruto)
        Climatologia climSeca = new Climatologia("Ref", 8, 1.0, 0.8, 5.0, 8.0, 26.0, 1.2);
        Zona zonaSur = new Zona("Tacna", "Tacna", -18.0146, -70.2536, 562, "Costa");         // Macrozona SUR
        Zona zonaNorte = new Zona("Piura", "Piura", -5.1945, -80.6328, 36, "Costa");          // Macrozona NORTE
        Zona zonaAmazonia = new Zona("Loreto", "Iquitos", -3.7491, -73.2538, 104, "Selva");   // Macrozona AMAZONÍA

        // Con la misma lluvia (20.0 mm en 24h y 35.0 mm en 72h):
        // - En SUR (piso 24h crítico = 18.0, 72h crítico = 30.0): supera ambos pisos -> alcanza CRÍTICO
        // - En NORTE (piso 24h alto = 15.0, 24h crítico = 25.0): supera piso ALTO pero no CRÍTICO -> se limita a ALTO
        // - En AMAZONÍA (piso 24h alto = 25.0): no alcanza ni el piso ALTO -> se limita a MEDIO
        Alerta evalSur = calc.evaluarRiesgoDiario(
                new ClimaDiario(LocalDate.of(2026, 8, 15), "Tacna", 20.0, 30.5, 16.0, "TEST"),
                35.0, climSeca, zonaSur
        );
        Alerta evalNorte = calc.evaluarRiesgoDiario(
                new ClimaDiario(LocalDate.of(2026, 8, 15), "Piura", 20.0, 30.5, 16.0, "TEST"),
                35.0, climSeca, zonaNorte
        );
        Alerta evalAmazonia = calc.evaluarRiesgoDiario(
                new ClimaDiario(LocalDate.of(2026, 8, 15), "Loreto", 20.0, 30.5, 16.0, "TEST"),
                35.0, climSeca, zonaAmazonia
        );

        assertEquals(NivelRiesgo.CRITICO, evalSur.getNivelSinLimitacion());
        assertEquals(NivelRiesgo.CRITICO, evalSur.getNivelRiesgo(),
                "En la macrozona SUR, 20 mm en 24h y 35 mm en 72h superan los pisos regionales y mantienen CRÍTICO");
        assertFalse(evalSur.isLimitadoPorPisoAbsoluto());

        assertEquals(NivelRiesgo.CRITICO, evalNorte.getNivelSinLimitacion());
        assertEquals(NivelRiesgo.ALTO, evalNorte.getNivelRiesgo(),
                "En la macrozona NORTE, 20 mm supera el piso ALTO (15 mm) pero no el CRÍTICO (25 mm), limitándose a ALTO");
        assertTrue(evalNorte.isLimitadoPorPisoAbsoluto());

        assertEquals(NivelRiesgo.CRITICO, evalAmazonia.getNivelSinLimitacion());
        assertEquals(NivelRiesgo.MEDIO, evalAmazonia.getNivelRiesgo(),
                "En la macrozona AMAZONÍA, 20 mm es menor al piso ALTO (25 mm), limitándose a MEDIO");
        assertTrue(evalAmazonia.isLimitadoPorPisoAbsoluto());

        // Verificar edición y persistencia de pisos por macrozona en .properties
        Path rutaProps = dirTemp.resolve("config_pisos_macrozona.properties");
        config.setPisosLluviaMacrozona(Macrozona.CENTRO, 14.0, 28.0, 52.0);
        new CargadorConfiguracion().guardar(rutaProps.toString(), config);

        ConfiguracionRiesgo recargada = new CargadorConfiguracion().cargar(rutaProps.toString());
        assertEquals(14.0, recargada.getLluvia24hMinimaAlto(Macrozona.CENTRO), 0.001);
        assertEquals(28.0, recargada.getLluvia24hMinimaCritico(Macrozona.CENTRO), 0.001);
        assertEquals(52.0, recargada.getLluvia72hMinimaCritico(Macrozona.CENTRO), 0.001);
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    void testFechaFueraDeRangoMuestraDiaMasCercanoYAvisaSinCambiarEnSilencio() {
        SistemaAlertaNino sistema = crearSistemaConDatosDePrueba();

        // 1. Pedir una fecha posterior al rango de prueba (2026-03-11 a 2026-03-15)
        sistema.seleccionarFecha(LocalDate.of(2026, 11, 10));
        assertEquals(LocalDate.of(2026, 3, 15), sistema.getFechaSeleccionada());
        assertEquals("No hay datos para esa fecha; se muestra el día más cercano: 2026-03-15",
                sistema.getUltimoAvisoFechaFueraDeRango());

        // 2. Pedir una fecha anterior al rango de prueba
        sistema.seleccionarFecha(LocalDate.of(2026, 3, 1));
        assertEquals(LocalDate.of(2026, 3, 11), sistema.getFechaSeleccionada());
        assertEquals("No hay datos para esa fecha; se muestra el día más cercano: 2026-03-11",
                sistema.getUltimoAvisoFechaFueraDeRango());

        // 3. Pedir una fecha dentro del rango disponible -> sin aviso de fuera de rango
        sistema.seleccionarFecha(LocalDate.of(2026, 3, 13));
        assertEquals(LocalDate.of(2026, 3, 13), sistema.getFechaSeleccionada());
        assertEquals("", sistema.getUltimoAvisoFechaFueraDeRango());
    }
}
