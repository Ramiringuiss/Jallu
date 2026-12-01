package datos;

import modelo.ClimaDiario;
import modelo.Climatologia;
import modelo.UmbralLluvia;
import modelo.Zona;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Locale;

/**
 * Generador de datos sintéticos para los 25 departamentos del Perú (24 departamentos +
 * Provincia Constitucional del Callao).
 *
 * REGLA OBLIGATORIA DEL PROYECTO:
 * - Todos los archivos sintéticos están claramente etiquetados como
 *   "DATOS DE EJEMPLO, no reales" tanto en el nombre del archivo como en sus comentarios internos.
 * - También mantiene sincronizadas las copias con los nombres estándar
 *   ({@code zonas.csv}, {@code clima_diario.csv}, {@code climatologia.csv}) en la carpeta {@code datos/}
 *   para que cualquier módulo pueda leerlos por ruta estándar o por ruta explícita de ejemplo.
 */
public class GeneradorDatosEjemplo {

    public static final String COMENTARIO_AVISO_EJEMPLO =
            "# =================================================================================\n" +
            "# AVISO IMPORTANTE: ESTE ARCHIVO CONTIENE DATOS DE EJEMPLO, NO REALES.\n" +
            "# Generado con fines académicos y de prueba para el curso de Estructura de Datos.\n" +
            "# No utilizar para toma de decisiones reales de emergencia.\n" +
            "# =================================================================================\n";

    public static final String RUTA_ZONAS_EJEMPLO = "datos/zonas_DATOS_DE_EJEMPLO_NO_REALES.csv";
    public static final String RUTA_CLIMA_DIARIO_EJEMPLO = "datos/clima_diario_DATOS_DE_EJEMPLO_NO_REALES.csv";
    public static final String RUTA_CLIMATOLOGIA_EJEMPLO = "datos/climatologia_DATOS_DE_EJEMPLO_NO_REALES.csv";
    public static final String RUTA_UMBRALES_LLUVIA_EJEMPLO = "datos/umbrales_lluvia_DATOS_DE_EJEMPLO_NO_REALES.csv";

    public static final String RUTA_ZONAS_ESTANDAR = "datos/zonas.csv";
    public static final String RUTA_CLIMA_DIARIO_ESTANDAR = "datos/clima_diario.csv";
    public static final String RUTA_CLIMATOLOGIA_ESTANDAR = "datos/climatologia.csv";
    public static final String RUTA_UMBRALES_LLUVIA_ESTANDAR = "datos/umbrales_lluvia.csv";

    /**
     * Genera los archivos CSV de datos de ejemplo si aún no existen en el directorio {@code datos/}.
     * No sobrescribe nunca los archivos estándar ({@code clima_diario.csv}, {@code climatologia.csv},
     * {@code umbrales_lluvia.csv}) si ya contienen datos reales.
     */
    public void asegurarDatosEjemplo() {
        try {
            Files.createDirectories(Path.of("datos"));
            if (!Files.exists(Path.of(RUTA_ZONAS_EJEMPLO))
                    || !Files.exists(Path.of(RUTA_CLIMA_DIARIO_EJEMPLO))
                    || !Files.exists(Path.of(RUTA_CLIMATOLOGIA_EJEMPLO))
                    || !Files.exists(Path.of(RUTA_UMBRALES_LLUVIA_EJEMPLO))) {
                ArrayList<Zona> zonas = construir25Departamentos();
                ArrayList<Climatologia> climatologias = construirClimatologiaEjemplo(zonas);
                ArrayList<ClimaDiario> registrosDiarios = construirClimaDiarioEjemplo(zonas, climatologias);
                ArrayList<UmbralLluvia> umbralesEjemplo = construirUmbralesLluviaEjemplo(zonas);

                escribirZonas(RUTA_ZONAS_EJEMPLO, zonas);
                escribirClimatologia(RUTA_CLIMATOLOGIA_EJEMPLO, climatologias);
                escribirClimaDiario(RUTA_CLIMA_DIARIO_EJEMPLO, registrosDiarios);
                escribirUmbralesLluvia(RUTA_UMBRALES_LLUVIA_EJEMPLO, umbralesEjemplo);

                if (!Files.exists(Path.of(RUTA_ZONAS_ESTANDAR))) {
                    escribirZonas(RUTA_ZONAS_ESTANDAR, zonas);
                }
                if (!Files.exists(Path.of(RUTA_CLIMATOLOGIA_ESTANDAR))) {
                    escribirClimatologia(RUTA_CLIMATOLOGIA_ESTANDAR, climatologias);
                }
                if (!Files.exists(Path.of(RUTA_CLIMA_DIARIO_ESTANDAR))) {
                    escribirClimaDiario(RUTA_CLIMA_DIARIO_ESTANDAR, registrosDiarios);
                }
                if (!Files.exists(Path.of(RUTA_UMBRALES_LLUVIA_ESTANDAR))) {
                    escribirUmbralesLluvia(RUTA_UMBRALES_LLUVIA_ESTANDAR, umbralesEjemplo);
                }
            }
        } catch (IOException e) {
            throw new RuntimeException("Error al asegurar los archivos de datos de ejemplo.", e);
        }
    }

