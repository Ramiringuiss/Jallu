package datos;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import modelo.ClimaDiario;
import modelo.Climatologia;
import modelo.ConfiguracionRiesgo;
import modelo.UmbralLluvia;
import modelo.Zona;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/**
 * Descargador y procesador de datos meteorológicos reales desde la API gratuita de Open-Meteo
 * (https://open-meteo.com/, licencia CC BY 4.0, uso no comercial, sin clave API).
 *
 * Incluye las mejoras de robustez y calibración para el recálculo de climatología y umbrales:
 * 1. Registro detallado en consola del código HTTP y cuerpo de error (incluyendo el campo JSON "reason").
 * 2. Partición del historial 1995-2025 en 7 tramos de 5 años (1995-1999 ... 2025) con timeout de 60 s.
 * 3. Pausa de 2 s entre peticiones normales (tramos) y de 5 s entre departamentos.
 * 4. Ante HTTP 429 (límite de uso, respetando Retry-After si viene en la respuesta) o error de red:
 *    espera base de 60 segundos y hasta 4 reintentos con espera creciente (60 s, 120 s, 180 s, 240 s).
 *    Si tras los 4 reintentos persiste el 429, detiene toda la descarga inmediatamente y conserva lo guardado.
 * 5. Guardado inmediato en disco por departamento en {@code datos/cache_historial} y reanudación automática
 *    omitiendo los departamentos ya descargados.
 * 6. Cálculo de los percentiles anuales P50, P90, P95 y P99 de lluvia diaria considerando solo días lluviosos
 *    ({@code precip_mm >= umbral_dia_lluvioso}, 1.0 mm por defecto) siguiendo la metodología de SENAMHI
 *    Dirección Regional de Cajamarca (cuenca del río Chicama, sección 5.4), guardándolos en
 *    {@code datos/umbrales_lluvia.csv} sin tocar {@code climatologia.csv} y sin volver a descargar.
 */
public class DescargadorDatos {

    public static final String FUENTE_OPEN_METEO = "OPEN_METEO";

    public static final String MENSAJE_LIMITE_429_PERSISTENTE =
            "Límite de uso del servidor alcanzado. Lo descargado quedó guardado; vuelve a pulsar Recalcular en unos minutos o en una hora";

    public static final String URL_PLANTILLA_HISTORIAL_TRAMO =
            "https://archive-api.open-meteo.com/v1/archive?latitude=%s&longitude=%s&start_date=%s&end_date=%s&daily=precipitation_sum,temperature_2m_max,temperature_2m_min&timezone=America/Lima";

    public static final String URL_PLANTILLA_PRONOSTICO =
            "https://api.open-meteo.com/v1/forecast?latitude=%s&longitude=%s&daily=precipitation_sum,temperature_2m_max,temperature_2m_min&timezone=America/Lima&forecast_days=16&past_days=7";

    public static final int TIMEOUT_PRONOSTICO_SEGUNDOS = 20;
    public static final int TIMEOUT_HISTORIAL_SEGUNDOS = 60;

    public static final String CARPETA_CACHE_HISTORIAL = "datos/cache_historial";

    /**
     * Tramos de 5 años para dividir la descarga histórica 1995-2025.
     */
    public static final String[][] TRAMOS_QUINQUENALES_HISTORIAL = {
            {"1995-01-01", "1999-12-31"},
            {"2000-01-01", "2004-12-31"},
            {"2005-01-01", "2009-12-31"},
            {"2010-01-01", "2014-12-31"},
            {"2015-01-01", "2019-12-31"},
            {"2020-01-01", "2024-12-31"},
            {"2025-01-01", "2025-12-31"}
    };

    /**
     * Listener funcional para reportar el progreso de descarga (p. ej. a un JProgressBar en SwingWorker).
     */
    @FunctionalInterface
    public interface ListenerProgreso {
        void alAvanzar(int completados, int total, String estadoTexto);
    }

    /**
     * Estrategia de pausa inyectable para que las pruebas JUnit puedan registrar las pausas
     * (2 s entre tramos, 5 s entre departamentos, 60 s crecientes ante 429) sin bloquear el reloj real.
     */
    @FunctionalInterface
    public interface EstrategiaPausa {
        void pausar(long milisegundos, String motivo) throws InterruptedException;
    }

    /**
     * Resultado detallado de una ejecución o reanudación del cálculo de climatología histórica.
     */
    public static class ResultadoDescargaClimatologia {
        private final ArrayList<Climatologia> climatologiasGuardadas;
        private final ArrayList<String> departamentosCompletados;
        private final ArrayList<String> departamentosFaltantes;
        private final boolean detenidoPorLimite429;
        private final boolean canceladoPorUsuario;
        private final String ultimoMotivoError;

        public ResultadoDescargaClimatologia(ArrayList<Climatologia> climatologiasGuardadas,
                                             ArrayList<String> departamentosCompletados,
                                             ArrayList<String> departamentosFaltantes,
                                             boolean detenidoPorLimite429,
                                             boolean canceladoPorUsuario,
                                             String ultimoMotivoError) {
            this.climatologiasGuardadas = climatologiasGuardadas;
            this.departamentosCompletados = departamentosCompletados;
            this.departamentosFaltantes = departamentosFaltantes;
            this.detenidoPorLimite429 = detenidoPorLimite429;
            this.canceladoPorUsuario = canceladoPorUsuario;
            this.ultimoMotivoError = ultimoMotivoError;
        }

        public ArrayList<Climatologia> getClimatologiasGuardadas() {
            return climatologiasGuardadas;
        }

        public ArrayList<String> getDepartamentosCompletados() {
            return departamentosCompletados;
        }

        public ArrayList<String> getDepartamentosFaltantes() {
            return departamentosFaltantes;
        }

        public boolean isDetenidoPorLimite429() {
            return detenidoPorLimite429;
        }

        public boolean isCanceladoPorUsuario() {
            return canceladoPorUsuario;
        }

        public String getUltimoMotivoError() {
            return ultimoMotivoError;
        }

        public boolean estaCompleta() {
            return departamentosFaltantes.isEmpty() && !detenidoPorLimite429 && !canceladoPorUsuario;
        }

        /**
         * Construye el mensaje claro para el usuario diferenciando entre éxito completo,
         * detención por límite 429 y fallos parciales con lista de departamentos pendientes.
         */
        public String getMensajeResumenUsuario() {
            int total = departamentosCompletados.size() + departamentosFaltantes.size();
            if (estaCompleta()) {
                return String.format(
                        "Climatología histórica 1995-2025 completada: %d de %d departamentos guardados en datos/climatologia.csv y datos/umbrales_lluvia.csv.",
                        departamentosCompletados.size(), total
                );
            }
            if (detenidoPorLimite429) {
                return String.format(
                        "%s (%d de %d completados). Faltan: %s.",
                        MENSAJE_LIMITE_429_PERSISTENTE,
                        departamentosCompletados.size(), total,
                        String.join(", ", departamentosFaltantes)
                );
            }
            if (canceladoPorUsuario) {
                return String.format(
                        "Descarga pausada por el usuario. Se guardaron %d de %d departamentos. Faltan: %s.",
                        departamentosCompletados.size(), total,
                        String.join(", ", departamentosFaltantes)
                );
            }
            return String.format(
                    "Avance guardado (%d de %d completados). Faltaron %d departamentos (%s). Motivo: %s. "
                            + "Use 'Reintentar faltantes' o 'Recalcular climatología' para continuar.",
                    departamentosCompletados.size(), total,
                    departamentosFaltantes.size(),
                    String.join(", ", departamentosFaltantes),
                    ultimoMotivoError != null ? ultimoMotivoError : "Error en petición"
            );
        }
    }

