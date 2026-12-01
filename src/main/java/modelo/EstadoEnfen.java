package modelo;

/**
 * Estados oficiales de vigilancia del Estudio Nacional del Fenómeno El Niño (ENFEN).
 * Su factor de ajuste se carga desde el archivo de configuración externo.
 */
public enum EstadoEnfen {
    NO_ACTIVO("No Activo"),
    VIGILANCIA("Vigilancia"),
    ALERTA("Alerta");

    private final String etiqueta;

    EstadoEnfen(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() {
        return etiqueta;
    }

    /**
     * Convierte una cadena de texto al estado ENFEN correspondiente.
     *
     * @param texto Nombre o código del estado.
     * @return EstadoEnfen correspondiente (por defecto NO_ACTIVO si no coincide).
     */
    public static EstadoEnfen desdeTexto(String texto) {
        if (texto == null) {
            return NO_ACTIVO;
        }
        String limpio = texto.trim().toUpperCase().replace(" ", "_");
        for (EstadoEnfen estado : values()) {
            if (estado.name().equals(limpio) || estado.etiqueta.equalsIgnoreCase(texto.trim())) {
                return estado;
            }
        }
        return NO_ACTIVO;
    }
}
