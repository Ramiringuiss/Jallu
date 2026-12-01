package web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import datos.ClienteHttp;
import datos.LectorCSV;
import datos.LectorGeoJson;
import io.javalin.Javalin;
import logica.SistemaAlertaNino;
import modelo.Zona;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ServidorWebTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static Javalin app;
    private static String baseUrl;
    private static HttpClient http;

    @BeforeAll
    static void iniciarServidor() {
        ServidorWeb servidor = new ServidorWeb();
        app = servidor.crearAplicacion();
        app.start(0);
        baseUrl = "http://localhost:" + app.port();
        http = HttpClient.newHttpClient();
    }

    @AfterAll
    static void detenerServidor() {
        if (app != null) {
            app.stop();
        }
    }

    @Test
    void testResolverPuerto() {
        assertEquals(7070, ServidorWeb.resolverPuerto(null));
        assertEquals(7070, ServidorWeb.resolverPuerto(""));
        assertEquals(7070, ServidorWeb.resolverPuerto("no_num"));
        assertEquals(8080, ServidorWeb.resolverPuerto("8080"));
    }

    @Test
    void testArchivosEstaticosPublic() throws Exception {
        HttpResponse<String> resp = get("/");
        assertEquals(200, resp.statusCode());
        assertTrue(resp.body().contains("JALLU"));
        assertTrue(resp.body().contains("leaflet"));
        assertTrue(resp.body().contains("btn-actualizar"));
        assertTrue(resp.body().contains("input-buscar-depto"));

        HttpResponse<String> css = get("/styles.css");
        assertEquals(200, css.statusCode());
        assertTrue(css.body().contains(".mapa-peru"));
        assertTrue(css.body().contains(".spinner"));

        HttpResponse<String> js = get("/app.js");
        assertEquals(200, js.statusCode());
        assertTrue(js.body().contains("navigator.geolocation.getCurrentPosition"));
        assertTrue(js.body().contains("/api/actualizar"));
        assertTrue(js.body().contains("/api/estado"));
        assertTrue(js.body().contains("Ver datos técnicos (SENAMHI / Climatología)"));
    }

    @Test
    void testEndpointEstadoInicial() throws Exception {
        HttpResponse<String> resp = get("/api/estado");
        assertEquals(200, resp.statusCode());
        assertTrue(resp.headers().firstValue("Cache-Control").orElse("").contains("no-store"));
        JsonNode json = MAPPER.readTree(resp.body());
        assertTrue(json.has("actualizando"));
        assertTrue(json.has("ultimaActualizacion"));
        assertTrue(json.has("usandoEjemplo"));
        assertFalse(json.get("actualizando").asBoolean());
        assertTrue(json.get("usandoEjemplo").asBoolean());
    }

    @Test
    void testEndpointGeoJson() throws Exception {
        HttpResponse<String> resp = get("/api/geojson");
        assertEquals(200, resp.statusCode());
        JsonNode json = MAPPER.readTree(resp.body());
        assertEquals("FeatureCollection", json.get("type").asText());
        assertEquals(25, json.get("features").size());
    }

    @Test
    void testEndpointAlertas() throws Exception {
        HttpResponse<String> resp = get("/api/alertas");
        assertEquals(200, resp.statusCode());
        JsonNode json = MAPPER.readTree(resp.body());
        assertTrue(json.has("fechaEvaluada"));
        assertTrue(json.has("alertasActivas"));
        assertTrue(json.has("evaluaciones"));
        assertEquals(25, json.get("evaluaciones").size());
        assertTrue(json.get("alertasActivas").size() > 0);
    }

    @Test
    void testEndpointPronosticoDepartamento() throws Exception {
        HttpResponse<String> resp = get("/api/pronostico/Piura");
        assertEquals(200, resp.statusCode());
        JsonNode json = MAPPER.readTree(resp.body());
        assertEquals("Piura", json.get("departamento").asText());
        assertTrue(json.has("alertaActual"));
        assertTrue(json.has("climatologiaMesActual"));
        assertEquals(12, json.get("climatologiaMensual").size());
        assertTrue(json.get("pronosticoDiario").size() > 0);

        HttpResponse<String> respEspacio = get("/api/pronostico/La%20Libertad");
        assertEquals(200, respEspacio.statusCode());
        assertEquals("La Libertad", MAPPER.readTree(respEspacio.body()).get("departamento").asText());

        HttpResponse<String> resp404 = get("/api/pronostico/Inexistente");
        assertEquals(404, resp404.statusCode());
    }

    @Test
    void testEndpointUbicacionHaversine() throws Exception {
        HttpResponse<String> resp = get("/api/ubicacion?lat=-5.195&lon=-80.633");
        assertEquals(200, resp.statusCode());
        JsonNode json = MAPPER.readTree(resp.body());
        assertEquals("Piura", json.get("departamento").asText());
        assertTrue(json.get("distanciaKm").asDouble() < 1.0);
        assertTrue(json.has("alertaActual"));
        assertTrue(json.has("pronosticoDiario"));

        HttpResponse<String> respBad = get("/api/ubicacion?lat=abc&lon=-77");
        assertEquals(400, respBad.statusCode());
    }

    @Test
    void testEndpointActualizarAsincronoExitoYCache10Minutos(@TempDir Path tempDir) throws Exception {
        String jsonEjemplo = Files.readString(
                Path.of("src/test/resources/open_meteo_pronostico_ejemplo.json"),
                StandardCharsets.UTF_8
        );
        ClienteHttp clienteSimulado = url -> jsonEjemplo;
        List<Zona> zonas = new LectorCSV().leerZonas("datos/zonas.csv");
        Path destinoClima = tempDir.resolve("clima_diario_temp.csv");
        Path destinoConfig = tempDir.resolve("config_temp.properties");

        ServidorWeb srv = new ServidorWeb(
                new SistemaAlertaNino(),
                zonas,
                Path.of(LectorGeoJson.RUTA_GEOJSON_PERU),
                clienteSimulado,
                destinoClima.toString(),
                destinoConfig.toString(),
                0L,
                0L,
                1
        );
        Javalin srvApp = srv.crearAplicacion();
        srvApp.start(0);
        try {
            String urlBase = "http://localhost:" + srvApp.port();
            HttpRequest postReq = HttpRequest.newBuilder()
                    .uri(URI.create(urlBase + "/api/actualizar"))
                    .POST(HttpRequest.BodyPublishers.noBody())
                    .build();
            HttpResponse<String> resp = http.send(postReq, HttpResponse.BodyHandlers.ofString());
            assertEquals(202, resp.statusCode());

            JsonNode inicioJson = MAPPER.readTree(resp.body());
            assertTrue(inicioJson.get("iniciado").asBoolean());

            JsonNode estadoFinal = esperarFinActualizacion(urlBase);
            assertFalse(estadoFinal.get("actualizando").asBoolean());
            assertFalse(estadoFinal.get("usandoEjemplo").asBoolean());
            assertTrue(Files.exists(destinoClima));

            HttpRequest getAlertas = HttpRequest.newBuilder()
                    .uri(URI.create(urlBase + "/api/alertas"))
                    .GET()
                    .build();
            JsonNode alertasJson = MAPPER.readTree(http.send(getAlertas, HttpResponse.BodyHandlers.ofString()).body());
            assertEquals("REALES", alertasJson.get("fuenteDatos").asText());

            // Segunda llamada antes de 10 minutos responde inmediato 200 sin relanzar descarga
            HttpResponse<String> respReciente = http.send(postReq, HttpResponse.BodyHandlers.ofString());
            assertEquals(200, respReciente.statusCode());
            assertFalse(MAPPER.readTree(respReciente.body()).get("iniciado").asBoolean());
        } finally {
            srvApp.stop();
        }
    }

    @Test
    void testEndpointActualizarErrorRedMantieneDatosValidos(@TempDir Path tempDir) throws Exception {
        ClienteHttp clienteFallido = url -> {
            throw new IOException("sin conexión de prueba");
        };
        List<Zona> zonas = new LectorCSV().leerZonas("datos/zonas.csv");
        ServidorWeb srv = new ServidorWeb(
                new SistemaAlertaNino(),
                zonas,
                Path.of(LectorGeoJson.RUTA_GEOJSON_PERU),
                clienteFallido,
                tempDir.resolve("clima_fallo.csv").toString(),
                tempDir.resolve("config_fallo.properties").toString(),
                0L,
                0L,
                1
        );
        Javalin srvApp = srv.crearAplicacion();
        srvApp.start(0);
        try {
            String urlBase = "http://localhost:" + srvApp.port();
            HttpRequest postReq = HttpRequest.newBuilder()
                    .uri(URI.create(urlBase + "/api/actualizar"))
                    .POST(HttpRequest.BodyPublishers.noBody())
                    .build();
            HttpResponse<String> resp = http.send(postReq, HttpResponse.BodyHandlers.ofString());
            assertEquals(202, resp.statusCode());

            JsonNode estadoFinal = esperarFinActualizacion(urlBase);
            assertFalse(estadoFinal.get("actualizando").asBoolean());
            assertTrue(estadoFinal.get("usandoEjemplo").asBoolean());
            assertTrue(estadoFinal.get("ultimoError").asText().contains("Open-Meteo"));
        } finally {
            srvApp.stop();
        }
    }

    private JsonNode esperarFinActualizacion(String urlBase) throws Exception {
        HttpRequest getEstado = HttpRequest.newBuilder()
                .uri(URI.create(urlBase + "/api/estado"))
                .GET()
                .build();
        for (int i = 0; i < 100; i++) {
            JsonNode json = MAPPER.readTree(http.send(getEstado, HttpResponse.BodyHandlers.ofString()).body());
            if (!json.get("actualizando").asBoolean()) {
                return json;
            }
            Thread.sleep(20);
        }
        fail("La actualización en segundo plano no finalizó a tiempo.");
        return null;
    }

    private static HttpResponse<String> get(String path) throws Exception {
        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + path))
                .GET()
                .build();
        return http.send(req, HttpResponse.BodyHandlers.ofString());
    }
}