    private final ClienteHttp clienteHttp;
    private final ConfiguracionRiesgo configuracion;
    private String carpetaCacheHistorial = CARPETA_CACHE_HISTORIAL;

    private long pausaEntrePeticionesNormalesMs = 2000L;
    private long pausaEntreDepartamentosHistorialMs = 5000L;
    private long esperaBaseReintentoMs = 60000L;
    private int maxReintentosPorPeticion = 4;
    private EstrategiaPausa estrategiaPausa;

    public DescargadorDatos(ClienteHttp clienteHttp, ConfiguracionRiesgo configuracion) {
        if (clienteHttp == null) {
            throw new IllegalArgumentException("El ClienteHttp no puede ser null.");
        }
        if (configuracion == null) {
            throw new IllegalArgumentException("La ConfiguracionRiesgo no puede ser null.");
        }
        this.clienteHttp = clienteHttp;
        this.configuracion = configuracion;
        this.estrategiaPausa = (ms, motivo) -> {
            if (ms > 0) {
                Thread.sleep(ms);
            }
        };
    }

    public void setCarpetaCacheHistorial(String carpetaCacheHistorial) {
        if (carpetaCacheHistorial != null && !carpetaCacheHistorial.isBlank()) {
            this.carpetaCacheHistorial = carpetaCacheHistorial.trim();
        }
    }

    public String getCarpetaCacheHistorial() {
        return carpetaCacheHistorial;
    }

    public void setEstrategiaPausa(EstrategiaPausa estrategiaPausa) {
        if (estrategiaPausa != null) {
            this.estrategiaPausa = estrategiaPausa;
        }
    }

    public void configurarTiemposEspera(long pausaEntrePeticionesNormalesMs,
                                        long esperaBaseReintentoMs,
                                        int maxReintentosPorPeticion) {
        this.pausaEntrePeticionesNormalesMs = Math.max(0L, pausaEntrePeticionesNormalesMs);
        this.esperaBaseReintentoMs = Math.max(0L, esperaBaseReintentoMs);
        this.maxReintentosPorPeticion = Math.max(1, maxReintentosPorPeticion);
    }

    public void configurarTiemposHistorial(long pausaEntreTramosMs,
                                           long pausaEntreDepartamentosMs,
                                           long esperaBase429Ms,
                                           int maxReintentos) {
        this.pausaEntrePeticionesNormalesMs = Math.max(0L, pausaEntreTramosMs);
        this.pausaEntreDepartamentosHistorialMs = Math.max(0L, pausaEntreDepartamentosMs);
        this.esperaBaseReintentoMs = Math.max(0L, esperaBase429Ms);
        this.maxReintentosPorPeticion = Math.max(1, maxReintentos);
    }

    /**
     * Construye la URL exacta para consultar un tramo del historial en Open-Meteo.
     */
    public String construirUrlHistorialTramo(double latitud, double longitud, String fechaInicio, String fechaFin) {
        return String.format(Locale.US, URL_PLANTILLA_HISTORIAL_TRAMO,
                formatearCoord(latitud), formatearCoord(longitud), fechaInicio, fechaFin);
    }

    /**
     * Construye la URL para consultar el historial completo 1995-2025 (mantenido por compatibilidad).
     */
    public String construirUrlHistorial(double latitud, double longitud) {
        return construirUrlHistorialTramo(latitud, longitud, "1995-01-01", "2025-12-31");
    }

    /**
     * Construye la URL exacta para consultar el pronóstico de 16 días + 7 días pasados en Open-Meteo.
     */
    public String construirUrlPronostico(double latitud, double longitud) {
        return String.format(Locale.US, URL_PLANTILLA_PRONOSTICO,
                formatearCoord(latitud), formatearCoord(longitud));
    }

    private String formatearCoord(double valor) {
        return String.format(Locale.US, "%.4f", valor);
    }

    /**
     * Extrae el mensaje del campo JSON {@code "reason"} que devuelve Open-Meteo cuando falla una petición.
     */
    public static String extraerReasonOpenMeteo(String cuerpoRespuesta) {
        if (cuerpoRespuesta == null || cuerpoRespuesta.isBlank()) {
            return "";
        }
        try {
            JsonElement elem = JsonParser.parseString(cuerpoRespuesta);
            if (elem.isJsonObject()) {
                JsonObject obj = elem.getAsJsonObject();
                if (obj.has("reason") && !obj.get("reason").isJsonNull()) {
                    return obj.get("reason").getAsString().trim();
                }
            }
        } catch (Exception ignored) {
        }
        String limpio = cuerpoRespuesta.replace('\n', ' ').replace('\r', ' ').trim();
        return limpio.length() > 180 ? limpio.substring(0, 180) + "..." : limpio;
    }

    /**
     * Clasifica una excepción de descarga en un mensaje claro para el usuario:
     * diferencia explícitamente entre "límite de uso del servidor (429)",
     * "tiempo de espera agotado" y "sin conexión a internet", incluyendo el motivo real.
     */
    public static String formatearMotivoParaUsuario(Throwable error) {
        if (error instanceof ExcepcionHttpOpenMeteo exHttp) {
            String reason = exHttp.getMotivoServidor();
            if (reason == null || reason.isEmpty()) {
                reason = extraerReasonOpenMeteo(exHttp.getCuerpoRespuesta());
            }
            String detalleReason = (reason == null || reason.isEmpty()) ? "" : " (" + reason + ")";
            return switch (exHttp.getTipoError()) {
                case LIMITE_USO_429 -> "límite de uso del servidor (429)" + detalleReason;
                case TIEMPO_ESPERA_AGOTADO -> "tiempo de espera agotado" + detalleReason;
                case SIN_CONEXION -> "sin conexión a internet" + detalleReason;
                case ERROR_SERVIDOR_HTTP -> "error HTTP " + exHttp.getCodigoHttp() + detalleReason;
            };
        }
        String msg = error != null && error.getMessage() != null ? error.getMessage() : "";
        String msgLower = msg.toLowerCase();
        if (error instanceof java.net.http.HttpTimeoutException || msgLower.contains("timed out") || msgLower.contains("timeout")
                || msgLower.contains("tiempo de espera")) {
            return "tiempo de espera agotado (" + msg + ")";
        }
        if (error instanceof java.net.ConnectException || error instanceof java.net.UnknownHostException
                || msgLower.contains("connect") || msgLower.contains("host") || msgLower.contains("network")
                || msgLower.contains("sin conexión") || msgLower.contains("sin conexion")) {
            return "sin conexión a internet (" + msg + ")";
        }
        return msg.isEmpty() ? "error de comunicación con el servidor" : msg;
    }

