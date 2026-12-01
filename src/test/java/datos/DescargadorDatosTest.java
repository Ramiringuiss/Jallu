package datos;

import logica.CalculadorRiesgo;
import logica.SistemaAlertaNino;
import modelo.ClimaDiario;
import modelo.Climatologia;
import modelo.ConfiguracionRiesgo;
import modelo.EstadoEnfen;
import modelo.FuenteDatos;
import modelo.NivelRiesgo;
import modelo.UmbralLluvia;
import modelo.Zona;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pruebas unitarias de la Fase 3 y sus correcciones de robustez y calibración (sin conexión a internet,
 * con límite estricto de 5 segundos por prueba):
 * 1. Parser de la respuesta JSON de Open-Meteo usando los archivos en src/test/resources.
 * 2. Manejo estricto de valores null (omitir el día sin convertirlo a 0).
 * 3. Cálculo de climatología con valores conocidos y regla de días lluviosos (>= umbral_dia_lluvioso).
 * 4. Regla en CalculadorRiesgo: puntaje de lluvia 0 si precip_mm < umbral_dia_lluvioso.
 * 5. Unión correcta de los 7 tramos históricos de 5 años (1995-1999 ... 2025) y timeout de 60 s.
 * 6. Manejo de HTTP 429 con espera y reintento (hasta 4 reintentos) y diferenciación de mensajes
 *    ("sin conexión a internet", "límite de uso del servidor (429)", "tiempo de espera agotado").
 * 7. Detención inmediata ante HTTP 429 persistente tras los 4 reintentos conservando lo ya guardado,
 *    y reanudación posterior saltando los departamentos ya guardados en disco.
 * 8. Fallo parcial (no-429) que continúa con los demás departamentos sin perder lo descargado
 *    ni volver al modo Ejemplo mientras existan datos reales parciales.
 * 9. Generación de datos/umbrales_lluvia.csv (P50, P90, P95, P99) desde datos/cache_historial
 *    sin descargar de nuevo y sin tocar climatologia.csv.
 */
@Timeout(value = 5, unit = TimeUnit.SECONDS)
public class DescargadorDatosTest {

    private ConfiguracionRiesgo crearConfiguracionPrueba() {
        return new ConfiguracionRiesgo(
                0.50, 0.30, 0.20,
                25, 50, 75,
                1.00, 1.10, 1.25,
                EstadoEnfen.ALERTA,
                NivelRiesgo.MEDIO,
                1.0, 10, 5.0, 10.0,
                "Comunicado ENFEN N° 19-2026 (verificar en enfen.imarpe.gob.pe)",
                "2026-11-01",
                "Sin actualizar"
        );
    }

    private void limpiarDirectorioCachePrueba(Path dir) throws IOException {
        if (Files.exists(dir)) {
            File[] archivos = dir.toFile().listFiles();
            if (archivos != null) {
                for (File f : archivos) {
                    f.delete();
                }
            }
            Files.deleteIfExists(dir);
        }
    }

    private byte[] respaldarArchivoSiExiste(Path path) throws IOException {
        if (Files.exists(path)) {
            return Files.readAllBytes(path);
        }
        return null;
    }