    /**
     * Genera y escribe en disco todos los conjuntos de datos de ejemplo (tanto con sufijo explícito
     * como en las rutas estándar de trabajo).
     */
    public void generarTodosLosArchivos() {
        generarTodosLosArchivos(
                RUTA_ZONAS_EJEMPLO,
                RUTA_CLIMATOLOGIA_EJEMPLO,
                RUTA_CLIMA_DIARIO_EJEMPLO
        );
        generarTodosLosArchivos(
                RUTA_ZONAS_ESTANDAR,
                RUTA_CLIMATOLOGIA_ESTANDAR,
                RUTA_CLIMA_DIARIO_ESTANDAR
        );
    }

    /**
     * Genera los archivos CSV en las rutas especificadas.
     */
    public void generarTodosLosArchivos(String rutaZonas, String rutaClimatologia, String rutaClimaDiario) {
        ArrayList<Zona> zonas = construir25Departamentos();
        ArrayList<Climatologia> climatologias = construirClimatologiaEjemplo(zonas);
        ArrayList<ClimaDiario> registrosDiarios = construirClimaDiarioEjemplo(zonas, climatologias);
        ArrayList<UmbralLluvia> umbrales = construirUmbralesLluviaEjemplo(zonas);

        escribirZonas(rutaZonas, zonas);
        escribirClimatologia(rutaClimatologia, climatologias);
        escribirClimaDiario(rutaClimaDiario, registrosDiarios);
        escribirUmbralesLluvia(RUTA_UMBRALES_LLUVIA_EJEMPLO, umbrales);
        if (!Files.exists(Path.of(RUTA_UMBRALES_LLUVIA_ESTANDAR))) {
            escribirUmbralesLluvia(RUTA_UMBRALES_LLUVIA_ESTANDAR, umbrales);
        }
    }

