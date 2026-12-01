package modelo;

/**
 * Representa los parámetros climatológicos históricos normales y extremos de un
 * departamento para un mes específico (1 a 12).
 * Corresponde a una fila de climatologia.csv:
 * departamento, mes, precip_media, precip_desv, p90, p95, tmax_media, tmax_desv
 */
public class Climatologia {

    private final String departamento;
    private final int mes;
    private final double precipMedia;
    private final double precipDesv;
    private final double p90;
    private final double p95;
    private final double tmaxMedia;
    private final double tmaxDesv;

    /**
     * Constructor de Climatologia.
     *
     * @param departamento Nombre del departamento.
     * @param mes          Mes del año (1 = Enero ... 12 = Diciembre).
     * @param precipMedia  Precipitación diaria media histórica para ese mes (mm).
     * @param precipDesv   Desviación estándar de la precipitación diaria (mm).
     * @param p90          Percentil 90 de precipitación diaria (mm).
     * @param p95          Percentil 95 de precipitación diaria (mm).
     * @param tmaxMedia    Temperatura máxima media histórica (°C).
     * @param tmaxDesv     Desviación estándar de la temperatura máxima (°C).
     */
    public Climatologia(String departamento, int mes, double precipMedia, double precipDesv,
                        double p90, double p95, double tmaxMedia, double tmaxDesv) {
        this.departamento = departamento.trim();
        this.mes = mes;
        this.precipMedia = precipMedia;
        this.precipDesv = precipDesv;
        this.p90 = p90;
        this.p95 = p95;
        this.tmaxMedia = tmaxMedia;
        this.tmaxDesv = tmaxDesv;
    }

    /**
     * Genera la clave única normalizada para indexar en {@link estructuras.TablaHash}.
     *
     * @param departamento Nombre del departamento.
     * @param mes          Mes (1-12).
     * @return Clave en formato "DEPARTAMENTO#MES".
     */
    public static String generarClave(String departamento, int mes) {
        return departamento.trim().toUpperCase() + "#" + mes;
    }

    public String getDepartamento() {
        return departamento;
    }

    public int getMes() {
        return mes;
    }

    public double getPrecipMedia() {
        return precipMedia;
    }

    public double getPrecipDesv() {
        return precipDesv;
    }

    public double getP90() {
        return p90;
    }

    public double getP95() {
        return p95;
    }

    public double getTmaxMedia() {
        return tmaxMedia;
    }

    public double getTmaxDesv() {
        return tmaxDesv;
    }

    @Override
    public String toString() {
        return String.format("%-15s | Mes: %2d | PrecipMedia: %5.1f mm (Desv: %4.1f, P90: %5.1f, P95: %5.1f) | TmaxMedia: %4.1f °C (Desv: %3.1f)",
                departamento, mes, precipMedia, precipDesv, p90, p95, tmaxMedia, tmaxDesv);
    }
}