    /**
     * Parsea el JSON de respuesta de Open-Meteo extrayendo el objeto {@code "daily"} y sus arreglos
     * paralelos {@code "time"}, {@code "precipitation_sum"}, {@code "temperature_2m_max"} y
     * {@code "temperature_2m_min"}.
     *
     * REGLA CRÍTICA: Si para un día cualquiera de los valores numéricos viene {@code null},
     * NO se convierte en 0; se omite ese día y se registra una advertencia en consola.
     */
    public ArrayList<ClimaDiario> parsearRespuestaDiariaJson(String jsonTexto,
                                                             String nombreDepartamento,
                                                             String etiquetaFuente) {
        if (jsonTexto == null || jsonTexto.trim().isEmpty()) {
            throw new IllegalArgumentException("Respuesta JSON vacía para el departamento: " + nombreDepartamento);
        }

        JsonObject raiz;
        try {
            raiz = JsonParser.parseString(jsonTexto).getAsJsonObject();
        } catch (Exception e) {
            throw new IllegalArgumentException("JSON malformado para " + nombreDepartamento + ": " + e.getMessage(), e);
        }

        if (raiz.has("error") && raiz.get("error").isJsonPrimitive() && raiz.get("error").getAsBoolean()) {
            String reason = extraerReasonOpenMeteo(jsonTexto);
            throw new IllegalArgumentException("Open-Meteo devolvió error para " + nombreDepartamento + ": " + reason);
        }

        if (!raiz.has("daily") || !raiz.get("daily").isJsonObject()) {
            throw new IllegalArgumentException("El JSON de Open-Meteo no contiene el objeto 'daily' para " + nombreDepartamento);
        }

        JsonObject daily = raiz.getAsJsonObject("daily");
        if (!daily.has("time") || !daily.has("precipitation_sum")
                || !daily.has("temperature_2m_max") || !daily.has("temperature_2m_min")) {
            throw new IllegalArgumentException(
                    "El objeto 'daily' no contiene los 4 arreglos requeridos (time, precipitation_sum, temperature_2m_max, temperature_2m_min) para "
                            + nombreDepartamento
            );
        }

        JsonArray arrTime = daily.getAsJsonArray("time");
        JsonArray arrPrecip = daily.getAsJsonArray("precipitation_sum");
        JsonArray arrTmax = daily.getAsJsonArray("temperature_2m_max");
        JsonArray arrTmin = daily.getAsJsonArray("temperature_2m_min");

        int n = arrTime.size();
        if (arrPrecip.size() != n || arrTmax.size() != n || arrTmin.size() != n) {
            throw new IllegalArgumentException("Los arreglos paralelos de 'daily' tienen longitudes distintas en " + nombreDepartamento);
        }

        ArrayList<ClimaDiario> resultado = new ArrayList<>(n);
        int diasOmitidosPorNull = 0;

        for (int i = 0; i < n; i++) {
            JsonElement elTime = arrTime.get(i);
            JsonElement elPrecip = arrPrecip.get(i);
            JsonElement elTmax = arrTmax.get(i);
            JsonElement elTmin = arrTmin.get(i);

            if (elTime == null || elTime.isJsonNull()
                    || elPrecip == null || elPrecip.isJsonNull()
                    || elTmax == null || elTmax.isJsonNull()
                    || elTmin == null || elTmin.isJsonNull()) {
                diasOmitidosPorNull++;
                continue;
            }

            try {
                LocalDate fecha = LocalDate.parse(elTime.getAsString().trim());
                double precip = elPrecip.getAsDouble();
                double tmax = elTmax.getAsDouble();
                double tmin = elTmin.getAsDouble();

                if (Double.isNaN(precip) || Double.isNaN(tmax) || Double.isNaN(tmin) || precip < 0) {
                    diasOmitidosPorNull++;
                    continue;
                }

                resultado.add(new ClimaDiario(fecha, nombreDepartamento, precip, tmax, tmin, etiquetaFuente));
            } catch (Exception ex) {
                diasOmitidosPorNull++;
            }
        }

        if (diasOmitidosPorNull > 0) {
            System.out.printf("[AVISO Open-Meteo] Departamento '%s' (%s): se omitieron %d días con valores null (no se convirtieron en 0).%n",
                    nombreDepartamento, etiquetaFuente, diasOmitidosPorNull);
        }

        return resultado;
    }

    /**
     * Calcula los percentiles anuales P50, P90, P95 y P99 de la lluvia diaria para un departamento
     * considerando únicamente los días lluviosos ({@code precip_mm >= umbral_dia_lluvioso}, 1.0 mm por defecto),
     * siguiendo la metodología de SENAMHI Dirección Regional de Cajamarca (cuenca del río Chicama, sección 5.4).
     */
    public UmbralLluvia calcularUmbralLluviaDepartamento(String nombreDepartamento,
                                                         ArrayList<ClimaDiario> historialDiario) {
        double umbralDiaLluvioso = configuracion.getUmbralDiaLluvioso();
        double minP90Desertico = configuracion.getMinimoP90ZonaDesertica();
        double minP95Desertico = configuracion.getMinimoP95ZonaDesertica();

        ArrayList<Double> lluviasAnuales = new ArrayList<>();
        if (historialDiario != null) {
            for (ClimaDiario c : historialDiario) {
                if (c.getPrecipMm() >= umbralDiaLluvioso) {
                    lluviasAnuales.add(c.getPrecipMm());
                }
            }
        }
        Collections.sort(lluviasAnuales);

        double p50;
        double p90;
        double p95;
        double p99;

        if (!lluviasAnuales.isEmpty()) {
            p50 = calcularPercentilOrdenado(lluviasAnuales, 50.0);
            p90 = calcularPercentilOrdenado(lluviasAnuales, 90.0);
            p95 = calcularPercentilOrdenado(lluviasAnuales, 95.0);
            p99 = calcularPercentilOrdenado(lluviasAnuales, 99.0);
        } else {
            p50 = Math.max(umbralDiaLluvioso, minP90Desertico * 0.40);
            p90 = minP90Desertico;
            p95 = minP95Desertico;
            p99 = Math.max(minP95Desertico + 1.0, minP95Desertico * 1.35);
            System.out.printf(
                    "[AVISO Umbrales SENAMHI] '%s' no registra días lluviosos (>= %.1f mm). Se aplican mínimos configurables (P50=%.2f, P90=%.2f, P95=%.2f, P99=%.2f mm).%n",
                    nombreDepartamento, umbralDiaLluvioso, p50, p90, p95, p99
            );
        }

        if (p90 < p50) {
            p90 = p50;
        }
        if (p95 < p90) {
            p95 = p90;
        }
        if (p99 < p95) {
            p99 = p95;
        }

        return new UmbralLluvia(
                nombreDepartamento,
                redondear2Decimales(p50),
                redondear2Decimales(p90),
                redondear2Decimales(p95),
                redondear2Decimales(p99)
        );
    }