    private void restaurarArchivoRespaldado(Path path, byte[] contenidoPrevio) throws IOException {
        if (contenidoPrevio != null) {
            Files.write(path, contenidoPrevio);
        } else {
            Files.deleteIfExists(path);
        }
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    public void probarParserRespuestaJsonYOmisionDeValoresNull() throws IOException {
        String jsonPronostico = Files.readString(
                Path.of("src/test/resources/open_meteo_pronostico_ejemplo.json"),
                StandardCharsets.UTF_8
        );

        DescargadorDatos descargador = new DescargadorDatos(url -> jsonPronostico, crearConfiguracionPrueba());
        ArrayList<ClimaDiario> registros = descargador.parsearRespuestaDiariaJson(
                jsonPronostico, "Piura", DescargadorDatos.FUENTE_OPEN_METEO
        );

        // El JSON tiene 6 fechas, pero 2026-11-10 tiene precipitation_sum=null y 2026-11-11 tiene temperature_2m_max=null.
        // Ninguno de los dos debe convertirse en 0; ambos días deben omitirse, quedando exactamente 4 días válidos.
        assertEquals(4, registros.size(), "Deben omitirse los 2 días con valores null sin convertirlos en 0");

        assertEquals(LocalDate.of(2026, 11, 8), registros.get(0).getFecha());
        assertEquals(0.4, registros.get(0).getPrecipMm(), 0.001);

        assertEquals(LocalDate.of(2026, 11, 9), registros.get(1).getFecha());
        assertEquals(12.5, registros.get(1).getPrecipMm(), 0.001);

        assertEquals(LocalDate.of(2026, 11, 12), registros.get(2).getFecha());
        assertEquals(82.3, registros.get(2).getPrecipMm(), 0.001);

        assertEquals(LocalDate.of(2026, 11, 13), registros.get(3).getFecha());
        assertEquals(18.0, registros.get(3).getPrecipMm(), 0.001);
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    public void probarCalculoDeClimatologiaConValoresConocidosYReglaDiasLluviosos() throws IOException {
        String jsonHistorial = Files.readString(
                Path.of("src/test/resources/open_meteo_historial_ejemplo.json"),
                StandardCharsets.UTF_8
        );

        ConfiguracionRiesgo config = crearConfiguracionPrueba();
        DescargadorDatos descargador = new DescargadorDatos(url -> jsonHistorial, config);

        ArrayList<ClimaDiario> serie = descargador.parsearRespuestaDiariaJson(
                jsonHistorial, "Piura", DescargadorDatos.FUENTE_OPEN_METEO
        );
        assertEquals(15, serie.size());

        ArrayList<Climatologia> climatologias = descargador.calcularClimatologiaDepartamento("Piura", serie);
        assertEquals(12, climatologias.size());

        Climatologia marzo = climatologias.get(2); // índice 2 = mes 3
        assertEquals(3, marzo.getMes());
        assertEquals(9.21, marzo.getPrecipMedia(), 0.05);
        assertEquals(18.20, marzo.getP90(), 0.05, "P90 debe calcularse solo sobre los 10 días lluviosos (>= 1.0 mm)");
        assertEquals(19.10, marzo.getP95(), 0.05, "P95 debe calcularse solo sobre los 10 días lluviosos (>= 1.0 mm)");

        Climatologia julio = climatologias.get(6); // índice 6 = mes 7
        assertEquals(7, julio.getMes());
        assertTrue(julio.getP90() >= 16.0, "Julio con < 10 días lluviosos debe tomar el percentil anual y no distorsionarse");
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    public void probarReglaUmbralDiaLluviosoEnCalculadorRiesgo() {
        ConfiguracionRiesgo config = crearConfiguracionPrueba();
        config.setUmbralDiaLluvioso(1.0);
        CalculadorRiesgo calculador = new CalculadorRiesgo(config);

        Climatologia climDesertico = new Climatologia("Ica", 3, 0.4, 0.3, 5.0, 10.0, 29.0, 1.5);

        assertEquals(0.0, calculador.normalizarP24(0.8, climDesertico), 0.0001,
                "Una llovizna menor a umbral_dia_lluvioso (1.0 mm) debe tener puntaje de lluvia 0");
        assertEquals(0.0, calculador.normalizarP24(0.0, climDesertico), 0.0001);
        assertTrue(calculador.normalizarP24(1.5, climDesertico) > 0.0);

        config.setUmbralDiaLluvioso(2.0);
        assertEquals(0.0, calculador.normalizarP24(1.5, climDesertico), 0.0001);
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    public void probarUnionCorrectaDeTramosHistoricosDe5AniosYTimeout60s() throws Exception {
        ArrayList<String> urlsSolicitadas = new ArrayList<>();
        ArrayList<Duration> timeoutsRecibidos = new ArrayList<>();

        ClienteHttp clientePorTramos = new ClienteHttp() {
            @Override
            public String obtener(String url) {
                return obtener(url, ClienteHttpJava.TIMEOUT_PRONOSTICO_20S);
            }

            @Override
            public String obtener(String url, Duration timeout) {
                urlsSolicitadas.add(url);
                timeoutsRecibidos.add(timeout);
                // Extraer el año de start_date=YYYY-01-01 para devolver 2 fechas únicas de ese tramo
                int idx = url.indexOf("start_date=");
                String anioInicio = url.substring(idx + 11, idx + 15);
                return """
                        {
                          "daily": {
                            "time": ["%s-03-01", "%s-03-02"],
                            "precipitation_sum": [12.0, 24.0],
                            "temperature_2m_max": [32.0, 33.0],
                            "temperature_2m_min": [22.0, 23.0]
                          }
                        }
                        """.formatted(anioInicio, anioInicio);
            }
        };

        DescargadorDatos descargador = new DescargadorDatos(clientePorTramos, crearConfiguracionPrueba());
        descargador.configurarTiemposHistorial(0L, 0L, 0L, 4);

        Zona piura = new Zona("Piura", "Piura", -5.1945, -80.6328, "Costa");
        ArrayList<ClimaDiario> unidos = descargador.descargarHistorialDepartamentoPorTramos(piura, null);

        // Son 7 tramos de 5 años (1995-1999, 2000-2004, 2005-2009, 2010-2014, 2015-2019, 2020-2024, 2025-2025)
        assertEquals(7, urlsSolicitadas.size(), "Debe partir la descarga histórica en 7 tramos de 5 años");
        assertTrue(urlsSolicitadas.get(0).contains("start_date=1995-01-01&end_date=1999-12-31"));
        assertTrue(urlsSolicitadas.get(1).contains("start_date=2000-01-01&end_date=2004-12-31"));
        assertTrue(urlsSolicitadas.get(5).contains("start_date=2020-01-01&end_date=2024-12-31"));
        assertTrue(urlsSolicitadas.get(6).contains("start_date=2025-01-01&end_date=2025-12-31"));

        // Verificar que todas las peticiones históricas usaron el timeout de 60 segundos
        for (Duration d : timeoutsRecibidos) {
            assertEquals(Duration.ofSeconds(60), d, "El timeout de las peticiones históricas debe ser de 60 s");
        }

        // Cada uno de los 7 tramos devolvió 2 días únicos -> 14 días unidos en orden cronológico
        assertEquals(14, unidos.size());
        assertEquals(LocalDate.of(1995, 3, 1), unidos.get(0).getFecha());
        assertEquals(LocalDate.of(2025, 3, 2), unidos.get(13).getFecha());
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    public void probar429ConReintentoYMensajesDiferenciados() throws Exception {
        String jsonHistorial = Files.readString(
                Path.of("src/test/resources/open_meteo_historial_ejemplo.json"),
                StandardCharsets.UTF_8
        );

        AtomicInteger contadorIntentosPrimerTramo = new AtomicInteger(0);
        ClienteHttp clienteCon429Temporal = url -> {
            if (url.contains("start_date=1995-01-01")) {
                int intento = contadorIntentosPrimerTramo.incrementAndGet();
                if (intento <= 2) {
                    throw new ExcepcionHttpOpenMeteo(
                            ExcepcionHttpOpenMeteo.TipoError.LIMITE_USO_429,
                            429,
                            "{\"error\":true,\"reason\":\"Minutely API request limit exceeded. Please try again in one minute.\"}",
                            "Minutely API request limit exceeded. Please try again in one minute.",
                            0L,
                            "Límite de uso del servidor (429)"
                    );
                }
            }
            return jsonHistorial;
        };

        DescargadorDatos descargador = new DescargadorDatos(clienteCon429Temporal, crearConfiguracionPrueba());
        descargador.configurarTiemposHistorial(0L, 0L, 0L, 4);

        Zona piura = new Zona("Piura", "Piura", -5.1945, -80.6328, "Costa");
        ArrayList<ClimaDiario> registros = descargador.descargarHistorialDepartamentoPorTramos(piura, null);

        assertEquals(3, contadorIntentosPrimerTramo.get(),
                "Debe haber fallado 2 veces con HTTP 429 y tenido éxito en el 3er intento");
        assertFalse(registros.isEmpty());

        // Verificar diferenciación explícita de los 3 mensajes de error requeridos
        ExcepcionHttpOpenMeteo err429 = new ExcepcionHttpOpenMeteo(
                ExcepcionHttpOpenMeteo.TipoError.LIMITE_USO_429, 429,
                "{\"error\":true,\"reason\":\"Hourly API request limit exceeded\"}",
                "Hourly API request limit exceeded", 60L, "429"
        );
        ExcepcionHttpOpenMeteo errTimeout = new ExcepcionHttpOpenMeteo(
                ExcepcionHttpOpenMeteo.TipoError.TIEMPO_ESPERA_AGOTADO, 0, "", "Timeout 60s", 0L, "Timeout"
        );
        ExcepcionHttpOpenMeteo errSinConexion = new ExcepcionHttpOpenMeteo(
                ExcepcionHttpOpenMeteo.TipoError.SIN_CONEXION, 0, "", "Host desconocido", 0L, "Sin red"
        );

        String msg429 = DescargadorDatos.formatearMotivoParaUsuario(err429);
        String msgTimeout = DescargadorDatos.formatearMotivoParaUsuario(errTimeout);
        String msgSinConexion = DescargadorDatos.formatearMotivoParaUsuario(errSinConexion);

        assertTrue(msg429.contains("límite de uso del servidor (429)"));
        assertTrue(msg429.contains("Hourly API request limit exceeded"));
        assertTrue(msgTimeout.contains("tiempo de espera agotado"));
        assertTrue(msgSinConexion.contains("sin conexión a internet"));
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    public void probar429PersistenteDetieneDescargaConservaGuardadoYReanudacionSaltaCompletados() throws Exception {
        String jsonHistorial = Files.readString(
                Path.of("src/test/resources/open_meteo_historial_ejemplo.json"),
                StandardCharsets.UTF_8
        );

        Path dirCacheTemp = Path.of("datos/cache_historial_test_429");
        Path csvClimatologiaTemp = dirCacheTemp.resolve("climatologia_test_429.csv");
        limpiarDirectorioCachePrueba(dirCacheTemp);

        try {
            ArrayList<Zona> tresZonas = new ArrayList<>();
            tresZonas.add(new Zona("Piura", "Piura", -5.1945, -80.6328, "Costa"));
            tresZonas.add(new Zona("Lambayeque", "Chiclayo", -6.7714, -79.8409, "Costa"));
            tresZonas.add(new Zona("La Libertad", "Trujillo", -8.1160, -79.0300, "Costa"));

            AtomicInteger peticionesLambayeque = new AtomicInteger(0);
            AtomicInteger peticionesLaLibertad = new AtomicInteger(0);

            // Primera ejecución: Piura descarga bien, Lambayeque da HTTP 429 persistente en todos los reintentos
            ClienteHttp cliente429EnLambayeque = url -> {
                if (url.contains("-6.7714")) { // Lambayeque
                    peticionesLambayeque.incrementAndGet();
                    throw new ExcepcionHttpOpenMeteo(
                            ExcepcionHttpOpenMeteo.TipoError.LIMITE_USO_429,
                            429,
                            "{\"error\":true,\"reason\":\"Minutely API request limit exceeded\"}",
                            "Minutely API request limit exceeded",
                            0L,
                            "HTTP 429"
                    );
                }
                if (url.contains("-8.1160")) { // La Libertad
                    peticionesLaLibertad.incrementAndGet();
                }
                return jsonHistorial;
            };

            DescargadorDatos descargador1 = new DescargadorDatos(cliente429EnLambayeque, crearConfiguracionPrueba());
            descargador1.setCarpetaCacheHistorial(dirCacheTemp.toString());
            descargador1.configurarTiemposHistorial(0L, 0L, 0L, 4);

            DescargadorDatos.ResultadoDescargaClimatologia res1 =
                    descargador1.descargarYCalcularClimatologiaConReanudacion(
                            tresZonas, csvClimatologiaTemp.toString(), null, null
                    );

            // 1 intento inicial + 4 reintentos = 5 intentos en Lambayeque, y luego detiene TODA la descarga (0 a La Libertad)
            assertEquals(5, peticionesLambayeque.get(), "Debe intentar 1 vez + 4 reintentos ante 429 antes de detener");
            assertEquals(0, peticionesLaLibertad.get(), "Tras los 4 reintentos fallidos con 429 debe detener toda la descarga");
            assertTrue(res1.isDetenidoPorLimite429());
            assertEquals(1, res1.getDepartamentosCompletados().size());
            assertEquals("Piura", res1.getDepartamentosCompletados().get(0));
            assertEquals(2, res1.getDepartamentosFaltantes().size());
            assertTrue(res1.getMensajeResumenUsuario().startsWith(DescargadorDatos.MENSAJE_LIMITE_429_PERSISTENTE));
            assertTrue(Files.exists(descargador1.obtenerRutaCacheDepartamento("Piura")),
                    "El avance de Piura debe haber quedado guardado en disco inmediatamente");
            assertTrue(Files.exists(csvClimatologiaTemp));

            // Segunda ejecución (Reanudación): debe omitir Piura (ya guardado en caché) y descargar solo Lambayeque y La Libertad
            AtomicInteger peticionesPiuraEnReanudacion = new AtomicInteger(0);
            ClienteHttp clienteReanudacionExitosa = url -> {
                if (url.contains("-5.1945")) { // Piura
                    peticionesPiuraEnReanudacion.incrementAndGet();
                }
                return jsonHistorial;
            };

            DescargadorDatos descargador2 = new DescargadorDatos(clienteReanudacionExitosa, crearConfiguracionPrueba());
            descargador2.setCarpetaCacheHistorial(dirCacheTemp.toString());
            descargador2.configurarTiemposHistorial(0L, 0L, 0L, 4);

            DescargadorDatos.ResultadoDescargaClimatologia res2 =
                    descargador2.descargarYCalcularClimatologiaConReanudacion(
                            tresZonas, csvClimatologiaTemp.toString(), null, null
                    );

            assertEquals(0, peticionesPiuraEnReanudacion.get(),
                    "Al reanudar debe omitir los departamentos ya guardados en disco (Piura)");
            assertTrue(res2.estaCompleta());
            assertEquals(3, res2.getDepartamentosCompletados().size());
            assertTrue(res2.getDepartamentosFaltantes().isEmpty());
            assertEquals(36, res2.getClimatologiasGuardadas().size());
        } finally {
            limpiarDirectorioCachePrueba(dirCacheTemp);
        }
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    public void probarFalloParcialContinuaConDemasDepartamentosSinVolverAModoEjemplo() throws Exception {
        String jsonHistorial = Files.readString(
                Path.of("src/test/resources/open_meteo_historial_ejemplo.json"),
                StandardCharsets.UTF_8
        );

        Path dirCacheTemp = Path.of("datos/cache_historial_test_parcial");
        Path pathClimaDiarioReal = Path.of(GeneradorDatosEjemplo.RUTA_CLIMA_DIARIO_ESTANDAR);
        Path pathClimatologiaReal = Path.of(GeneradorDatosEjemplo.RUTA_CLIMATOLOGIA_ESTANDAR);
        Path pathUmbralesReal = Path.of(GeneradorDatosEjemplo.RUTA_UMBRALES_LLUVIA_ESTANDAR);

        byte[] backupClimaDiario = respaldarArchivoSiExiste(pathClimaDiarioReal);
        byte[] backupClimatologia = respaldarArchivoSiExiste(pathClimatologiaReal);
        byte[] backupUmbrales = respaldarArchivoSiExiste(pathUmbralesReal);

        limpiarDirectorioCachePrueba(dirCacheTemp);
        Files.deleteIfExists(pathClimaDiarioReal);
        Files.deleteIfExists(pathClimatologiaReal);

        try {
            SistemaAlertaNino sistema = new SistemaAlertaNino();
            sistema.setCarpetaCacheHistorial(dirCacheTemp.toString());

            LectorCSV lector = new LectorCSV();
            ArrayList<Zona> todasZonas = lector.leerZonas(GeneradorDatosEjemplo.RUTA_ZONAS_ESTANDAR);
            DescargadorDatos prep = new DescargadorDatos(url -> jsonHistorial, crearConfiguracionPrueba());
            prep.setCarpetaCacheHistorial(dirCacheTemp.toString());
            for (Zona z : todasZonas) {
                if (!z.getDepartamento().equalsIgnoreCase("La Libertad")
                        && !z.getDepartamento().equalsIgnoreCase("Lima")) {
                    ArrayList<Climatologia> c = prep.calcularClimatologiaDepartamento(
                            z.getDepartamento(),
                            prep.parsearRespuestaDiariaJson(jsonHistorial, z.getDepartamento(), DescargadorDatos.FUENTE_OPEN_METEO)
                    );
                    prep.guardarClimatologiaCsv(prep.obtenerRutaCacheDepartamento(z.getDepartamento()).toString(), c);
                }
            }

            ClienteHttp clienteFalloEnLaLibertad = url -> {
                if (url.contains("-8.1160")) { // La Libertad falla por timeout
                    throw new ExcepcionHttpOpenMeteo(
                            ExcepcionHttpOpenMeteo.TipoError.TIEMPO_ESPERA_AGOTADO,
                            0, "", "Request timed out after 60s", 0L,
                            "Tiempo de espera agotado en La Libertad"
                    );
                }
                return jsonHistorial;
            };

            boolean completa = sistema.recalcularClimatologiaDesdeOpenMeteo(
                    clienteFalloEnLaLibertad, null, null, 0L, 0L, 0L, 1
            );

            assertFalse(completa, "Al fallar La Libertad, la climatología queda incompleta");
            assertTrue(sistema.tieneClimatologiaIncompleta(), "Debe reportar climatología incompleta para habilitar 'Reintentar faltantes'");
            assertEquals(FuenteDatos.REALES, sistema.getFuenteDatosActual(),
                    "No debe cambiar al modo Ejemplo mientras haya datos reales parciales guardados");

            DescargadorDatos.ResultadoDescargaClimatologia res = sistema.getUltimoResultadoClimatologia();
            assertNotNull(res);
            assertEquals(24, res.getDepartamentosCompletados().size(),
                    "Debe haber terminado los demás departamentos (incluyendo Lima después de La Libertad)");
            assertEquals(1, res.getDepartamentosFaltantes().size());
            assertEquals("La Libertad", res.getDepartamentosFaltantes().get(0));
            assertTrue(sistema.getUltimoMensajeEstadoDatos().contains("24 de 25 completados"));
            assertTrue(sistema.getUltimoMensajeEstadoDatos().contains("tiempo de espera agotado"));
            assertTrue(sistema.getUltimoMensajeEstadoDatos().contains("La Libertad"));

        } finally {
            limpiarDirectorioCachePrueba(dirCacheTemp);
            restaurarArchivoRespaldado(pathClimaDiarioReal, backupClimaDiario);
            restaurarArchivoRespaldado(pathClimatologiaReal, backupClimatologia);
            restaurarArchivoRespaldado(pathUmbralesReal, backupUmbrales);
        }
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    public void probarDescargaConClienteFalsoYFallbackSinInternet() throws IOException {
        String jsonPronostico = Files.readString(
                Path.of("src/test/resources/open_meteo_pronostico_ejemplo.json"),
                StandardCharsets.UTF_8
        );

        Path pathClimaDiarioReal = Path.of(GeneradorDatosEjemplo.RUTA_CLIMA_DIARIO_ESTANDAR);
        Path pathClimatologiaReal = Path.of(GeneradorDatosEjemplo.RUTA_CLIMATOLOGIA_ESTANDAR);
        Path pathUmbralesReal = Path.of(GeneradorDatosEjemplo.RUTA_UMBRALES_LLUVIA_ESTANDAR);

        byte[] backupClimaDiario = respaldarArchivoSiExiste(pathClimaDiarioReal);
        byte[] backupClimatologia = respaldarArchivoSiExiste(pathClimatologiaReal);
        byte[] backupUmbrales = respaldarArchivoSiExiste(pathUmbralesReal);

        Files.deleteIfExists(pathClimaDiarioReal);
        Files.deleteIfExists(pathClimatologiaReal);

        try {
            SistemaAlertaNino sistema = new SistemaAlertaNino();

            // Caso 1: ClienteHttp falso que simula falla total de internet cuando NO hay CSV reales previos
            ClienteHttp clienteSinInternet = url -> {
                throw new IOException("Sin conexión a internet simulada");
            };
            boolean exitoSinRed = sistema.actualizarPronosticoDesdeOpenMeteo(clienteSinInternet, null, null, 0L, 0L, 1);
            assertFalse(exitoSinRed);
            assertEquals(FuenteDatos.EJEMPLO, sistema.getFuenteDatosActual(),
                    "Si falla internet y no hay CSV reales previos, debe volver limpiamente a DATOS DE EJEMPLO");
            assertTrue(sistema.getUltimoMensajeEstadoDatos().contains("sin conexión a internet"));
            assertTrue(sistema.getUltimoMensajeEstadoDatos().contains("DATOS DE EJEMPLO"));

            // Caso 2: ClienteHttp falso que devuelve el JSON de ejemplo para los 25 departamentos (pausa 0 ms)
            ClienteHttp clienteExitosoFalso = url -> jsonPronostico;
            boolean exitoConClienteFalso = sistema.actualizarPronosticoDesdeOpenMeteo(clienteExitosoFalso, null, null, 0L, 0L, 1);
            assertTrue(exitoConClienteFalso);
            assertEquals(FuenteDatos.REALES, sistema.getFuenteDatosActual(),
                    "Tras descargar con éxito, la fuente activa debe pasar a REALES");
            assertTrue(sistema.existenCsvRealesGuardados());

            // Caso 3: Ahora que YA existen CSV reales guardados en disco, si vuelve a fallar internet,
            // el fallback debe conservar los CSV REALES guardados sin mezclar con ejemplo
            boolean segundoIntentoSinRed = sistema.actualizarPronosticoDesdeOpenMeteo(clienteSinInternet, null, null, 0L, 0L, 1);
            assertFalse(segundoIntentoSinRed);
            assertEquals(FuenteDatos.REALES, sistema.getFuenteDatosActual(),
                    "Si falla internet pero ya existen CSV reales guardados, debe usar los CSV reales guardados");
        } finally {
            restaurarArchivoRespaldado(pathClimaDiarioReal, backupClimaDiario);
            restaurarArchivoRespaldado(pathClimatologiaReal, backupClimatologia);
            restaurarArchivoRespaldado(pathUmbralesReal, backupUmbrales);
        }
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    public void probarGeneracionDeUmbralesDesdeCacheHistorialSinDescargarSinTocarClimatologia() throws IOException {
        Path dirCacheTemp = Path.of("datos/cache_historial_test_umbrales");
        Path archivoUmbralesTemp = dirCacheTemp.resolve("umbrales_lluvia_generado.csv");
        limpiarDirectorioCachePrueba(dirCacheTemp);
        Files.createDirectories(dirCacheTemp);

        try {
            ConfiguracionRiesgo config = crearConfiguracionPrueba();
            // ClienteHttp que falla si se intenta cualquier conexión a internet
            ClienteHttp clienteProhibido = url -> {
                throw new AssertionError("No debe realizarse ninguna petición HTTP al generar umbrales desde cache_historial");
            };
            DescargadorDatos descargador = new DescargadorDatos(clienteProhibido, config);
            descargador.setCarpetaCacheHistorial(dirCacheTemp.toString());

            // Guardar en la caché un historial diario para Piura con días lluviosos conocidos
            ArrayList<ClimaDiario> historialPiura = new ArrayList<>();
            LocalDate base = LocalDate.of(2020, 2, 1);
            for (int k = 1; k <= 21; k++) {
                historialPiura.add(new ClimaDiario(base.plusDays(k), "Piura", k * 2.0, 32.0, 22.0, "ERA5"));
            }
            descargador.guardarHistorialDiarioCacheDepartamento("Piura", historialPiura);

            ArrayList<Zona> zonas = new ArrayList<>();
            zonas.add(new Zona("Piura", "Piura", -5.1945, -80.6328, "Costa"));

            ArrayList<UmbralLluvia> umbrales = descargador.generarUmbralesDesdeCacheHistorial(
                    zonas, archivoUmbralesTemp.toString()
            );

            assertEquals(1, umbrales.size());
            UmbralLluvia uPiura = umbrales.get(0);
            assertEquals("Piura", uPiura.getDepartamento());
            // En [2.0, 4.0, ..., 42.0] (21 días lluviosos, índices 0..20):
            // P50 (índice 10) = 22.0 mm | P90 (índice 18) = 38.0 mm | P95 (índice 19) = 40.0 mm | P99 (pos 19.8) = 41.6 mm
            assertEquals(22.0, uPiura.getP50(), 0.01);
            assertEquals(38.0, uPiura.getP90(), 0.01);
            assertEquals(40.0, uPiura.getP95(), 0.01);
            assertEquals(41.6, uPiura.getP99(), 0.01);
            assertTrue(Files.exists(archivoUmbralesTemp));
        } finally {
            limpiarDirectorioCachePrueba(dirCacheTemp);
        }
    }
}
