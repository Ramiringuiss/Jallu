package modelo;

import java.awt.geom.Path2D;

/**
 * Representa la geometría geográfica (Polygon o MultiPolygon) de un departamento del Perú
 * leída desde el archivo GeoJSON oficial simplificado (/datos/peru_departamental_simple.geojson).
 * Almacena las coordenadas en grados decimales (longitud, latitud) dentro de un {@link Path2D.Double}
 * para proyectarlas con escala uniforme en cualquier tamaño de ventana.
 */
public class DepartamentoMapa {

    private final String nombreGeoJson;
    private final String firstIddp;
    private final String tipoGeometria;
    private final Path2D.Double rutaLonLat;
    private final double centroideLon;
    private final double centroideLat;

    /**
     * Constructor de la entidad geométrica de un departamento.
     *
     * @param nombreGeoJson Nombre original en la propiedad NOMBDEP del GeoJSON.
     * @param firstIddp     Código UBIGEO departamental (propiedad FIRST_IDDP).
     * @param tipoGeometria Tipo GeoJSON ("Polygon" o "MultiPolygon").
     * @param rutaLonLat    Polígono(s) en coordenadas originales (X = longitud, Y = latitud).
     * @param centroideLon  Longitud aproximada del centroide para etiquetas.
     * @param centroideLat  Latitud aproximada del centroide para etiquetas.
     */
    public DepartamentoMapa(String nombreGeoJson, String firstIddp, String tipoGeometria,
                            Path2D.Double rutaLonLat, double centroideLon, double centroideLat) {
        this.nombreGeoJson = nombreGeoJson;
        this.firstIddp = firstIddp;
        this.tipoGeometria = tipoGeometria;
        this.rutaLonLat = rutaLonLat;
        this.centroideLon = centroideLon;
        this.centroideLat = centroideLat;
    }

    public String getNombreGeoJson() {
        return nombreGeoJson;
    }

    public String getFirstIddp() {
        return firstIddp;
    }

    public String getTipoGeometria() {
        return tipoGeometria;
    }

    public Path2D.Double getRutaLonLat() {
        return rutaLonLat;
    }

    public double getCentroideLon() {
        return centroideLon;
    }

    public double getCentroideLat() {
        return centroideLat;
    }
}