    /**
     * Calcula los 12 registros mensuales de {@link Climatologia} (meses 1..12) para un departamento
     * a partir de su serie histórica diaria.
     */
    public ArrayList<Climatologia> calcularClimatologiaDepartamento(String nombreDepartamento,
                                                                    ArrayList<ClimaDiario> historialDiario) {
        double umbralDiaLluvioso = configuracion.getUmbralDiaLluvioso();
        double minP90Desertico = configuracion.getMinimoP90ZonaDesertica();
        double minP95Desertico = configuracion.getMinimoP95ZonaDesertica();

        ArrayList<Double> lluviasAnuales = new ArrayList<>();
        for (ClimaDiario c : historialDiario) {
            if (c.getPrecipMm() >= umbralDiaLluvioso) {
                lluviasAnuales.add(c.getPrecipMm());
            }
        }
        Collections.sort(lluviasAnuales);

        ArrayList<Climatologia> resultado = new ArrayList<>(12);
        ArrayList<Integer> mesesRespaldoAnual = new ArrayList<>();
        ArrayList<Integer> mesesMinimoDesertico = new ArrayList<>();
        double p90AnualRespaldo = 0.0;
        double p95AnualRespaldo = 0.0;

        for (int mes = 1; mes <= 12; mes++) {
            ArrayList<Double> precipTodosLosDiasMes = new ArrayList<>();
            ArrayList<Double> precipDiasLluviososMes = new ArrayList<>();
            ArrayList<Double> tmaxTodosLosDiasMes = new ArrayList<>();

            for (ClimaDiario c : historialDiario) {
                if (c.getFecha().getMonthValue() == mes) {
                    precipTodosLosDiasMes.add(c.getPrecipMm());
                    tmaxTodosLosDiasMes.add(c.getTmaxC());
                    if (c.getPrecipMm() >= umbralDiaLluvioso) {
                        precipDiasLluviososMes.add(c.getPrecipMm());
                    }
                }
            }

            double precipMedia = calcularMedia(precipTodosLosDiasMes, 0.5);
            double precipDesv = Math.max(0.1, calcularDesviacionEstandar(precipTodosLosDiasMes, precipMedia, 0.5));
            double tmaxMedia = calcularMedia(tmaxTodosLosDiasMes, 24.0);
            double tmaxDesv = Math.max(0.5, calcularDesviacionEstandar(tmaxTodosLosDiasMes, tmaxMedia, 1.5));

            Collections.sort(precipDiasLluviososMes);
            double p90;
            double p95;

            if (precipDiasLluviososMes.size() >= 10) {
                p90 = calcularPercentilOrdenado(precipDiasLluviososMes, 90.0);
                p95 = calcularPercentilOrdenado(precipDiasLluviososMes, 95.0);
            } else if (lluviasAnuales.size() >= 10) {
                p90 = calcularPercentilOrdenado(lluviasAnuales, 90.0);
                p95 = calcularPercentilOrdenado(lluviasAnuales, 95.0);
                p90AnualRespaldo = p90;
                p95AnualRespaldo = p95;
                mesesRespaldoAnual.add(mes);
            } else {
                p90 = minP90Desertico;
                p95 = minP95Desertico;
                mesesMinimoDesertico.add(mes);
            }

            if (p95 <= p90) {
                p95 = p90 + 1.0;
            }
            if (precipMedia >= p90) {
                p90 = precipMedia + 1.0;
                if (p95 <= p90) {
                    p95 = p90 + 2.0;
                }
            }

            resultado.add(new Climatologia(
                    nombreDepartamento,
                    mes,
                    redondear2Decimales(precipMedia),
                    redondear2Decimales(precipDesv),
                    redondear2Decimales(p90),
                    redondear2Decimales(p95),
                    redondear2Decimales(tmaxMedia),
                    redondear2Decimales(tmaxDesv)
            ));
        }

        if (!mesesRespaldoAnual.isEmpty()) {
            System.out.printf(
                    "[AVISO Climatología] '%s': %d mes(es) %s con <10 días lluviosos (>= %.1f mm); se usaron los %d días lluviosos del año (P90=%.2f, P95=%.2f mm).%n",
                    nombreDepartamento, mesesRespaldoAnual.size(), mesesRespaldoAnual, umbralDiaLluvioso,
                    lluviasAnuales.size(), p90AnualRespaldo, p95AnualRespaldo
            );
        } else if (!mesesMinimoDesertico.isEmpty()) {
            System.out.printf(
                    "[AVISO Climatología] '%s': %d mes(es) %s con <10 días lluviosos en el mes y en el año (%d); se aplicaron mínimos de zona desértica (P90=%.1f, P95=%.1f mm).%n",
                    nombreDepartamento, mesesMinimoDesertico.size(), mesesMinimoDesertico,
                    lluviasAnuales.size(), minP90Desertico, minP95Desertico
            );
        }

        return resultado;
    }

    /**
     * Genera el archivo {@code datos/umbrales_lluvia.csv} con los percentiles anuales P50, P90, P95 y P99
     * para cada departamento usando únicamente los archivos ya guardados en {@code datos/cache_historial},
     * SIN realizar ninguna descarga por red y SIN modificar {@code datos/climatologia.csv}.
     */
    public ArrayList<UmbralLluvia> generarUmbralesDesdeCacheHistorial(ArrayList<Zona> zonas,
                                                                      String rutaDestinoUmbralesCsv) {
        LectorCSV lector = new LectorCSV();
        ArrayList<UmbralLluvia> resultado = new ArrayList<>();

        for (Zona z : zonas) {
            String dep = z.getDepartamento();
            Path archivoHistorialDiario = obtenerRutaCacheHistorialDiario(dep);
            Path archivoUmbralCache = obtenerRutaCacheUmbralDepartamento(dep);
            Path archivoClimatologiaCache = obtenerRutaCacheDepartamento(dep);

            UmbralLluvia umbralDepto = null;

            if (Files.exists(archivoHistorialDiario)) {
                try {
                    ArrayList<ClimaDiario> historial = lector.leerClimaDiario(archivoHistorialDiario.toString());
                    if (!historial.isEmpty()) {
                        umbralDepto = calcularUmbralLluviaDepartamento(dep, historial);
                        guardarUmbralCacheDepartamento(archivoUmbralCache, umbralDepto);
                    }
                } catch (Exception ignored) {
                }
            }

            if (umbralDepto == null && Files.exists(archivoUmbralCache)) {
                try {
                    ArrayList<UmbralLluvia> leidos = lector.leerUmbralesLluvia(archivoUmbralCache.toString());
                    if (!leidos.isEmpty()) {
                        umbralDepto = leidos.get(0);
                    }
                } catch (Exception ignored) {
                }
            }

            if (umbralDepto == null && Files.exists(archivoClimatologiaCache)) {
                try {
                    ArrayList<Climatologia> climDepto = lector.leerClimatologia(archivoClimatologiaCache.toString());
                    if (!climDepto.isEmpty()) {
                        umbralDepto = derivarUmbralAnualDesdeClimatologiaCache(dep, climDepto);
                        guardarUmbralCacheDepartamento(archivoUmbralCache, umbralDepto);
                    }
                } catch (Exception ignored) {
                }
            }

            if (umbralDepto != null) {
                resultado.add(umbralDepto);
            }
        }

        if (rutaDestinoUmbralesCsv != null && !rutaDestinoUmbralesCsv.isBlank() && !resultado.isEmpty()) {
            guardarUmbralesLluviaCsv(rutaDestinoUmbralesCsv, resultado);
        }

        return resultado;
    }

