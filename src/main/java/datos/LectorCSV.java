package datos;

import modelo.ClimaDiario;
import modelo.Climatologia;
import modelo.UmbralLluvia;
import modelo.Zona;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;

/**
 * Lector de archivos CSV del sistema:
 * 1. {@code zonas.csv}: departamento, capital, latitud, longitud, altitud_msnm, region_natural
 * 2. {@code clima_diario.csv}: fecha, departamento, precip_mm, tmax_c, tmin_c, fuente
 * 3. {@code climatologia.csv}: departamento, mes, precip_media, precip_desv, p90, p95, tmax_media, tmax_desv
 * 4. {@code umbrales_lluvia.csv}: departamento, p50, p90, p95, p99
 *
 * Ignora líneas vacías y comentarios que inicien con {@code #}, y valida el formato de cada columna.
 */
public class LectorCSV {

    /**
     * Lee el archivo de zonas geográficas (25 departamentos del Perú).
     */
    public ArrayList<Zona> leerZonas(String rutaArchivo) {
        ArrayList<Zona> zonas = new ArrayList<>();
        Path path = Path.of(rutaArchivo);
        int numeroLinea = 0;
        boolean encabezadoLeido = false;

        try (BufferedReader br = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String linea;
            while ((linea = br.readLine()) != null) {
                numeroLinea++;
                String limpia = linea.trim();
                if (limpia.isEmpty() || limpia.startsWith("#")) {
                    continue;
                }
                if (!encabezadoLeido && limpia.toLowerCase().startsWith("departamento,")) {
                    encabezadoLeido = true;
                    continue;
                }

                String[] col = limpia.split(",", -1);
                if (col.length < 5) {
                    throw new IllegalArgumentException(
                            "Formato inválido en zonas CSV (línea " + numeroLinea + "): se esperaban al menos 5 columnas -> " + limpia
                    );
                }

                try {
                    String departamento = col[0].trim();
                    String capital = col[1].trim();
                    double latitud = Double.parseDouble(col[2].trim());
                    double longitud = Double.parseDouble(col[3].trim());
                    if (col.length >= 6) {
                        int altitud = Integer.parseInt(col[4].trim());
                        String regionNatural = col[5].trim();
                        zonas.add(new Zona(departamento, capital, latitud, longitud, altitud, regionNatural));
                    } else {
                        String regionNatural = col[4].trim();
                        zonas.add(new Zona(departamento, capital, latitud, longitud, regionNatural));
                    }
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException(
                            "Valor numérico inválido en zonas CSV (línea " + numeroLinea + "): " + limpia, e
                    );
                }
            }
        } catch (IOException e) {
            throw new RuntimeException("Error de E/S al leer el archivo de zonas: " + rutaArchivo, e);
        }

        return zonas;
    }

    /**
     * Lee el archivo de registros y pronósticos meteorológicos diarios.
     */
    public ArrayList<ClimaDiario> leerClimaDiario(String rutaArchivo) {
        ArrayList<ClimaDiario> registros = new ArrayList<>();
        Path path = Path.of(rutaArchivo);
        int numeroLinea = 0;
        boolean encabezadoLeido = false;

        try (BufferedReader br = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String linea;
            while ((linea = br.readLine()) != null) {
                numeroLinea++;
                String limpia = linea.trim();
                if (limpia.isEmpty() || limpia.startsWith("#")) {
                    continue;
                }
                if (!encabezadoLeido && limpia.toLowerCase().startsWith("fecha,")) {
                    encabezadoLeido = true;
                    continue;
                }

                String[] col = limpia.split(",", -1);
                if (col.length < 6) {
                    throw new IllegalArgumentException(
                            "Formato inválido en clima_diario CSV (línea " + numeroLinea + "): se esperaban 6 columnas -> " + limpia
                    );
                }

                try {
                    LocalDate fecha = LocalDate.parse(col[0].trim());
                    String departamento = col[1].trim();
                    double precipMm = Double.parseDouble(col[2].trim());
                    double tmaxC = Double.parseDouble(col[3].trim());
                    double tminC = Double.parseDouble(col[4].trim());
                    String fuente = col[5].trim();

                    registros.add(new ClimaDiario(fecha, departamento, precipMm, tmaxC, tminC, fuente));
                } catch (DateTimeParseException | NumberFormatException e) {
                    throw new IllegalArgumentException(
                            "Dato de fecha o número inválido en clima_diario CSV (línea " + numeroLinea + "): " + limpia, e
                    );
                }
            }
        } catch (IOException e) {
            throw new RuntimeException("Error de E/S al leer el archivo de clima diario: " + rutaArchivo, e);
        }

        return registros;
    }

