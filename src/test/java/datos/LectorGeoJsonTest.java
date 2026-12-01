package datos;

import modelo.DepartamentoMapa;
import modelo.Zona;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.ArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pruebas unitarias para {@link LectorGeoJson}: verifica la lectura de las 25 entidades
 * departamentales desde /datos/peru_departamental_simple.geojson (incluyendo Polygon y
 * MultiPolygon como Puno) y la coincidencia del 100% con los 25 departamentos del CSV.
 */
@Timeout(value = 5, unit = TimeUnit.SECONDS)
public class LectorGeoJsonTest {

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    public void probarLecturaDe25DepartamentosYMultiPolygonPuno() {
        LectorGeoJson lectorGeo = new LectorGeoJson();
        ArrayList<DepartamentoMapa> departamentos = lectorGeo.leerDepartamentosGeoJson(LectorGeoJson.RUTA_GEOJSON_PERU);

        assertEquals(25, departamentos.size(), "El GeoJSON debe contener exactamente los 25 ámbitos departamentales");

        boolean encontroPunoMultiPolygon = false;
        for (DepartamentoMapa dep : departamentos) {
            assertNotNull(dep.getRutaLonLat());
            assertFalse(dep.getRutaLonLat().getBounds2D().isEmpty(),
                    "El polígono de " + dep.getNombreGeoJson() + " no debe estar vacío");
            if ("PUNO".equalsIgnoreCase(dep.getNombreGeoJson())) {
                assertEquals("MultiPolygon", dep.getTipoGeometria());
                encontroPunoMultiPolygon = true;
            }
        }
        assertTrue(encontroPunoMultiPolygon, "Puno debe haberse leído correctamente como MultiPolygon");

        // Verificar que los 25 departamentos del CSV coinciden con el GeoJSON sin tildes y en mayúsculas
        new GeneradorDatosEjemplo().asegurarDatosEjemplo();
        ArrayList<Zona> zonasCsv = new LectorCSV().leerZonas(GeneradorDatosEjemplo.RUTA_ZONAS_EJEMPLO);
        int coincidencias = lectorGeo.verificarCoincidenciasConCSV(zonasCsv, departamentos);
        assertEquals(25, coincidencias, "Los 25 departamentos del CSV deben coincidir con los polígonos del GeoJSON");
    }
}
