package estructuras;

import modelo.Alerta;
import modelo.EstadoEnfen;
import modelo.NivelRiesgo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.time.LocalDate;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Pruebas unitarias de la estructura de datos {@link ColaPrioridad} (Montículo Binario de Máximos).
 */
public class ColaPrioridadTest {

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    public void testExtraccionEnOrdenDescendenteDePrioridad() {
        ColaPrioridad<Integer> heap = new ColaPrioridad<>();
        int[] valores = {42, 15, 88, 7, 99, 63, 24, 100, 1, 55, 73, 19, 81};

        for (int v : valores) {
            heap.insertar(v);
        }

        assertEquals(valores.length, heap.getTamano());
        assertEquals(100, heap.verMaximo());

        int anterior = Integer.MAX_VALUE;
        int extraidos = 0;
        while (!heap.estaVacia()) {
            int actual = heap.extraerMaximo();
            assertTrue(actual <= anterior, "El Max-Heap debe extraer siempre de mayor a menor prioridad");
            anterior = actual;
            extraidos++;
        }
        assertEquals(valores.length, extraidos);
        assertTrue(heap.estaVacia());
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    public void testAlertasOrdenadasPorNivelCriticoAltoMedioBajo() {
        ColaPrioridad<Alerta> cola = new ColaPrioridad<>();
        LocalDate hoy = LocalDate.of(2026, 3, 15);

        cola.insertar(new Alerta("Loreto", "Selva", hoy, 18.0, NivelRiesgo.BAJO,
                10.0, 12.0, 5.0, 15.0, 40.0, 31.0, EstadoEnfen.VIGILANCIA, "Monitoreo"));
        cola.insertar(new Alerta("Tumbes", "Costa", hoy, 82.0, NivelRiesgo.CRITICO,
                85.0, 80.0, 75.0, 110.0, 240.0, 34.0, EstadoEnfen.ALERTA, "Evacuación"));
        cola.insertar(new Alerta("Cusco", "Sierra", hoy, 41.0, NivelRiesgo.MEDIO,
                40.0, 45.0, 35.0, 28.0, 70.0, 21.0, EstadoEnfen.VIGILANCIA, "Vigilancia"));
        cola.insertar(new Alerta("Piura", "Costa", hoy, 67.0, NivelRiesgo.ALTO,
                70.0, 68.0, 60.0, 85.0, 190.0, 33.5, EstadoEnfen.ALERTA, "Alistar defensas"));

        assertEquals(4, cola.getTamano());
        assertEquals(NivelRiesgo.CRITICO, cola.extraerMaximo().getNivelRiesgo());
        assertEquals(NivelRiesgo.ALTO, cola.extraerMaximo().getNivelRiesgo());
        assertEquals(NivelRiesgo.MEDIO, cola.extraerMaximo().getNivelRiesgo());
        assertEquals(NivelRiesgo.BAJO, cola.extraerMaximo().getNivelRiesgo());
        assertTrue(cola.estaVacia());
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    public void testOrdenConEmpatesDeNivelIndiceYPrecipitacion() {
        ColaPrioridad<Alerta> cola = new ColaPrioridad<>();
        LocalDate fecha1 = LocalDate.of(2026, 3, 14);
        LocalDate fecha2 = LocalDate.of(2026, 3, 15);

        // Todas en nivel ALTO, pero con distintos criterios de desempate:
        // 1. Mayor índice R (68.5 > 65.0)
        // 2. A igual índice R (65.0), mayor precipitación en 24h (90.0 mm > 75.0 mm)
        // 3. A igual índice R y precipitación 24h (75.0 mm), fecha más reciente (fecha2 > fecha1)
        Alerta alertaMenorFecha = new Alerta("Áncash", "Sierra", fecha1, 65.0, NivelRiesgo.ALTO,
                60.0, 60.0, 50.0, 75.0, 150.0, 24.0, EstadoEnfen.ALERTA, "Brigadas");
        Alerta alertaMayorFecha = new Alerta("Cajamarca", "Sierra", fecha2, 65.0, NivelRiesgo.ALTO,
                60.0, 60.0, 50.0, 75.0, 150.0, 24.0, EstadoEnfen.ALERTA, "Brigadas");
        Alerta alertaMayorLluvia = new Alerta("Lambayeque", "Costa", fecha1, 65.0, NivelRiesgo.ALTO,
                62.0, 60.0, 50.0, 90.0, 170.0, 32.0, EstadoEnfen.ALERTA, "Brigadas");
        Alerta alertaMayorIndice = new Alerta("Piura", "Costa", fecha1, 68.5, NivelRiesgo.ALTO,
                70.0, 65.0, 60.0, 80.0, 160.0, 33.0, EstadoEnfen.ALERTA, "Brigadas");

        cola.insertar(alertaMenorFecha);
        cola.insertar(alertaMayorFecha);
        cola.insertar(alertaMayorLluvia);
        cola.insertar(alertaMayorIndice);

        assertEquals(4, cola.getTamano());
        assertEquals("Piura", cola.extraerMaximo().getDepartamento());
        assertEquals("Lambayeque", cola.extraerMaximo().getDepartamento());
        assertEquals("Cajamarca", cola.extraerMaximo().getDepartamento());
        assertEquals("Áncash", cola.extraerMaximo().getDepartamento());
        assertTrue(cola.estaVacia());
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS)
    public void testExtraccionEnColaVaciaLanzaExcepcion() {
        ColaPrioridad<Alerta> cola = new ColaPrioridad<>();
        assertTrue(cola.estaVacia());
        assertEquals(0, cola.getTamano());

        assertThrows(IllegalStateException.class, cola::extraerMaximo,
                "Extraer de una ColaPrioridad vacía debe lanzar IllegalStateException");
        assertThrows(IllegalStateException.class, cola::verMaximo,
                "Consultar el máximo de una ColaPrioridad vacía debe lanzar IllegalStateException");
    }
}
