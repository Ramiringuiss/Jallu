package modelo;

/**
 * Fuente activa de datos en el sistema.
 * IMPORTANTE: Nunca se mezclan datos de EJEMPLO con datos REALES en el mismo mapa.
 */
public enum FuenteDatos {
    EJEMPLO("Datos de Ejemplo (No reales)"),
    REALES("Datos Reales (Open-Meteo)");

    private final String etiqueta;

    FuenteDatos(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() {
        return etiqueta;
    }

    @Override
    public String toString() {
        return etiqueta;
    }
}