    /**
     * Deriva los percentiles anuales P50, P90, P95 y P99 sobre días lluviosos (>= umbral_dia_lluvioso)
     * a partir de la caché mensual {@code <DEPTO>_climatologia.csv} cuando aún no se cuenta con el
     * archivo diario crudo en caché, evitando volver a descargar desde Open-Meteo.
     */
    public UmbralLluvia derivarUmbralAnualDesdeClimatologiaCache(String nombreDepartamento,
                                                                 List<Climatologia> filasMes) {
        double umbral = configuracion.getUmbralDiaLluvioso();
        if (filasMes == null || filasMes.isEmpty()) {
            return new UmbralLluvia(
                    nombreDepartamento,
                    Math.max(umbral, 3.0),
                    configuracion.getMinimoP90ZonaDesertica(),
                    configuracion.getMinimoP95ZonaDesertica(),
                    configuracion.getMinimoP95ZonaDesertica() * 1.35
            );
        }

        double sumaPesos = 0.0;
        double sumaP90 = 0.0;
        double sumaP95 = 0.0;
        double sumaMediaLluviosa = 0.0;

        for (Climatologia c : filasMes) {
            double peso = Math.max(0.20, c.getPrecipMedia());
            sumaPesos += peso;
            sumaP90 += c.getP90() * peso;
            sumaP95 += c.getP95() * peso;
            sumaMediaLluviosa += Math.max(umbral + 0.5, c.getPrecipMedia() + 0.45 * c.getPrecipDesv()) * peso;
        }

        double p90Anual = sumaP90 / sumaPesos;
        double p95Anual = Math.max(p90Anual + 0.5, sumaP95 / sumaPesos);

        for (int i = 0; i < filasMes.size(); i++) {
            Climatologia ci = filasMes.get(i);
            if (ci.getPrecipMedia() <= 0.15) {
                int repeticiones = 0;
                for (Climatologia cj : filasMes) {
                    if (Math.abs(cj.getP90() - ci.getP90()) < 0.005
                            && Math.abs(cj.getP95() - ci.getP95()) < 0.005) {
                        repeticiones++;
                    }
                }
                if (repeticiones >= 2) {
                    p90Anual = ci.getP90();
                    p95Anual = ci.getP95();
                    break;
                }
            }
        }

        double mediaCondicional = sumaMediaLluviosa / sumaPesos;
        double p50Anual = Math.max(
                umbral + 0.20,
                Math.min(p90Anual * 0.65, Math.max(umbral + 0.25 * (p90Anual - umbral), mediaCondicional * 0.55))
        );

        double deltaCola = Math.max(0.80, p95Anual - p90Anual);
        double p99Anual = p95Anual + 1.85 * deltaCola;

        return new UmbralLluvia(
                nombreDepartamento,
                redondear2Decimales(p50Anual),
                redondear2Decimales(p90Anual),
                redondear2Decimales(p95Anual),
                redondear2Decimales(p99Anual)
        );
    }

    /**
     * Descarga el pronóstico de 16 días (+ 7 días pasados) para los 25 departamentos y lo guarda
     * en {@code datos/clima_diario.csv}.
     */
    public ArrayList<ClimaDiario> descargarPronosticoNacional(ArrayList<Zona> zonas,
                                                              String rutaDestinoCsv,
                                                              ListenerProgreso listenerProgreso,
                                                              BooleanSupplier cancelado) throws IOException {
        ArrayList<ClimaDiario> todosLosPronosticos = new ArrayList<>();
        int total = zonas.size();

        for (int i = 0; i < total; i++) {
            if (cancelado != null && cancelado.getAsBoolean()) {
                throw new IOException("Descarga de pronóstico cancelada por el usuario.");
            }
            Zona z = zonas.get(i);
            if (listenerProgreso != null) {
                listenerProgreso.alAvanzar(i, total,
                        String.format("Descargando pronóstico: %s (%d de %d)...", z.getDepartamento(), i + 1, total));
            }

            String url = construirUrlPronostico(z.getLatitud(), z.getLongitud());
            String json = obtenerConReintentos(
                    url,
                    TIMEOUT_PRONOSTICO_SEGUNDOS,
                    z.getDepartamento() + " [pronóstico]",
                    listenerProgreso,
                    i,
                    total,
                    cancelado
            );
            ArrayList<ClimaDiario> deptoList = parsearRespuestaDiariaJson(json, z.getDepartamento(), "OPEN_METEO_PRONOSTICO");
            todosLosPronosticos.addAll(deptoList);

            if (i < total - 1 && pausaEntrePeticionesNormalesMs > 0) {
                pausarConSoporteCancelacion(pausaEntrePeticionesNormalesMs, "pausa normal entre departamentos (pronóstico)", cancelado);
            }
        }

        if (rutaDestinoCsv != null && !rutaDestinoCsv.isEmpty()) {
            guardarClimaDiarioCsv(rutaDestinoCsv, todosLosPronosticos);
        }

        if (listenerProgreso != null) {
            listenerProgreso.alAvanzar(total, total,
                    String.format("Pronóstico completado: %d de %d completados.", total, total));
        }

        return todosLosPronosticos;
    }

    /**
     * Descarga el historial 1995-2025 por tramos de 5 años, calcula la climatología para los
     * departamentos indicados y devuelve la lista consolidada de {@link Climatologia}.
     */
    public ArrayList<Climatologia> descargarYCalcularClimatologiaNacional(ArrayList<Zona> zonas,
                                                                          String rutaDestinoCsv,
                                                                          ListenerProgreso listenerProgreso,
                                                                          BooleanSupplier cancelado) throws IOException {
        ResultadoDescargaClimatologia res = descargarYCalcularClimatologiaConReanudacion(
                zonas, rutaDestinoCsv, listenerProgreso, cancelado
        );
        if (!res.estaCompleta() && res.getDepartamentosCompletados().isEmpty()) {
            throw new IOException(res.getMensajeResumenUsuario());
        }
        return res.getClimatologiasGuardadas();
    }