    /**
     * Construye la lista con las 25 jurisdicciones departamentales del Perú
     * (24 departamentos + Provincia Constitucional del Callao).
     */
    public ArrayList<Zona> construir25Departamentos() {
        ArrayList<Zona> z = new ArrayList<>(25);
        // Costa Norte (alta vulnerabilidad a El Niño Costero)
        z.add(new Zona("Tumbes", "Tumbes", -3.5669, -80.4515, 6, "Costa"));
        z.add(new Zona("Piura", "Piura", -5.1945, -80.6328, 36, "Costa"));
        z.add(new Zona("Lambayeque", "Chiclayo", -6.7714, -79.8409, 27, "Costa"));
        z.add(new Zona("La Libertad", "Trujillo", -8.1160, -79.0300, 34, "Costa"));

        // Costa Centro y Sur
        z.add(new Zona("Ancash", "Huaraz", -9.5278, -77.5278, 3052, "Sierra"));
        z.add(new Zona("Lima", "Lima", -12.0464, -77.0428, 154, "Costa"));
        z.add(new Zona("Callao", "Callao", -12.0566, -77.1181, 7, "Costa"));
        z.add(new Zona("Ica", "Ica", -14.0678, -75.7286, 406, "Costa"));
        z.add(new Zona("Arequipa", "Arequipa", -16.4090, -71.5375, 2335, "Sierra"));
        z.add(new Zona("Moquegua", "Moquegua", -17.1983, -70.9357, 1410, "Costa"));
        z.add(new Zona("Tacna", "Tacna", -18.0146, -70.2536, 562, "Costa"));

        // Sierra y Selva Norte / Nororiente
        z.add(new Zona("Cajamarca", "Cajamarca", -7.1638, -78.5003, 2750, "Sierra"));
        z.add(new Zona("Amazonas", "Chachapoyas", -6.2317, -77.8690, 2335, "Selva"));
        z.add(new Zona("San Martin", "Moyobamba", -6.0342, -76.9717, 860, "Selva"));
        z.add(new Zona("Loreto", "Iquitos", -3.7491, -73.2538, 106, "Selva"));

        // Sierra Central y Sur / Amazonía Sur
        z.add(new Zona("Huanuco", "Huanuco", -9.9306, -76.2422, 1894, "Sierra"));
        z.add(new Zona("Pasco", "Cerro de Pasco", -10.6675, -76.2567, 4330, "Sierra"));
        z.add(new Zona("Junin", "Huancayo", -12.0651, -75.2049, 3259, "Sierra"));
        z.add(new Zona("Huancavelica", "Huancavelica", -12.7861, -74.9764, 3676, "Sierra"));
        z.add(new Zona("Ayacucho", "Ayacucho", -13.1588, -74.2239, 2761, "Sierra"));
        z.add(new Zona("Apurimac", "Abancay", -13.6339, -72.8814, 2377, "Sierra"));
        z.add(new Zona("Cusco", "Cusco", -13.5320, -71.9675, 3399, "Sierra"));
        z.add(new Zona("Puno", "Puno", -15.8402, -70.0219, 3827, "Sierra"));
        z.add(new Zona("Ucayali", "Pucallpa", -8.3791, -74.5539, 154, "Selva"));
        z.add(new Zona("Madre de Dios", "Puerto Maldonado", -12.5933, -69.1891, 183, "Selva"));

        return z;
    }

    /**
     * Construye los umbrales anuales de ejemplo (P50, P90, P95, P99 en mm sobre días lluviosos)
     * coherentes con los perfiles de lluvia sintéticos de los 25 departamentos.
     */
    public ArrayList<UmbralLluvia> construirUmbralesLluviaEjemplo(ArrayList<Zona> zonas) {
        ArrayList<UmbralLluvia> lista = new ArrayList<>();
        for (Zona z : zonas) {
            String dep = z.getDepartamento();
            double p50;
            double p90;
            double p95;
            double p99;

            if (dep.equals("Tumbes") || dep.equals("Piura") || dep.equals("Lambayeque") || dep.equals("La Libertad")) {
                p50 = 10.0;
                p90 = 28.0;
                p95 = 45.0;
                p99 = 68.0;
            } else if ("Costa".equalsIgnoreCase(z.getRegionNatural())) {
                p50 = 3.0;
                p90 = 8.0;
                p95 = 15.0;
                p99 = 24.0;
            } else if ("Sierra".equalsIgnoreCase(z.getRegionNatural())) {
                p50 = 6.5;
                p90 = 18.0;
                p95 = 26.0;
                p99 = 38.0;
            } else {
                // Selva
                p50 = 12.0;
                p90 = 32.0;
                p95 = 46.0;
                p99 = 65.0;
            }
            lista.add(new UmbralLluvia(dep, p50, p90, p95, p99));
        }
        return lista;
    }

