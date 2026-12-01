package estructuras;

import modelo.Zona;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pruebas unitarias para {@link TablaHash} con manejo de colisiones y rehashing dinámico.
 */
@Timeout(value = 5, unit = TimeUnit.SECONDS)
public class TablaHashTest {

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    public void probarInsercionBusquedaColisionesYRehashing() {
        // Capacidad inicial pequeña (7) para forzar colisiones y redimensionamiento automático
        TablaHash<String, Zona> tabla = new TablaHash<>(7);

        for (int i = 1; i <= 25; i++) {
            String nombre = "Depto_" + i;
            tabla.insertar(nombre, new Zona(nombre, "Capital_" + i, -5.0 - i * 0.5, -75.0, "Costa"));
        }

        assertEquals(25, tabla.getTamano());

        for (int i = 1; i <= 25; i++) {
            Zona z = tabla.obtener("Depto_" + i);
            assertNotNull(z);
            assertEquals("Capital_" + i, z.getCapital());
        }

        // Probar actualización de valor con la misma clave
        tabla.insertar("Depto_1", new Zona("Depto_1", "NuevaCapital", -4.0, -80.0, "Sierra"));
        assertEquals(25, tabla.getTamano());
        assertEquals("NuevaCapital", tabla.obtener("Depto_1").getCapital());

        // Probar eliminación
        Zona eliminada = tabla.eliminar("Depto_10");
        assertNotNull(eliminada);
        assertNull(tabla.obtener("Depto_10"));
        assertEquals(24, tabla.getTamano());
    }
}
