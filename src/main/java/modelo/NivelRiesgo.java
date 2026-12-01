package modelo;

/**
 * Niveles de riesgo ante el Fenómeno El Niño según el índice R (0 - 100):
 * 0-25 BAJO, 26-50 MEDIO, 51-75 ALTO, 76-100 CRITICO.
 * Los umbrales exactos y el nivel mínimo para generar alerta son parametrizables
 * mediante {@link ConfiguracionRiesgo}.
 */
public enum NivelRiesgo {
    BAJO("BAJO", "Verde", 1),
    MEDIO("MEDIO", "Amarillo", 2),
    ALTO("ALTO", "Naranja", 3),
    CRITICO("CRÍTICO", "Rojo", 4);

    private final String etiqueta;
    private final String colorSenamhi;
    private final int severidad;

    NivelRiesgo(String etiqueta, String colorSenamhi, int severidad) {
        this.etiqueta = etiqueta;
        this.colorSenamhi = colorSenamhi;
        this.severidad = severidad;
    }

    public String getEtiqueta() {
        return etiqueta;
    }

    /**
     * Nombre del nivel en la escala cromática de avisos meteorológicos de SENAMHI
     * (Verde, Amarillo, Naranja, Rojo).
     */
    public String getColorSenamhi() {
        return colorSenamhi;
    }

    public int getSeveridad() {
        return severidad;
    }

    /**
     * Alias de {@link #getSeveridad()} usado para comparar prioridad de niveles.
     */
    public int getPrioridad() {
        return severidad;
    }

    /**
     * Devuelve el máximo entre dos niveles de riesgo según su severidad/prioridad.
     */
    public static NivelRiesgo maximo(NivelRiesgo a, NivelRiesgo b) {
        if (a == null) {
            return (b != null) ? b : BAJO;
        }
        if (b == null) {
            return a;
        }
        return (a.severidad >= b.severidad) ? a : b;
    }

    /**
     * Indica si este nivel de riesgo alcanza o supera el nivel mínimo requerido para alertar.
     *
     * @param minimo Nivel mínimo configurado (por defecto MEDIO).
     * @return true si este nivel es mayor o igual en severidad al nivel mínimo.
     */
    public boolean superaOIguala(NivelRiesgo minimo) {
        if (minimo == null) {
            return this.severidad >= MEDIO.severidad;
        }
        return this.severidad >= minimo.severidad;
    }

    /**
     * Convierte una cadena de texto al NivelRiesgo correspondiente.
     * Acepta tanto las etiquetas del sistema ("BAJO", "MEDIO", "ALTO", "CRITICO")
     * como los colores de avisos oficiales de SENAMHI ("VERDE", "AMARILLO", "NARANJA", "ROJO").
     *
     * @param texto Nombre, etiqueta o color del nivel.
     * @return NivelRiesgo correspondiente (por defecto MEDIO si no coincide).
     */
    public static NivelRiesgo desdeTexto(String texto) {
        if (texto == null) {
            return MEDIO;
        }
        String limpio = texto.trim().toUpperCase()
                .replace("Í", "I")
                .replace(" ", "_");
        if (limpio.contains("VERDE")) {
            return BAJO;
        }
        if (limpio.contains("AMARILLO")) {
            return MEDIO;
        }
        if (limpio.contains("NARANJA")) {
            return ALTO;
        }
        if (limpio.contains("ROJO")) {
            return CRITICO;
        }
        for (NivelRiesgo nivel : values()) {
            if (nivel.name().equals(limpio) || nivel.etiqueta.equalsIgnoreCase(texto.trim())) {
                return nivel;
            }
        }
        return MEDIO;
    }
}