    /**
     * Construye los perfiles climatológicos mensuales de ejemplo (meses 1 a 12) para los 25 departamentos.
     */
    public ArrayList<Climatologia> construirClimatologiaEjemplo(ArrayList<Zona> zonas) {
        ArrayList<Climatologia> lista = new ArrayList<>();

        for (Zona z : zonas) {
            String dep = z.getDepartamento();
            boolean esCostaNorte = dep.equals("Tumbes") || dep.equals("Piura")
                    || dep.equals("Lambayeque") || dep.equals("La Libertad");

            for (int mes = 1; mes <= 12; mes++) {
                boolean temporadaLluvias = (mes >= 1 && mes <= 4) || mes == 12;
                double precipMedia;
                double precipDesv;
                double p90;
                double p95;
                double tmaxMedia;
                double tmaxDesv;

                if (esCostaNorte) {
                    precipMedia = temporadaLluvias ? 8.5 : 1.5;
                    precipDesv = temporadaLluvias ? 5.0 : 1.0;
                    p90 = temporadaLluvias ? 26.0 : 6.0;
                    p95 = temporadaLluvias ? 42.0 : 10.0;
                    tmaxMedia = temporadaLluvias ? 31.5 : 27.5;
                    tmaxDesv = 1.6;
                } else if ("Costa".equalsIgnoreCase(z.getRegionNatural())) {
                    precipMedia = temporadaLluvias ? 1.8 : 0.5;
                    precipDesv = 0.8;
                    p90 = temporadaLluvias ? 6.5 : 2.5;
                    p95 = temporadaLluvias ? 11.0 : 4.5;
                    tmaxMedia = temporadaLluvias ? 27.5 : 20.5;
                    tmaxDesv = 1.5;
                } else if ("Sierra".equalsIgnoreCase(z.getRegionNatural())) {
                    precipMedia = temporadaLluvias ? 7.0 : 1.8;
                    precipDesv = temporadaLluvias ? 3.5 : 1.1;
                    p90 = temporadaLluvias ? 19.0 : 6.0;
                    p95 = temporadaLluvias ? 28.0 : 10.0;
                    tmaxMedia = Math.max(12.0, 23.0 - (z.getAltitudMsnm() / 420.0));
                    tmaxDesv = 1.7;
                } else {
                    // Selva
                    precipMedia = temporadaLluvias ? 14.0 : 7.5;
                    precipDesv = temporadaLluvias ? 6.5 : 4.0;
                    p90 = temporadaLluvias ? 35.0 : 20.0;
                    p95 = temporadaLluvias ? 50.0 : 30.0;
                    tmaxMedia = 31.0;
                    tmaxDesv = 1.5;
                }

                lista.add(new Climatologia(dep, mes, precipMedia, precipDesv, p90, p95, tmaxMedia, tmaxDesv));
            }
        }
        return lista;
    }

    /**
     * Genera 5 días de pronósticos/registros diarios de ejemplo (del 2026-03-11 al 2026-03-15)
     * para cada uno de los 25 departamentos (125 registros en total), simulando un escenario
     * de vigilancia y alerta por El Niño con niveles CRÍTICO, ALTO, MEDIO y BAJO claramente diferenciados.
     */
    public ArrayList<ClimaDiario> construirClimaDiarioEjemplo(ArrayList<Zona> zonas,
                                                              ArrayList<Climatologia> climatologias) {
        ArrayList<ClimaDiario> registros = new ArrayList<>();
        LocalDate fechaBase = LocalDate.of(2026, 3, 11);
        String fuenteEjemplo = "DATOS_DE_EJEMPLO_NO_REALES";

        int idxZona = 0;
        for (Zona z : zonas) {
            String dep = z.getDepartamento();
            for (int d = 0; d < 5; d++) {
                LocalDate fecha = fechaBase.plusDays(d);
                double precip;
                double tmax;
                double tmin;

                switch (dep) {
                    case "Piura" -> {
                        // Escenario CRÍTICO (lluvias extremas de El Niño Costero >= P99=68 mm)
                        precip = 65.0 + d * 12.0; // llega a 113.0 mm el día 5
                        tmax = 35.8 + d * 0.2;
                        tmin = 24.5;
                    }
                    case "Tumbes" -> {
                        // Escenario CRÍTICO
                        precip = 58.0 + d * 10.0; // llega a 98.0 mm
                        tmax = 35.0 + d * 0.2;
                        tmin = 24.8;
                    }
                    case "Lambayeque" -> {
                        // Escenario CRÍTICO / ALTO
                        precip = 44.0 + d * 8.5; // llega a 78.0 mm
                        tmax = 34.4 + d * 0.2;
                        tmin = 23.5;
                    }
                    case "La Libertad" -> {
                        // Escenario ALTO (Fuerte: entre P90=28 y P95=45)
                        precip = 28.0 + d * 3.5; // llega a 42.0 mm
                        tmax = 33.0 + d * 0.2;
                        tmin = 22.0;
                    }
                    case "Cajamarca", "Ancash" -> {
                        // Escenario ALTO en Sierra Norte/Centro (Fuerte: entre P90=18 y P95=26)
                        precip = 18.0 + d * 1.8;
                        tmax = 22.5 + d * 0.2;
                        tmin = 10.5;
                    }
                    case "Loreto", "Ucayali", "San Martin" -> {
                        // Escenario MEDIO / ALTO en Selva
                        precip = 25.0 + d * 3.5;
                        tmax = 33.2;
                        tmin = 23.0;
                    }
                    case "Lima", "Callao", "Ica" -> {
                        // Escenario MEDIO en Costa Central (Moderada: entre P50=3.0 y P90=8.0)
                        precip = 4.2 + d * 0.8;
                        tmax = 30.8;
                        tmin = 21.5;
                    }
                    case "Tacna", "Moquegua", "Puno", "Arequipa" -> {
                        // Escenario BAJO / Déficit hídrico en el Sur
                        precip = 0.4 + (d * 0.2);
                        tmax = 21.0;
                        tmin = 8.0;
                    }
                    default -> {
                        // Resto de departamentos con niveles variados entre BAJO y MEDIO
                        precip = 6.0 + ((idxZona % 4) * 3.0) + d * 1.5;
                        tmax = 21.5 + (idxZona % 5);
                        tmin = 10.0 + (idxZona % 4);
                    }
                }

                registros.add(new ClimaDiario(fecha, dep, precip, tmax, tmin, fuenteEjemplo));
            }
            idxZona++;
        }

        return registros;
    }

