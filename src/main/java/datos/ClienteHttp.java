package datos;

import java.io.IOException;
import java.time.Duration;

/**
 * Interfaz de abstracción para realizar peticiones HTTP GET.
 * Permite desacoplar {@link DescargadorDatos} de la red real y reemplazar la implementación
 * por un cliente falso (mock/stub) en las pruebas unitarias JUnit sin acceso a internet.
 */
public interface ClienteHttp {

    /**
     * Realiza una petición HTTP GET a la URL indicada y devuelve el cuerpo de la respuesta como texto.
     *
     * @param url Dirección URL completa a consultar.
     * @return Cuerpo de la respuesta en formato String (JSON).
     * @throws IOException          Si ocurre un error de red, timeout o código HTTP de error (ej. {@link ExcepcionHttpOpenMeteo}).
     * @throws InterruptedException Si el hilo es interrumpido durante la petición.
     */
    String obtener(String url) throws IOException, InterruptedException;

    /**
     * Realiza una petición HTTP GET con un tiempo límite (timeout) específico.
     * Por defecto delega en {@link #obtener(String)} para mantener compatibilidad con lambdas en pruebas.
     *
     * @param url     Dirección URL completa a consultar.
     * @param timeout Duración máxima de espera para la respuesta.
     * @return Cuerpo de la respuesta en formato String (JSON).
     * @throws IOException          Si ocurre un error de red, timeout o código HTTP de error.
     * @throws InterruptedException Si el hilo es interrumpido durante la petición.
     */
    default String obtener(String url, Duration timeout) throws IOException, InterruptedException {
        return obtener(url);
    }
}
