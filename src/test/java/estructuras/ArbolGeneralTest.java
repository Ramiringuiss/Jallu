package estructuras;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pruebas unitarias para el {@link ArbolGeneral} (jerarquía N-aria con nodos propios).
 */
@Timeout(value = 5, unit = TimeUnit.SECONDS)
public class ArbolGeneralTest {

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    public void probarJerarquiaTerritorialYRecorridos() {
        ArbolGeneral<String> arbol = new ArbolGeneral<>("Perú");
        assertTrue(arbol.insertarHijo("Perú", "Costa"));
        assertTrue(arbol.insertarHijo("Perú", "Sierra"));
        assertTrue(arbol.insertarHijo("Perú", "Selva"));

        assertTrue(arbol.insertarHijo("Costa", "Piura"));
        assertTrue(arbol.insertarHijo("Costa", "Tumbes"));
        assertTrue(arbol.insertarHijo("Sierra", "Cusco"));
        assertTrue(arbol.insertarHijo("Selva", "Loreto"));

        assertEquals(8, arbol.getTamano());
        assertTrue(arbol.contiene("Piura"));
        assertTrue(arbol.contiene("Loreto"));
        assertFalse(arbol.contiene("Bogotá"));

        ListaSimple<String> porNiveles = arbol.recorridoPorNiveles();
        assertEquals("Perú", porNiveles.obtener(0));
        assertEquals("Costa", porNiveles.obtener(1));
        assertEquals("Sierra", porNiveles.obtener(2));
        assertEquals("Selva", porNiveles.obtener(3));
    }
}