    /**
     * Descarga el historial 1995-2025 de cada departamento dividido en 7 tramos de 5 años
     * (timeout de 60 s por petición), con guardado inmediato en {@code datos/cache_historial}
     * apenas termina cada departamento, reanudación automática omitiendo los ya descargados,
     * detención inmediata ante HTTP 429 persistente y generación automática de {@code umbrales_lluvia.csv}.
     */
    public ResultadoDescargaClimatologia descargarYCalcularClimatologiaConReanudacion(
            ArrayList<Zona> zonas,
            String rutaDestinoCsv,
            ListenerProgreso listenerProgreso,
            BooleanSupplier cancelado) {

        int total = zonas.size();
        ArrayList<Climatologia> todasLasClimatologias = new ArrayList<>(total * 12);
        ArrayList<String> completados = new ArrayList<>();
        ArrayList<String> faltantes = new ArrayList<>();
        boolean detenidoPor429 = false;
        boolean fueCancelado = false;
        String ultimoError = null;

        try {
            Files.createDirectories(Path.of(carpetaCacheHistorial));
        } catch (IOException e) {
            System.err.println("[ERROR Cache] No se pudo crear directorio de caché: " + carpetaCacheHistorial);
        }

        // Paso 1: Detectar qué departamentos ya están guardados en caché para omitirlos al reanudar
        ArrayList<Zona> zonasPendientes = new ArrayList<>();
        for (Zona z : zonas) {
            ArrayList<Climatologia> enCache = leerClimatologiaCacheDepartamento(z.getDepartamento());
            if (enCache != null && enCache.size() == 12) {
                todasLasClimatologias.addAll(enCache);
                completados.add(z.getDepartamento());
                System.out.printf("[CACHE Historial] Omitiendo '%s' (ya descargado previamente en %s).%n",
                        z.getDepartamento(), obtenerRutaCacheDepartamento(z.getDepartamento()));
            } else {
                zonasPendientes.add(z);
            }
        }

        if (listenerProgreso != null) {
            listenerProgreso.alAvanzar(
                    completados.size(),
                    total,
                    String.format("%d de %d completados (en caché: %d, pendientes: %d)",
                            completados.size(), total, completados.size(), zonasPendientes.size())
            );
        }

        // Paso 2: Descargar únicamente los departamentos pendientes, tramo por tramo (5 años cada uno)
        for (int idxPend = 0; idxPend < zonasPendientes.size(); idxPend++) {
            Zona z = zonasPendientes.get(idxPend);

            if (cancelado != null && cancelado.getAsBoolean()) {
                fueCancelado = true;
                for (int j = idxPend; j < zonasPendientes.size(); j++) {
                    faltantes.add(zonasPendientes.get(j).getDepartamento());
                }
                break;
            }

            try {
                ArrayList<ClimaDiario> serieDepto = descargarHistorialPorTramosDepartamento(
                        z, completados.size(), total, listenerProgreso, cancelado
                );

                ArrayList<Climatologia> climDepto = calcularClimatologiaDepartamento(z.getDepartamento(), serieDepto);
                UmbralLluvia umbralDepto = calcularUmbralLluviaDepartamento(z.getDepartamento(), serieDepto);

                // Guardar inmediatamente en disco el avance de este departamento
                guardarClimatologiaCacheDepartamento(z.getDepartamento(), climDepto);
                guardarHistorialDiarioCacheDepartamento(z.getDepartamento(), serieDepto);
                guardarUmbralCacheDepartamento(obtenerRutaCacheUmbralDepartamento(z.getDepartamento()), umbralDepto);

                todasLasClimatologias.addAll(climDepto);
                completados.add(z.getDepartamento());

                if (rutaDestinoCsv != null && !rutaDestinoCsv.isEmpty()) {
                    guardarClimatologiaCsv(rutaDestinoCsv, ordenarSegunZonas(zonas, todasLasClimatologias));
                }

                if (listenerProgreso != null) {
                    listenerProgreso.alAvanzar(
                            completados.size(),
                            total,
                            String.format("%d de %d completados — Guardado: %s",
                                    completados.size(), total, z.getDepartamento())
                    );
                }

                if (idxPend < zonasPendientes.size() - 1 && pausaEntreDepartamentosHistorialMs > 0) {
                    pausarConSoporteCancelacion(
                            pausaEntreDepartamentosHistorialMs,
                            "pausa de 5 s entre departamentos (historial)",
                            cancelado
                    );
                }

            } catch (ExcepcionLimite429Persistente ex429) {
                detenidoPor429 = true;
                ultimoError = ex429.getMessage();
                for (int j = idxPend; j < zonasPendientes.size(); j++) {
                    faltantes.add(zonasPendientes.get(j).getDepartamento());
                }
                System.err.printf("[DETENCIÓN POR 429] Se detiene la descarga histórica en '%s': %s%n",
                        z.getDepartamento(), ultimoError);
                break;

            } catch (IOException exIo) {
                if (cancelado != null && cancelado.getAsBoolean()) {
                    fueCancelado = true;
                    for (int j = idxPend; j < zonasPendientes.size(); j++) {
                        faltantes.add(zonasPendientes.get(j).getDepartamento());
                    }
                    break;
                }
                ultimoError = z.getDepartamento() + ": " + exIo.getMessage();
                faltantes.add(z.getDepartamento());
                System.err.printf("[FALLO DEPARTAMENTO] No se pudo completar '%s' (%s). Continuando con los demás departamentos...%n",
                        z.getDepartamento(), exIo.getMessage());
            }
        }

        ArrayList<Climatologia> consolidadas = ordenarSegunZonas(zonas, todasLasClimatologias);
        if (rutaDestinoCsv != null && !rutaDestinoCsv.isEmpty() && !consolidadas.isEmpty()) {
            try {
                guardarClimatologiaCsv(rutaDestinoCsv, consolidadas);
            } catch (IOException e) {
                System.err.println("[ERROR CSV] No se pudo escribir climatología consolidada: " + e.getMessage());
            }
        }

        String rutaUmbralesDestino = determinarRutaUmbralesDesdeRutaClimatologia(rutaDestinoCsv);
        generarUmbralesDesdeCacheHistorial(zonas, rutaUmbralesDestino);

        return new ResultadoDescargaClimatologia(
                consolidadas,
                completados,
                faltantes,
                detenidoPor429,
                fueCancelado,
                ultimoError
        );
    }

    private String determinarRutaUmbralesDesdeRutaClimatologia(String rutaDestinoClimatologiaCsv) {
        if (rutaDestinoClimatologiaCsv == null || rutaDestinoClimatologiaCsv.isBlank()) {
            return GeneradorDatosEjemplo.RUTA_UMBRALES_LLUVIA_ESTANDAR;
        }
        Path p = Path.of(rutaDestinoClimatologiaCsv);
        Path parent = p.getParent();
        if (parent != null) {
            return parent.resolve("umbrales_lluvia.csv").toString();
        }
        return GeneradorDatosEjemplo.RUTA_UMBRALES_LLUVIA_ESTANDAR;
    }

    /**
     * Sobrecarga simplificada de {@link #descargarHistorialPorTramosDepartamento(Zona, int, int, ListenerProgreso, BooleanSupplier)}.
     */
    public ArrayList<ClimaDiario> descargarHistorialDepartamentoPorTramos(Zona zona,
                                                                          BooleanSupplier cancelado) throws IOException {
        return descargarHistorialPorTramosDepartamento(zona, 0, 1, null, cancelado);
    }

    /**
     * Descarga los 7 tramos de 5 años (1995-1999, 2000-2004, ..., 2025) de un departamento y los une
     * en una sola lista cronológica de {@link ClimaDiario}.
     */
    public ArrayList<ClimaDiario> descargarHistorialPorTramosDepartamento(Zona zona,
                                                                          int deptoCompletadosAntes,
                                                                          int totalDepartamentos,
                                                                          ListenerProgreso listenerProgreso,
                                                                          BooleanSupplier cancelado) throws IOException {
        ArrayList<ClimaDiario> serieUnida = new ArrayList<>(11325);
        int totalTramos = TRAMOS_QUINQUENALES_HISTORIAL.length;

        for (int t = 0; t < totalTramos; t++) {
            if (cancelado != null && cancelado.getAsBoolean()) {
                throw new IOException("Cancelado por el usuario.");
            }
            String inicio = TRAMOS_QUINQUENALES_HISTORIAL[t][0];
            String fin = TRAMOS_QUINQUENALES_HISTORIAL[t][1];
            String etiquetaTramo = inicio.substring(0, 4) + "-" + fin.substring(0, 4);

            if (listenerProgreso != null) {
                listenerProgreso.alAvanzar(
                        deptoCompletadosAntes,
                        totalDepartamentos,
                        String.format("%d de %d completados — Descargando %s (tramo %d/%d: %s)...",
                                deptoCompletadosAntes, totalDepartamentos,
                                zona.getDepartamento(), t + 1, totalTramos, etiquetaTramo)
                );
            }

            String url = construirUrlHistorialTramo(zona.getLatitud(), zona.getLongitud(), inicio, fin);
            String json = obtenerConReintentos(
                    url,
                    TIMEOUT_HISTORIAL_SEGUNDOS,
                    zona.getDepartamento() + " [" + etiquetaTramo + "]",
                    listenerProgreso,
                    deptoCompletadosAntes,
                    totalDepartamentos,
                    cancelado
            );

            ArrayList<ClimaDiario> registrosTramo = parsearRespuestaDiariaJson(
                    json, zona.getDepartamento(), "OPEN_METEO_ERA5"
            );
            serieUnida.addAll(registrosTramo);

            if (t < totalTramos - 1 && pausaEntrePeticionesNormalesMs > 0) {
                pausarConSoporteCancelacion(
                        pausaEntrePeticionesNormalesMs,
                        "pausa de 2 s entre peticiones normales (tramos)",
                        cancelado
                );
            }
        }

        return serieUnida;
    }

