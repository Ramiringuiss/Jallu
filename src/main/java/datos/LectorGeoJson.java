package datos;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import logica.SistemaAlertaNino;
import modelo.DepartamentoMapa;
import modelo.Zona;

import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/**
 * Lector del archivo GeoJSON departamental del Perú (/datos/peru_departamental_simple.geojson)
 * utilizando la biblioteca Gson.
 *
 * Fuente de los datos geográficos:
 * - Repositorio: https://github.com/juaneladio/peru-geojson
 * - Licencia: Mozilla Public License 2.0 (MPL 2.0)
 *
 * Soporta tanto geometrías "Polygon" como "MultiPolygon" (por ejemplo, Puno incluye islas
 * en el Lago Titicaca como MultiPolygon).
 */
public class LectorGeoJson {

    public static final String RUTA_GEOJSON_PERU = "datos/peru_departamental_simple.geojson";
    public static final String FUENTE_GEOJSON = "github.com/juaneladio/peru-geojson";
    public static final String LICENCIA_GEOJSON = "Mozilla Public License 2.0 (MPL 2.0)";

    /**
     * Lee todas las entidades (25 features) desde el archivo GeoJSON indicado.
     *
     * @param rutaGeoJson Ruta al archivo .geojson.
     * @return ArrayList de {@link DepartamentoMapa} con sus polígonos en grados lon/lat.
     */
    public ArrayList<DepartamentoMapa> leerDepartamentosGeoJson(String rutaGeoJson) {
        ArrayList<DepartamentoMapa> lista = new ArrayList<>();

        try (InputStreamReader reader = new InputStreamReader(
                new FileInputStream(rutaGeoJson), StandardCharsets.UTF_8)) {

            JsonObject raiz = JsonParser.parseReader(reader).getAsJsonObject();
            JsonArray features = raiz.getAsJsonArray("features");
            if (features == null) {
                return lista;
            }

            for (JsonElement elemFeature : features) {
                JsonObject feature = elemFeature.getAsJsonObject();
                JsonObject properties = feature.getAsJsonObject("properties");
                JsonObject geometry = feature.getAsJsonObject("geometry");
                if (properties == null || geometry == null) {
                    continue;
                }

                String nombDep = properties.has("NOMBDEP")
                        ? properties.get("NOMBDEP").getAsString().trim()
                        : "DESCONOCIDO";
                String firstIddp = properties.has("FIRST_IDDP")
                        ? properties.get("FIRST_IDDP").getAsString().trim()
                        : "";
                String tipoGeom = geometry.get("type").getAsString();
                JsonArray coordinates = geometry.getAsJsonArray("coordinates");

                Path2D.Double ruta = new Path2D.Double(Path2D.WIND_EVEN_ODD);
                double[] acumCentroide = new double[3]; // [sumaLon, sumaLat, cantidadPuntos]

                if ("Polygon".equalsIgnoreCase(tipoGeom)) {
                    agregarPoligonoARuta(coordinates, ruta, acumCentroide);
                } else if ("MultiPolygon".equalsIgnoreCase(tipoGeom)) {
                    for (JsonElement elemPoligono : coordinates) {
                        agregarPoligonoARuta(elemPoligono.getAsJsonArray(), ruta, acumCentroide);
                    }
                }

                Rectangle2D bounds = ruta.getBounds2D();
                double centroLon = acumCentroide[2] > 0 ? acumCentroide[0] / acumCentroide[2] : bounds.getCenterX();
                double centroLat = acumCentroide[2] > 0 ? acumCentroide[1] / acumCentroide[2] : bounds.getCenterY();

                lista.add(new DepartamentoMapa(nombDep, firstIddp, tipoGeom, ruta, centroLon, centroLat));
            }
        } catch (IOException e) {
            throw new RuntimeException("Error al leer el archivo GeoJSON: " + rutaGeoJson, e);
        }

        return lista;
    }

    /**
     * Verifica que todos los departamentos cargados desde el CSV de zonas coincidan (normalizados
     * sin tildes y en mayúsculas) con algún polígono del GeoJSON. Si alguno no coincide,
     * imprime una advertencia en consola con su nombre.
     *
     * @param zonasCsv             Zonas leídas desde zonas.csv.
     * @param departamentosGeoJson Polígonos leídos desde el GeoJSON.
     * @return Número de departamentos del CSV que coincidieron exitosamente.
     */
    public int verificarCoincidenciasConCSV(ArrayList<Zona> zonasCsv,
                                            ArrayList<DepartamentoMapa> departamentosGeoJson) {
        int coincidencias = 0;
        for (Zona zona : zonasCsv) {
            String claveZona = SistemaAlertaNino.normalizarTextoClave(zona.getDepartamento());
            boolean encontrado = false;
            for (DepartamentoMapa depGeo : departamentosGeoJson) {
                String claveGeo = SistemaAlertaNino.normalizarTextoClave(depGeo.getNombreGeoJson());
                if (claveZona.equals(claveGeo)) {
                    encontrado = true;
                    break;
                }
            }
            if (encontrado) {
                coincidencias++;
            } else {
                System.out.println("[ADVERTENCIA GeoJSON] El departamento del CSV '"
                        + zona.getDepartamento() + "' no coincide con ningún polígono del GeoJSON.");
            }
        }
        return coincidencias;
    }

    /**
     * Procesa un arreglo de anillos (exterior e interiores) de un Polygon GeoJSON y los añade al Path2D.
     */
    private void agregarPoligonoARuta(JsonArray anillosPoligono, Path2D.Double ruta, double[] acumCentroide) {
        if (anillosPoligono == null || anillosPoligono.isEmpty()) {
            return;
        }
        for (int idxAnillo = 0; idxAnillo < anillosPoligono.size(); idxAnillo++) {
            JsonArray anillo = anillosPoligono.get(idxAnillo).getAsJsonArray();
            if (anillo.isEmpty()) {
                continue;
            }
            for (int i = 0; i < anillo.size(); i++) {
                JsonArray parLonLat = anillo.get(i).getAsJsonArray();
                double lon = parLonLat.get(0).getAsDouble();
                double lat = parLonLat.get(1).getAsDouble();
                if (i == 0) {
                    ruta.moveTo(lon, lat);
                } else {
                    ruta.lineTo(lon, lat);
                }
                // Usar solo el anillo exterior principal para estimar el centroide
                if (idxAnillo == 0) {
                    acumCentroide[0] += lon;
                    acumCentroide[1] += lat;
                    acumCentroide[2] += 1.0;
                }
            }
            ruta.closePath();
        }
    }
}
