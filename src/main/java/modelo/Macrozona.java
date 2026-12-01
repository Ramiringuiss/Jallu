package modelo;

import java.text.Normalizer;

/**
 * Macrozonas climáticas e hidrológicas del Perú para aplicar factores diferenciados
 * según el estado del ENFEN (configurable en {@code datos/configuracion_riesgo.properties}):
 *
 * - {@link #NORTE}: Tumbes, Piura, Lambayeque, La Libertad, Cajamarca.
 * - {@link #CENTRO}: Áncash, Lima, Callao, Ica, Huánuco, Pasco, Junín, Huancavelica.
 * - {@link #SUR}: Arequipa, Moquegua, Tacna, Puno, Cusco, Apurímac, Ayacucho, Madre de Dios.
 * - {@link #AMAZONIA}: Loreto, Ucayali, San Martín, Amazonas.
 */
public enum Macrozona {
    NORTE("NORTE", "norte"),
    CENTRO("CENTRO", "centro"),
    SUR("SUR", "sur"),
    AMAZONIA("AMAZONÍA", "amazonia");

    private final String etiqueta;
    private final String clavePropiedad;

    Macrozona(String etiqueta, String clavePropiedad) {
        this.etiqueta = etiqueta;
        this.clavePropiedad = clavePropiedad;
    }

    public String getEtiqueta() {
        return etiqueta;
    }

    public String getClavePropiedad() {
        return clavePropiedad;
    }

    /**
     * Convierte un texto libre (con o sin tildes) a su {@link Macrozona} correspondiente.
     */
    public static Macrozona desdeTexto(String texto) {
        if (texto == null) {
            return NORTE;
        }
        String norm = normalizarTexto(texto);
        return switch (norm) {
            case "NORTE" -> NORTE;
            case "CENTRO" -> CENTRO;
            case "SUR" -> SUR;
            case "AMAZONIA" -> AMAZONIA;
            default -> NORTE;
        };
    }

    public static String normalizarTexto(String texto) {
        if (texto == null) {
            return "";
        }
        String sinTildes = Normalizer.normalize(texto.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return sinTildes.toUpperCase();
    }
}
