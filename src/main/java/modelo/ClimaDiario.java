package modelo;

import java.time.LocalDate;

/**
 * Representa un registro meteorológico o pronóstico diario de un departamento.
 * Corresponde a una fila de clima_diario.csv:
 * fecha, departamento, precip_mm, tmax_c, tmin_c, fuente
 *
 * Implementa {@link Comparable} ordenando por milímetros de precipitación (precip_mm)
 * para ser indexado directamente en el {@link estructuras.ArbolBST} y responder consultas
 * de rango ("días con más de X mm de lluvia").
 */
public class ClimaDiario implements Comparable<ClimaDiario> {

    private final LocalDate fecha;
    private final String departamento;
    private final double precipMm;
    private final double tmaxC;
    private final double tminC;
    private final String fuente;

    /**
     * Constructor principal de ClimaDiario.
     *
     * @param fecha        Fecha del registro (ISO YYYY-MM-DD).
     * @param departamento Nombre del departamento.
     * @param precipMm     Precipitación acumulada diaria en milímetros (mm).
     * @param tmaxC        Temperatura máxima en grados Celsius (°C).
     * @param tminC        Temperatura mínima en grados Celsius (°C).
     * @param fuente       Fuente del dato (marcada como DATOS DE EJEMPLO).
     */
    public ClimaDiario(LocalDate fecha, String departamento, double precipMm,
                       double tmaxC, double tminC, String fuente) {
        this.fecha = fecha;
        this.departamento = departamento.trim();
        this.precipMm = precipMm;
        this.tmaxC = tmaxC;
        this.tminC = tminC;
        this.fuente = fuente.trim();
    }

    /**
     * Crea una instancia umbral ficticia únicamente para realizar búsquedas por rango
     * de precipitación dentro del {@link estructuras.ArbolBST}.
     *
     * @param precipUmbralMm Milímetros de lluvia umbral.
     * @return Instancia de comparación para consultas en el BST.
     */
    public static ClimaDiario crearUmbralPrecipitacion(double precipUmbralMm) {
        return new ClimaDiario(LocalDate.MIN, "", precipUmbralMm, 0.0, 0.0, "UMBRAL");
    }

    public LocalDate getFecha() {
        return fecha;
    }

    public String getDepartamento() {
        return departamento;
    }

    public double getPrecipMm() {
        return precipMm;
    }

    public double getTmaxC() {
        return tmaxC;
    }

    public double getTminC() {
        return tminC;
    }

    public String getFuente() {
        return fuente;
    }

    /**
     * Compara dos registros diarios por su precipitación en milímetros (precip_mm).
     */
    @Override
    public int compareTo(ClimaDiario otro) {
        return Double.compare(this.precipMm, otro.precipMm);
    }

    @Override
    public String toString() {
        return String.format("%s | %-15s | Lluvia: %6.1f mm | Tmáx: %4.1f °C | Tmín: %4.1f °C | Fuente: %s",
                fecha, departamento, precipMm, tmaxC, tminC, fuente);
    }
}
