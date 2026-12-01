package modelo;

/**
 * Categorías de intensidad de precipitación diaria (24 horas) basadas en percentiles
 * anuales de días lluviosos (P50, P90, P95 y P99), siguiendo la metodología de:
 * SENAMHI Dirección Regional de Cajamarca, "Determinación de umbrales de temperatura
 * y precipitación de la cuenca del río Chicama", sección 5.4.
 *
 * Clasificación de la lluvia de 24 h:
 * - {@link #LIGERA}: hasta P50 ({@code <= P50}).
 * - {@link #MODERADA}: P50 a P90 ({@code > P50} y {@code < P90}).
 * - {@link #FUERTE}: P90 a P95 ({@code >= P90} y {@code < P95}).
 * - {@link #MUY_FUERTE}: P95 a P99 ({@code >= P95} y {@code < P99}).
 * - {@link #EXTRAORDINARIA}: desde P99 ({@code >= P99}).
 */
public enum CategoriaLluvia {
    LIGERA("Ligera", "Lluvia ligera para esta zona", NivelRiesgo.MEDIO),
    MODERADA("Moderada", "Lluvia moderada para esta zona", NivelRiesgo.MEDIO),
    FUERTE("Fuerte", "Lluvia fuerte para esta zona", NivelRiesgo.ALTO),
    MUY_FUERTE("Muy fuerte", "Lluvia muy fuerte para esta zona", NivelRiesgo.CRITICO),
    EXTRAORDINARIA("Extraordinaria", "Lluvia extraordinaria para esta zona", NivelRiesgo.CRITICO);

    private final String etiqueta;
    private final String fraseSenamhi;
    private final NivelRiesgo topePorDefecto;

    CategoriaLluvia(String etiqueta, String fraseSenamhi, NivelRiesgo topePorDefecto) {
        this.etiqueta = etiqueta;
        this.fraseSenamhi = fraseSenamhi;
        this.topePorDefecto = topePorDefecto;
    }

    /**
     * Nombre corto de la categoría ("Ligera", "Moderada", "Fuerte", "Muy fuerte", "Extraordinaria").
     */
    public String getEtiqueta() {
        return etiqueta;
    }

    /**
     * Redacción de SENAMHI para mostrar en el panel de detalle (p. ej. "Lluvia fuerte para esta zona").
     */
    public String getFraseSenamhi() {
        return fraseSenamhi;
    }

    /**
     * Nivel máximo de riesgo permitido por defecto para esta categoría de lluvia.
     */
    public NivelRiesgo getTopePorDefecto() {
        return topePorDefecto;
    }

    @Override
    public String toString() {
        return etiqueta;
    }
}