    /**
     * Ejecuta una petición HTTP con timeout configurable y hasta {@code maxReintentosPorPeticion} (4) reintentos
     * con espera creciente (60 s, 120 s, 180 s, 240 s) cuando ocurre HTTP 429 o un error de red.
     * Registra en consola el código HTTP y el cuerpo de error de cada petición fallida.
     */
    private String obtenerConReintentos(String url,
                                        int timeoutSegundos,
                                        String contextoDeptoTramo,
                                        ListenerProgreso listenerProgreso,
                                        int completadosActuales,
                                        int totalDepartamentos,
                                        BooleanSupplier cancelado) throws IOException {
        int totalIntentosPermitidos = 1 + maxReintentosPorPeticion;
        Throwable ultimoError = null;
        boolean ultimoFue429 = false;
        Duration duracionTimeout = Duration.ofSeconds(timeoutSegundos);

        for (int intento = 1; intento <= totalIntentosPermitidos; intento++) {
            if (cancelado != null && cancelado.getAsBoolean()) {
                throw new IOException("Descarga cancelada por el usuario.");
            }
            try {
                return clienteHttp.obtener(url, duracionTimeout);

            } catch (ExcepcionHttpOpenMeteo exHttp) {
                ultimoError = exHttp;
                ultimoFue429 = (exHttp.getTipoError() == ExcepcionHttpOpenMeteo.TipoError.LIMITE_USO_429
                        || exHttp.getCodigoHttp() == 429);
                String reason = exHttp.getMotivoServidor();
                if (reason == null || reason.isEmpty()) {
                    reason = extraerReasonOpenMeteo(exHttp.getCuerpoRespuesta());
                }

                System.err.printf(
                        "[ERROR HTTP Open-Meteo] %s (Intento %d/%d) -> Código HTTP: %d | Reason: %s | Cuerpo: %s%n",
                        contextoDeptoTramo, intento, totalIntentosPermitidos,
                        exHttp.getCodigoHttp(),
                        reason.isEmpty() ? "(sin campo reason)" : reason,
                        exHttp.getCuerpoRespuesta()
                );

                // Si es un error 4xx distinto de 429 (ej. 400 Bad Request), no tiene sentido reintentar
                if (exHttp.getCodigoHttp() >= 400 && exHttp.getCodigoHttp() < 500 && !ultimoFue429) {
                    throw new IOException(formatearMotivoParaUsuario(exHttp), exHttp);
                }

                if (intento <= maxReintentosPorPeticion) {
                    long esperaMs = calcularEsperaCrecienteMs(intento, exHttp.getRetryAfterSegundos());
                    notificarYPausarReintento(
                            contextoDeptoTramo, intento, maxReintentosPorPeticion,
                            esperaMs, formatearMotivoParaUsuario(exHttp),
                            listenerProgreso, completadosActuales, totalDepartamentos, cancelado
                    );
                }

            } catch (IOException exRed) {
                ultimoError = exRed;
                ultimoFue429 = false;

                System.err.printf(
                        "[ERROR RED Open-Meteo] %s (Intento %d/%d) -> %s: %s%n",
                        contextoDeptoTramo, intento, totalIntentosPermitidos,
                        exRed.getClass().getSimpleName(), exRed.getMessage()
                );

                if (intento <= maxReintentosPorPeticion) {
                    long esperaMs = calcularEsperaCrecienteMs(intento, -1L);
                    notificarYPausarReintento(
                            contextoDeptoTramo, intento, maxReintentosPorPeticion,
                            esperaMs, formatearMotivoParaUsuario(exRed),
                            listenerProgreso, completadosActuales, totalDepartamentos, cancelado
                    );
                }
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                throw new IOException("Descarga interrumpida.", ie);
            }
        }

        String motivoReal = formatearMotivoParaUsuario(ultimoError);
        if (ultimoFue429) {
            throw new ExcepcionLimite429Persistente(
                    "Límite de uso del servidor alcanzado tras " + maxReintentosPorPeticion
                            + " reintentos en " + contextoDeptoTramo + ": " + motivoReal,
                    ultimoError
            );
        }
        throw new IOException(
                "Falló " + contextoDeptoTramo + " tras " + maxReintentosPorPeticion + " reintentos: " + motivoReal,
                ultimoError
        );
    }

    private long calcularEsperaCrecienteMs(int numeroReintento, long retryAfterSegundos) {
        long esperaCreciente = esperaBaseReintentoMs * numeroReintento;
        if (retryAfterSegundos > 0 && esperaBaseReintentoMs >= 1000L) {
            long retryAfterMs = retryAfterSegundos * 1000L;
            return Math.max(esperaCreciente, retryAfterMs);
        }
        return esperaCreciente;
    }

    private void notificarYPausarReintento(String contextoDeptoTramo,
                                           int numeroReintento,
                                           int maxReintentos,
                                           long esperaMs,
                                           String motivo,
                                           ListenerProgreso listenerProgreso,
                                           int completadosActuales,
                                           int totalDepartamentos,
                                           BooleanSupplier cancelado) throws IOException {
        long segs = Math.max(1L, esperaMs / 1000L);
        String msgEspera = String.format(
                "%d de %d completados — %s en %s. Esperando %d s para reintento %d/%d...",
                completadosActuales, totalDepartamentos, motivo, contextoDeptoTramo,
                segs, numeroReintento, maxReintentos
        );
        System.out.println("[REINTENTO Open-Meteo] " + msgEspera);
        if (listenerProgreso != null) {
            listenerProgreso.alAvanzar(completadosActuales, totalDepartamentos, msgEspera);
        }
        pausarConSoporteCancelacion(esperaMs, "reintento " + numeroReintento + " (" + motivo + ")", cancelado);
    }

    private void pausarConSoporteCancelacion(long milisegundos, String motivo, BooleanSupplier cancelado) throws IOException {
        if (milisegundos <= 0) {
            return;
        }
        if (cancelado != null && cancelado.getAsBoolean()) {
            throw new IOException("Descarga cancelada por el usuario.");
        }
        try {
            estrategiaPausa.pausar(milisegundos, motivo);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new IOException("Descarga interrumpida durante la espera.", ie);
        }
    }

