package modelo;

/**
 * Representa una zona geográfica (departamento del Perú) monitoreada por el sistema.
 * Soporta tanto filas de 5 columnas (departamento, capital, lat, lon, region_natural)
 * como de 6 columnas (incluyendo altitud_msnm).
 */
public class Zona {

    private final String departamento;
    private final String capital;
    private final double latitud;
    private final double longitud;
    private final int altitudMsnm;
    private final String regionNatural;

    /**
     * Constructor de 5 argumentos (departamento, capital, latitud, longitud, regionNatural).
     */
    public Zona(String departamento, String capital, double latitud, double longitud, String regionNatural) {
        this(departamento, capital, latitud, longitud, 0, regionNatural);
    }

    /**
     * Constructor de 6 argumentos (departamento, capital, latitud, longitud, altitudMsnm, regionNatural).
     */
    public Zona(String departamento, String capital, double latitud, double longitud,
                int altitudMsnm, String regionNatural) {
        this.departamento = departamento.trim();
        this.capital = capital.trim();
        this.latitud = latitud;
        this.longitud = longitud;
        this.altitudMsnm = altitudMsnm;
        this.regionNatural = regionNatural.trim();
    }

    public String getDepartamento() {
        return departamento;
    }

    public String getCapital() {
        return capital;
    }

    public double getLatitud() {
        return latitud;
    }

    public double getLongitud() {
        return longitud;
    }

    public int getAltitudMsnm() {
        return altitudMsnm;
    }

    public String getRegionNatural() {
        return regionNatural;
    }

    @Override
    public String toString() {
        return String.format("%-16s | Capital: %-18s | Región: %-6s | Coord: (%.4f, %.4f)",
                departamento, capital, regionNatural, latitud, longitud);
    }
}
