package datos;

import java.io.IOException;

/**
 * Excepción detallada para errores en peticiones HTTP hacia Open-Meteo.
 * Distingue claramente entre:
 * - {@link TipoError#LIMITE_USO_429}: Código HTTP 429 (límite de tasa alcanzado), incluyendo el valor de Retry-After.
 * - {@link TipoError#TIEMPO_ESPERA_AGOTADO}: Timeout de conexión o lectura agotado.
 * - {@link TipoError#SIN_CONEXION}: Sin conexión a internet o DNS inalcanzable.
 * - {@link TipoError#ERROR_SERVIDOR_HTTP}: Otro código de estado HTTP no exitoso (400, 500, etc.) con su cuerpo y campo "reason".
 */
public class ExcepcionHttpOpenMeteo extends IOException {

    public enum TipoError {
        LIMITE_USO_429("Límite de uso del servidor (429)"),
        TIEMPO_ESPERA_AGOTADO("Tiempo de espera agotado"),
        SIN_CONEXION("Sin conexión a internet"),
        ERROR_SERVIDOR_HTTP("Error HTTP del servidor");

        private final String descripcion;

        TipoError(String descripcion) {
            this.descripcion = descripcion;
        }

        public String getDescripcion() {
            return descripcion;
        }
    }

    private final TipoError tipoError;
    private final int codigoHttp;
    private final String cuerpoRespuesta;
    private final String motivoServidor;
    private final long retryAfterSegundos;

    public ExcepcionHttpOpenMeteo(TipoError tipoError, int codigoHttp,
                                  String cuerpoRespuesta, String motivoServidor,
                                  long retryAfterSegundos, String mensaje, Throwable causa) {
        super(mensaje, causa);
        this.tipoError = tipoError;
        this.codigoHttp = codigoHttp;
        this.cuerpoRespuesta = cuerpoRespuesta != null ? cuerpoRespuesta : "";
        this.motivoServidor = motivoServidor != null ? motivoServidor : "";
        this.retryAfterSegundos = retryAfterSegundos;
    }

    public ExcepcionHttpOpenMeteo(TipoError tipoError, int codigoHttp,
                                  String cuerpoRespuesta, String motivoServidor,
                                  long retryAfterSegundos, String mensaje) {
        this(tipoError, codigoHttp, cuerpoRespuesta, motivoServidor, retryAfterSegundos, mensaje, null);
    }

    public TipoError getTipoError() {
        return tipoError;
    }

    public int getCodigoHttp() {
        return codigoHttp;
    }

    public String getCuerpoRespuesta() {
        return cuerpoRespuesta;
    }

    public String getMotivoServidor() {
        return motivoServidor;
    }

    public long getRetryAfterSegundos() {
        return retryAfterSegundos;
    }
}