    private void escribirZonas(String ruta, ArrayList<Zona> zonas) {
        try {
            crearDirectorioPadre(ruta);
            try (BufferedWriter bw = Files.newBufferedWriter(Path.of(ruta), StandardCharsets.UTF_8)) {
                bw.write(COMENTARIO_AVISO_EJEMPLO);
                bw.write("departamento,capital,latitud,longitud,altitud_msnm,region_natural\n");
                for (Zona z : zonas) {
                    bw.write(String.format(Locale.US, "%s,%s,%.4f,%.4f,%d,%s%n",
                            z.getDepartamento(),
                            z.getCapital(),
                            z.getLatitud(),
                            z.getLongitud(),
                            z.getAltitudMsnm(),
                            z.getRegionNatural()));
                }
            }
        } catch (IOException e) {
            throw new RuntimeException("Error al escribir archivo de zonas: " + ruta, e);
        }
    }

    private void escribirClimatologia(String ruta, ArrayList<Climatologia> lista) {
        try {
            crearDirectorioPadre(ruta);
            try (BufferedWriter bw = Files.newBufferedWriter(Path.of(ruta), StandardCharsets.UTF_8)) {
                bw.write(COMENTARIO_AVISO_EJEMPLO);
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
        } catch (IOException e) {
            throw new RuntimeException("Error al escribir archivo de climatología: " + ruta, e);
        }
    }

    private void escribirClimaDiario(String ruta, ArrayList<ClimaDiario> registros) {
        try {
            crearDirectorioPadre(ruta);
            try (BufferedWriter bw = Files.newBufferedWriter(Path.of(ruta), StandardCharsets.UTF_8)) {
                bw.write(COMENTARIO_AVISO_EJEMPLO);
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
        } catch (IOException e) {
            throw new RuntimeException("Error al escribir archivo de clima diario: " + ruta, e);
        }
    }

    private void escribirUmbralesLluvia(String ruta, ArrayList<UmbralLluvia> umbrales) {
        try {
            crearDirectorioPadre(ruta);
            try (BufferedWriter bw = Files.newBufferedWriter(Path.of(ruta), StandardCharsets.UTF_8)) {
                bw.write(COMENTARIO_AVISO_EJEMPLO);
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
            throw new RuntimeException("Error al escribir archivo de umbrales de lluvia: " + ruta, e);
        }
    }

    private void crearDirectorioPadre(String ruta) throws IOException {
        Path parent = Path.of(ruta).getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
    }
}