    /**
     * Excepción interna para señalar que el límite HTTP 429 persistió tras agotar los 4 reintentos.
     */
    public static class ExcepcionLimite429Persistente extends IOException {
        public ExcepcionLimite429Persistente(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /**
     * Devuelve la ruta del archivo de caché de climatología individual de un departamento en {@code datos/cache_historial}.
     */
    public Path obtenerRutaCacheDepartamento(String nombreDepartamento) {
        String clave = normalizarClaveArchivo(nombreDepartamento);
        return Path.of(carpetaCacheHistorial, clave + "_climatologia.csv");
    }

    /**
     * Devuelve la ruta del archivo de caché de historial diario de un departamento en {@code datos/cache_historial}.
     */
    public Path obtenerRutaCacheHistorialDiario(String nombreDepartamento) {
        String clave = normalizarClaveArchivo(nombreDepartamento);
        return Path.of(carpetaCacheHistorial, clave + "_historial.csv");
    }

    /**
     * Devuelve la ruta del archivo de caché de umbrales anuales de un departamento en {@code datos/cache_historial}.
     */
    public Path obtenerRutaCacheUmbralDepartamento(String nombreDepartamento) {
        String clave = normalizarClaveArchivo(nombreDepartamento);
        return Path.of(carpetaCacheHistorial, clave + "_umbrales.csv");
    }

    private String normalizarClaveArchivo(String texto) {
        if (texto == null) {
            return "DEPTO";
        }
        String sinTildes = Normalizer.normalize(texto.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return sinTildes.toUpperCase().replaceAll("[^A-Z0-9]+", "_");
    }

    /**
     * Lee la climatología guardada en caché para un departamento si existe y está completa (12 meses).
     */
    public ArrayList<Climatologia> leerClimatologiaCacheDepartamento(String nombreDepartamento) {
        Path archivo = obtenerRutaCacheDepartamento(nombreDepartamento);
        if (!Files.exists(archivo)) {
            return null;
        }
        try {
            ArrayList<Climatologia> leida = new LectorCSV().leerClimatologia(archivo.toString());
            if (leida.size() == 12) {
                return leida;
            }
        } catch (Exception e) {
            System.err.printf("[AVISO Cache] Archivo de caché corrupto para '%s', se volverá a descargar: %s%n",
                    nombreDepartamento, e.getMessage());
        }
        return null;
    }

    /**
     * Guarda en disco la climatología de un departamento en {@code datos/cache_historial/<DEPTO>_climatologia.csv}.
     */
    public void guardarClimatologiaCacheDepartamento(String nombreDepartamento,
                                                     List<Climatologia> climatologiaDepto) throws IOException {
        Path archivo = obtenerRutaCacheDepartamento(nombreDepartamento);
        guardarClimatologiaCsv(archivo.toString(), climatologiaDepto);
    }

    /**
     * Guarda en disco el historial diario de un departamento en {@code datos/cache_historial/<DEPTO>_historial.csv}.
     */
    public void guardarHistorialDiarioCacheDepartamento(String nombreDepartamento,
                                                        List<ClimaDiario> historialDiario) throws IOException {
        Path archivo = obtenerRutaCacheHistorialDiario(nombreDepartamento);
        guardarClimaDiarioCsv(archivo.toString(), historialDiario);
    }

    /**
     * Guarda en disco los umbrales anuales de un departamento en {@code datos/cache_historial/<DEPTO>_umbrales.csv}.
     */
    public void guardarUmbralCacheDepartamento(Path archivo, UmbralLluvia umbral) throws IOException {
        ArrayList<UmbralLluvia> unitaria = new ArrayList<>(1);
        unitaria.add(umbral);
        guardarUmbralesLluviaCsv(archivo.toString(), unitaria);
    }

    private ArrayList<Climatologia> ordenarSegunZonas(List<Zona> zonas, List<Climatologia> desordenadas) {
        ArrayList<Climatologia> ordenadas = new ArrayList<>(desordenadas.size());
        for (Zona z : zonas) {
            String depNorm = normalizarClaveArchivo(z.getDepartamento());
            for (Climatologia c : desordenadas) {
                if (normalizarClaveArchivo(c.getDepartamento()).equals(depNorm)) {
                    ordenadas.add(c);
                }
            }
        }
        return ordenadas;
    }

    public void guardarClimaDiarioCsv(String rutaDestinoCsv, List<ClimaDiario> registros) throws IOException {
        Path path = Path.of(rutaDestinoCsv);
        if (path.getParent() != null) {
            Files.createDirectories(path.getParent());
        }
        try (BufferedWriter bw = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            bw.write("# Datos reales descargados de Open-Meteo.com (CC BY 4.0)\n");
            bw.write("fecha,departamento,precip_mm,tmax_c,tmin_c,fuente\n");
            for (ClimaDiario c : registros) {
                bw.write(String.format(Locale.US, "%s,%s,%.2f,%.2f,%.2f,%s%n",
                        c.getFecha(),
                        c.getDepartamento(),
                        c.getPrecipMm(),
                        c.getTmaxC(),
                        c.getTminC(),
                        c.getFuente()));
            }
        }
    }

    public void guardarClimatologiaCsv(String rutaDestinoCsv, List<Climatologia> lista) throws IOException {
        Path path = Path.of(rutaDestinoCsv);
        if (path.getParent() != null) {
            Files.createDirectories(path.getParent());
        }
        try (BufferedWriter bw = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            bw.write("# Climatología calculada a partir del reanálisis histórico ERA5 de Open-Meteo.com (CC BY 4.0)\n");
            bw.write("departamento,mes,precip_media,precip_desv,p90,p95,tmax_media,tmax_desv\n");
            for (Climatologia c : lista) {
                bw.write(String.format(Locale.US, "%s,%d,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f%n",
                        c.getDepartamento(),
                        c.getMes(),
                        c.getPrecipMedia(),
                        c.getPrecipDesv(),
                        c.getP90(),
                        c.getP95(),
                        c.getTmaxMedia(),
                        c.getTmaxDesv()));
            }
        }
    }

    /**
     * Guarda en disco el archivo {@code datos/umbrales_lluvia.csv} con los percentiles anuales P50, P90, P95 y P99
     * de lluvia diaria sobre días lluviosos ({@code >= umbral_dia_lluvioso}).
     */
    public void guardarUmbralesLluviaCsv(String rutaDestinoCsv, List<UmbralLluvia> umbrales) {
        try {
            Path path = Path.of(rutaDestinoCsv);
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            try (BufferedWriter bw = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                bw.write("# Umbrales anuales de precipitación diaria (P50, P90, P95, P99 en mm sobre días lluviosos >= "
                        + String.format(Locale.US, "%.1f", configuracion.getUmbralDiaLluvioso())
                        + " mm)\n");
                bw.write("# Metodología: SENAMHI Dirección Regional de Cajamarca (Cuenca del río Chicama, sección 5.4)\n");
                bw.write("# Calculados sobre reanálisis ERA5 de Open-Meteo.com (CC BY 4.0) en el punto de la capital departamental\n");
                bw.write("departamento,p50,p90,p95,p99\n");
                for (UmbralLluvia u : umbrales) {
                    bw.write(String.format(Locale.US, "%s,%.2f,%.2f,%.2f,%.2f%n",
                            u.getDepartamento(),
                            u.getP50(),
                            u.getP90(),
                            u.getP95(),
                            u.getP99()));
                }
            }
        } catch (IOException e) {
            throw new RuntimeException("Error al escribir el archivo de umbrales de lluvia: " + rutaDestinoCsv, e);
        }
    }

    private double calcularMedia(List<Double> valores, double valorPorDefecto) {
        if (valores == null || valores.isEmpty()) {
            return valorPorDefecto;
        }
        double suma = 0.0;
        for (double v : valores) {
            suma += v;
        }
        return suma / valores.size();
    }

    private double calcularDesviacionEstandar(List<Double> valores, double media, double valorPorDefecto) {
        if (valores == null || valores.size() < 2) {
            return valorPorDefecto;
        }
        double sumaCuadrados = 0.0;
        for (double v : valores) {
            double diff = v - media;
            sumaCuadrados += diff * diff;
        }
        return Math.sqrt(sumaCuadrados / valores.size());
    }

    /**
     * Calcula el percentil {@code p} (0 a 100) sobre una lista previamente ordenada de forma ascendente
     * mediante interpolación lineal.
     */
    public double calcularPercentilOrdenado(List<Double> ordenados, double percentil) {
        if (ordenados == null || ordenados.isEmpty()) {
            return 0.0;
        }
        if (ordenados.size() == 1) {
            return ordenados.get(0);
        }
        double pos = (percentil / 100.0) * (ordenados.size() - 1);
        int idxInf = (int) Math.floor(pos);
        int idxSup = (int) Math.ceil(pos);
        if (idxInf == idxSup) {
            return ordenados.get(idxInf);
        }
        double fraccion = pos - idxInf;
        return ordenados.get(idxInf) + fraccion * (ordenados.get(idxSup) - ordenados.get(idxInf));
    }

    private double redondear2Decimales(double val) {
        return Math.round(val * 100.0) / 100.0;
    }
}
