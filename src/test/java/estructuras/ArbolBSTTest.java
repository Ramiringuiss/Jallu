package estructuras;

import modelo.ClimaDiario;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.time.LocalDate;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pruebas unitarias para el {@link ArbolBST} y sus consultas de rango por milímetros de lluvia.
 */
@Timeout(value = 5, unit = TimeUnit.SECONDS)
public class ArbolBSTTest {

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    public void probarInsercionRecorridoInOrdenYConsultasDeRango() {
        ArbolBST<ClimaDiario> bst = new ArbolBST<>();
        LocalDate fecha = LocalDate.of(2026, 3, 5);

        bst.insertar(new ClimaDiario(fecha, "Lima", 5.2, 28.0, 20.0, "DATOS DE EJEMPLO"));
        bst.insertar(new ClimaDiario(fecha, "Piura", 95.4, 37.5, 25.0, "DATOS DE EJEMPLO"));
        bst.insertar(new ClimaDiario(fecha, "Tumbes", 74.0, 36.0, 24.5, "DATOS DE EJEMPLO"));
        bst.insertar(new ClimaDiario(fecha, "Loreto", 42.0, 34.0, 23.5, "DATOS DE EJEMPLO"));
        bst.insertar(new ClimaDiario(fecha, "Tacna", 0.5, 25.0, 17.0, "DATOS DE EJEMPLO"));

        assertEquals(5, bst.getTamano());

        // Verificar recorrido In-Orden ascendente por precip_mm
        ListaSimple<ClimaDiario> inOrden = bst.recorridoInOrden();
        assertEquals("Tacna", inOrden.obtener(0).getDepartamento());
        assertEquals("Lima", inOrden.obtener(1).getDepartamento());
        assertEquals("Loreto", inOrden.obtener(2).getDepartamento());
        assertEquals("Tumbes", inOrden.obtener(3).getDepartamento());
        assertEquals("Piura", inOrden.obtener(4).getDepartamento());

        // Consulta de rango: días con más de 50.0 mm de lluvia
        ListaSimple<ClimaDiario> mayores50 = bst.buscarMayoresOIguales(ClimaDiario.crearUmbralPrecipitacion(50.0));
        assertEquals(2, mayores50.getTamano());
        assertEquals("Tumbes", mayores50.obtener(0).getDepartamento());
        assertEquals("Piura", mayores50.obtener(1).getDepartamento());

        // Consulta en intervalo cerrado [5.0, 50.0] mm
        ListaSimple<ClimaDiario> enRango = bst.buscarEnRango(
                ClimaDiario.crearUmbralPrecipitacion(5.0),
                ClimaDiario.crearUmbralPrecipitacion(50.0)
        );
        assertEquals(2, enRango.getTamano());
        assertEquals("Lima", enRango.obtener(0).getDepartamento());
        assertEquals("Loreto", enRango.obtener(1).getDepartamento());
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    public void probarEliminacionEnBST() {
        ArbolBST<Integer> bst = new ArbolBST<>();
        bst.insertar(50);
        bst.insertar(30);
        bst.insertar(70);
        bst.insertar(20);
        bst.insertar(40);
        bst.insertar(60);
        bst.insertar(80);

        assertTrue(bst.eliminar(50)); // Eliminar raíz con dos hijos
        assertFalse(bst.contiene(50));
        assertEquals(6, bst.getTamano());
    }
}