    /**
     * Lee el archivo de climatología histórica mensual por departamento.
     */
    public ArrayList<Climatologia> leerClimatologia(String rutaArchivo) {
        ArrayList<Climatologia> lista = new ArrayList<>();
        Path path = Path.of(rutaArchivo);
        int numeroLinea = 0;
        boolean encabezadoLeido = false;

        try (BufferedReader br = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String linea;
            while ((linea = br.readLine()) != null) {
                numeroLinea++;
                String limpia = linea.trim();
                if (limpia.isEmpty() || limpia.startsWith("#")) {
                    continue;
                }
                if (!encabezadoLeido && limpia.toLowerCase().startsWith("departamento,")) {
                    encabezadoLeido = true;
                    continue;
                }

                String[] col = limpia.split(",", -1);
                if (col.length < 8) {
                    throw new IllegalArgumentException(
                            "Formato inválido en climatologia CSV (línea " + numeroLinea + "): se esperaban 8 columnas -> " + limpia
                    );
                }

                try {
                    String departamento = col[0].trim();
                    int mes = Integer.parseInt(col[1].trim());
                    double precipMedia = Double.parseDouble(col[2].trim());
                    double precipDesv = Double.parseDouble(col[3].trim());
                    double p90 = Double.parseDouble(col[4].trim());
                    double p95 = Double.parseDouble(col[5].trim());
                    double tmaxMedia = Double.parseDouble(col[6].trim());
                    double tmaxDesv = Double.parseDouble(col[7].trim());

                    lista.add(new Climatologia(
                            departamento, mes, precipMedia, precipDesv, p90, p95, tmaxMedia, tmaxDesv
                    ));
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException(
                            "Valor numérico inválido en climatologia CSV (línea " + numeroLinea + "): " + limpia, e
                    );
                }
            }
        } catch (IOException e) {
            throw new RuntimeException("Error de E/S al leer el archivo de climatología: " + rutaArchivo, e);
        }

        return lista;
    }

    /**
     * Lee el archivo de umbrales anuales de lluvia por percentiles (P50, P90, P95, P99)
     * en días lluviosos ({@code datos/umbrales_lluvia.csv}).
     */
    public ArrayList<UmbralLluvia> leerUmbralesLluvia(String rutaArchivo) {
        ArrayList<UmbralLluvia> lista = new ArrayList<>();
        Path path = Path.of(rutaArchivo);
        int numeroLinea = 0;
        boolean encabezadoLeido = false;

        try (BufferedReader br = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String linea;
            while ((linea = br.readLine()) != null) {
                numeroLinea++;
                String limpia = linea.trim();
                if (limpia.isEmpty() || limpia.startsWith("#")) {
                    continue;
                }
                if (!encabezadoLeido && limpia.toLowerCase().startsWith("departamento,")) {
                    encabezadoLeido = true;
                    continue;
                }

                String[] col = limpia.split(",", -1);
                if (col.length < 5) {
                    throw new IllegalArgumentException(
                            "Formato inválido en umbrales_lluvia CSV (línea " + numeroLinea + "): se esperaban 5 columnas -> " + limpia
                    );
                }

                try {
                    String departamento = col[0].trim();
                    double p50 = Double.parseDouble(col[1].trim());
                    double p90 = Double.parseDouble(col[2].trim());
                    double p95 = Double.parseDouble(col[3].trim());
                    double p99 = Double.parseDouble(col[4].trim());

                    lista.add(new UmbralLluvia(departamento, p50, p90, p95, p99));
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException(
                            "Valor numérico inválido en umbrales_lluvia CSV (línea " + numeroLinea + "): " + limpia, e
                    );
                }
            }
        } catch (IOException e) {
            throw new RuntimeException("Error de E/S al leer el archivo de umbrales de lluvia: " + rutaArchivo, e);
        }

        return lista;
    }
}
