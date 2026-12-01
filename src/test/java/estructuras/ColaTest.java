package estructuras;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pruebas unitarias para la estructura {@link Cola} implementada con nodos propios.
 */
@Timeout(value = 5, unit = TimeUnit.SECONDS)
public class ColaTest {

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    public void probarEncolarYDesencolarOrdenFIFO() {
        Cola<String> cola = new Cola<>();
        assertTrue(cola.estaVacia());

        cola.encolar("Costa");
        cola.encolar("Sierra");
        cola.encolar("Selva");

        assertEquals(3, cola.getTamano());
        assertEquals("Costa", cola.verFrente());

        assertEquals("Costa", cola.desencolar());
        assertEquals("Sierra", cola.desencolar());
        assertEquals("Selva", cola.desencolar());
        assertTrue(cola.estaVacia());
        assertEquals(0, cola.getTamano());
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    public void probarExcepcionEnColaVacia() {
        Cola<Double> cola = new Cola<>();
        assertThrows(IllegalStateException.class, cola::desencolar);
        assertThrows(IllegalStateException.class, cola::verFrente);
    }
}
