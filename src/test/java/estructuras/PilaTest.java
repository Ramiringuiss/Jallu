package estructuras;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pruebas unitarias para la estructura {@link Pila} implementada con nodos propios.
 */
@Timeout(value = 5, unit = TimeUnit.SECONDS)
public class PilaTest {

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    public void probarApilarYDesapilarOrdenLIFO() {
        Pila<String> pila = new Pila<>();
        assertTrue(pila.estaVacia());
        assertEquals(0, pila.getTamano());

        pila.apilar("Consulta 1: Piura");
        pila.apilar("Consulta 2: Tumbes");
        pila.apilar("Consulta 3: Lambayeque");

        assertFalse(pila.estaVacia());
        assertEquals(3, pila.getTamano());
        assertEquals("Consulta 3: Lambayeque", pila.verCima());

        // Verificar comportamiento LIFO (deshacer la última consulta primero)
        assertEquals("Consulta 3: Lambayeque", pila.desapilar());
        assertEquals("Consulta 2: Tumbes", pila.desapilar());
        assertEquals("Consulta 1: Piura", pila.desapilar());
        assertTrue(pila.estaVacia());
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    public void probarExcepcionEnPilaVacia() {
        Pila<Integer> pila = new Pila<>();
        assertThrows(IllegalStateException.class, pila::desapilar);
        assertThrows(IllegalStateException.class, pila::verCima);
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    public void probarObtenerElementosSinDestruirPila() {
        Pila<Integer> pila = new Pila<>();
        pila.apilar(10);
        pila.apilar(20);
        pila.apilar(30);

        ListaSimple<Integer> elementos = pila.obtenerElementos();
        assertEquals(3, elementos.getTamano());
        assertEquals(30, elementos.obtener(0));
        assertEquals(20, elementos.obtener(1));
        assertEquals(10, elementos.obtener(2));
        assertEquals(3, pila.getTamano());
    }
}
