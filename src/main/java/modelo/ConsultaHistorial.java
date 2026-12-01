package modelo;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Representa una operación o consulta realizada por el usuario en el sistema.
 * Se almacena en la {@link estructuras.Pila} de historial para permitir
 * revisar las acciones recientes y deshacer (undo) la última consulta.
 */
public class ConsultaHistorial {

    private static final DateTimeFormatter FORMATO_HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final LocalDateTime fechaHora;
    private final String tipoOperacion;
    private final String parametro;
    private final String resumenResultado;

    public ConsultaHistorial(String tipoOperacion, String parametro, String resumenResultado) {
        this.fechaHora = LocalDateTime.now();
        this.tipoOperacion = tipoOperacion;
        this.parametro = parametro;
        this.resumenResultado = resumenResultado;
    }

    public LocalDateTime getFechaHora() {
        return fechaHora;
    }

    public String getTipoOperacion() {
        return tipoOperacion;
    }

    public String getParametro() {
        return parametro;
    }

    public String getResumenResultado() {
        return resumenResultado;
    }

    @Override
    public String toString() {
        return String.format("[%s] %-28s | Criterio: %-20s | Resultado: %s",
                fechaHora.format(FORMATO_HORA), tipoOperacion, parametro, resumenResultado);
    }
}
