package datos;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;

/**
 * Implementación real de {@link ClienteHttp} basada en {@link java.net.http.HttpClient} de Java 17.
 * - Soporta timeout de 20 segundos para pronósticos y de 60 segundos para descargas históricas.
 * - Cuando la respuesta no es 2xx, registra en consola el código HTTP y el cuerpo completo de la
 *   respuesta (extrayendo el campo JSON "reason" si Open-Meteo lo envía), lee el encabezado
 *   {@code Retry-After} en caso de HTTP 429 y lanza {@link ExcepcionHttpOpenMeteo} diferenciando
 *   "límite de uso del servidor (429)", "tiempo de espera agotado" y "sin conexión a internet".
 */
public class ClienteHttpJava implements ClienteHttp {

    public static final Duration TIMEOUT_PRONOSTICO_20S = Duration.ofSeconds(20);
    public static final Duration TIMEOUT_HISTORIAL_60S = Duration.ofSeconds(60);

    private final HttpClient httpClient;

    public ClienteHttpJava() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(TIMEOUT_PRONOSTICO_20S)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    @Override
    public String obtener(String url) throws IOException, InterruptedException {
        return obtener(url, TIMEOUT_PRONOSTICO_20S);
    }

    @Override
    public String obtener(String url, Duration timeout) throws IOException, InterruptedException {
        Duration timeoutEfectivo = (timeout != null) ? timeout : TIMEOUT_PRONOSTICO_20S;
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(timeoutEfectivo)
                .header("Accept", "application/json")
                .header("User-Agent", "SistemaAlertaNinoPeru-AcademicoJava17/1.0")
                .GET()
                .build();

        HttpResponse<String> response;
        try {
            response = httpClient.send(
                    request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
            );
        } catch (HttpTimeoutException e) {
            String msg = "Tiempo de espera agotado (" + timeoutEfectivo.toSeconds() + " s) al consultar: " + url;
            System.out.println("[ERROR HTTP - TIMEOUT] " + msg);
            throw new ExcepcionHttpOpenMeteo(
                    ExcepcionHttpOpenMeteo.TipoError.TIEMPO_ESPERA_AGOTADO,
                    0, "", "Tiempo de espera agotado (" + timeoutEfectivo.toSeconds() + " s)", 0L, msg, e
            );
        } catch (ConnectException | UnknownHostException e) {
            String msg = "Sin conexión a internet al intentar conectar con Open-Meteo: " + e.getMessage();
            System.out.println("[ERROR HTTP - SIN CONEXIÓN] " + msg);
            throw new ExcepcionHttpOpenMeteo(
                    ExcepcionHttpOpenMeteo.TipoError.SIN_CONEXION,
                    0, "", "Sin conexión a internet", 0L, msg, e
            );
        } catch (IOException e) {
            String detalle = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            if (detalle.toLowerCase().contains("timed out") || detalle.toLowerCase().contains("timeout")) {
                throw new ExcepcionHttpOpenMeteo(
                        ExcepcionHttpOpenMeteo.TipoError.TIEMPO_ESPERA_AGOTADO,
                        0, "", "Tiempo de espera agotado", 0L,
                        "Tiempo de espera agotado: " + detalle, e
                );
            }
            throw new ExcepcionHttpOpenMeteo(
                    ExcepcionHttpOpenMeteo.TipoError.SIN_CONEXION,
                    0, "", detalle, 0L,
                    "Sin conexión a internet (" + detalle + ")", e
            );
        }

        int status = response.statusCode();
        String cuerpo = response.body() != null ? response.body().trim() : "";

        if (status < 200 || status >= 300) {
            String reason = extraerCampoReasonJson(cuerpo);
            long retryAfterSeg = extraerRetryAfterSegundos(response);

            System.out.printf("[ERROR HTTP %d] URL: %s | Reason: %s | Retry-After: %ds | Cuerpo: %s%n",
                    status, url, reason.isEmpty() ? "(no especificado)" : reason, retryAfterSeg, cuerpo);

            if (status == 429) {
                String msg429 = "Límite de uso del servidor (429)"
                        + (reason.isEmpty() ? "" : ": " + reason);
                throw new ExcepcionHttpOpenMeteo(
                        ExcepcionHttpOpenMeteo.TipoError.LIMITE_USO_429,
                        429, cuerpo, reason, retryAfterSeg, msg429
                );
            }

            String msgHttp = "Error HTTP " + status
                    + (reason.isEmpty() ? " (" + cuerpo + ")" : ": " + reason);
            throw new ExcepcionHttpOpenMeteo(
                    ExcepcionHttpOpenMeteo.TipoError.ERROR_SERVIDOR_HTTP,
                    status, cuerpo, reason, retryAfterSeg, msgHttp
            );
        }

        return cuerpo;
    }

    /**
     * Extrae el campo "reason" del JSON de error devuelto por Open-Meteo si está presente.
     */
    public static String extraerCampoReasonJson(String cuerpoJson) {
        if (cuerpoJson == null || cuerpoJson.isBlank()) {
            return "";
        }
        try {
            JsonObject obj = JsonParser.parseString(cuerpoJson).getAsJsonObject();
            if (obj.has("reason") && !obj.get("reason").isJsonNull()) {
                return obj.get("reason").getAsString().trim();
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    /**
     * Lee el encabezado HTTP {@code Retry-After} (en segundos) si el servidor lo incluye.
     */
    private long extraerRetryAfterSegundos(HttpResponse<?> response) {
        Optional<String> header = response.headers().firstValue("Retry-After");
        if (header.isPresent()) {
            try {
                return Math.max(1L, Long.parseLong(header.get().trim()));
            } catch (NumberFormatException ignored) {
            }
        }
        return 0L;
    }
}
