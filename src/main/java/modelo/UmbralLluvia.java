package modelo;

import java.util.Locale;

/**
 * Representa los umbrales anuales de precipitación diaria (en milímetros) de un departamento
 * calculados a partir de los percentiles P50, P90, P95 y P99 sobre días lluviosos
 * ({@code precip_mm >= umbral_dia_lluvioso}), siguiendo la metodología de:
 * SENAMHI Dirección Regional de Cajamarca, "Determinación de umbrales de temperatura
 * y precipitación de la cuenca del río Chicama", sección 5.4.
 *
 * Se almacena en {@code datos/umbrales_lluvia.csv} con las columnas:
 * {@code departamento,p50,p90,p95,p99}.
 */
public class UmbralLluvia {

    private final String departamento;
    private final double p50;
    private final double p90;
    private final double p95;
    private final double p99;

    public UmbralLluvia(String departamento, double p50, double p90, double p95, double p99) {
        if (departamento == null || departamento.trim().isEmpty()) {
            throw new IllegalArgumentException("El nombre del departamento no puede ser vacío.");
        }
        this.departamento = departamento.trim();
        this.p50 = Math.max(0.0, p50);
        this.p90 = Math.max(this.p50, p90);
        this.p95 = Math.max(this.p90, p95);
        this.p99 = Math.max(this.p95, p99);
    }

    public String getDepartamento() {
        return departamento;
    }

    public double getP50() {
        return p50;
    }

    public double getP90() {
        return p90;
    }

    public double getP95() {
        return p95;
    }

    public double getP99() {
        return p99;
    }

    /**
     * Clasifica la lluvia de 24 horas en una de las 5 categorías de intensidad de SENAMHI:
     * - Ligera: hasta P50 ({@code <= P50})
     * - Moderada: P50 a P90 ({@code > P50} y {@code < P90})
     * - Fuerte: P90 a P95 ({@code >= P90} y {@code < P95})
     * - Muy fuerte: P95 a P99 ({@code >= P95} y {@code < P99})
     * - Extraordinaria: desde P99 ({@code >= P99})
     */
    public CategoriaLluvia clasificarPrecipitacion24h(double precip24Mm) {
        if (precip24Mm >= p99) {
            return CategoriaLluvia.EXTRAORDINARIA;
        }
        if (precip24Mm >= p95) {
            return CategoriaLluvia.MUY_FUERTE;
        }
        if (precip24Mm >= p90) {
            return CategoriaLluvia.FUERTE;
        }
        if (precip24Mm > p50) {
            return CategoriaLluvia.MODERADA;
        }
        return CategoriaLluvia.LIGERA;
    }

    /**
     * Formatea los 4 umbrales anuales del departamento en milímetros para mostrarse en la interfaz.
     */
    public String formatearResumenUmbralesMm() {
        return String.format(Locale.US,
                "P50: %.1f mm · P90: %.1f mm · P95: %.1f mm · P99: %.1f mm",
                p50, p90, p95, p99);
    }

    @Override
    public String toString() {
        return String.format(Locale.US,
                "%s [P50=%.2f mm, P90=%.2f mm, P95=%.2f mm, P99=%.2f mm]",
                departamento, p50, p90, p95, p99);
    }
}
