package modelo;

import java.text.Normalizer;
import java.time.LocalDate;

/**
 * Representa un Aviso Meteorológico Oficial emitido por SENAMHI, ingresado manualmente
 * por departamento o por macrozona (Norte, Centro, Sur, Amazonía) con su número de aviso,
 * nivel cromático oficial (Verde = BAJO, Amarillo = MEDIO, Naranja = ALTO, Rojo = CRÍTICO),
 * fecha de inicio y fecha de fin de vigencia.
 */
public class AvisoSenamhi {

    public enum TipoAlcance {
        DEPARTAMENTO,
        MACROZONA
    }

    private final TipoAlcance tipoAlcance;
    private final String departamento;
    private final Macrozona macrozona;
    private final String numeroAviso;
    private final NivelRiesgo nivel;
    private final LocalDate fechaInicio;
    private final LocalDate fechaFin;

    /**
     * Crea un aviso oficial de SENAMHI para un departamento específico (o para una macrozona
     * si {@code ambito} coincide con el nombre de una macrozona: NORTE, CENTRO, SUR, AMAZONÍA).
     */
    public AvisoSenamhi(String ambito,
                        String numeroAviso,
                        NivelRiesgo nivel,
                        LocalDate fechaInicio,
                        LocalDate fechaFin) {
        if (ambito == null || ambito.isBlank()) {
            throw new IllegalArgumentException("El departamento o macrozona del aviso no puede ser vacío.");
        }
        Macrozona macroDetectada = intentarReconocerMacrozona(ambito);
        if (macroDetectada != null) {
            this.tipoAlcance = TipoAlcance.MACROZONA;
            this.macrozona = macroDetectada;
            this.departamento = null;
        } else {
            this.tipoAlcance = TipoAlcance.DEPARTAMENTO;
            this.departamento = ambito.trim();
            this.macrozona = null;
        }
        this.numeroAviso = limpiarNumeroAviso(numeroAviso);
        this.nivel = (nivel != null) ? nivel : NivelRiesgo.MEDIO;
        this.fechaInicio = (fechaInicio != null) ? fechaInicio : LocalDate.now();
        this.fechaFin = (fechaFin != null) ? fechaFin : this.fechaInicio;
    }

    /**
     * Crea un aviso oficial de SENAMHI para una macrozona completa (NORTE, CENTRO, SUR o AMAZONÍA).
     */
    public AvisoSenamhi(Macrozona macrozona,
                        String numeroAviso,
                        NivelRiesgo nivel,
                        LocalDate fechaInicio,
                        LocalDate fechaFin) {
        if (macrozona == null) {
            throw new IllegalArgumentException("La macrozona del aviso no puede ser nula.");
        }
        this.tipoAlcance = TipoAlcance.MACROZONA;
        this.macrozona = macrozona;
        this.departamento = null;
        this.numeroAviso = limpiarNumeroAviso(numeroAviso);
        this.nivel = (nivel != null) ? nivel : NivelRiesgo.MEDIO;
        this.fechaInicio = (fechaInicio != null) ? fechaInicio : LocalDate.now();
        this.fechaFin = (fechaFin != null) ? fechaFin : this.fechaInicio;
    }

    public static AvisoSenamhi porDepartamento(String departamento,
                                               String numeroAviso,
                                               NivelRiesgo nivel,
                                               LocalDate fechaInicio,
                                               LocalDate fechaFin) {
        return new AvisoSenamhi(departamento, numeroAviso, nivel, fechaInicio, fechaFin);
    }

    public static AvisoSenamhi porMacrozona(Macrozona macrozona,
                                            String numeroAviso,
                                            NivelRiesgo nivel,
                                            LocalDate fechaInicio,
                                            LocalDate fechaFin) {
        return new AvisoSenamhi(macrozona, numeroAviso, nivel, fechaInicio, fechaFin);
    }

    private static Macrozona intentarReconocerMacrozona(String texto) {
        String norm = normalizarTexto(texto);
        return switch (norm) {
            case "NORTE", "MACROZONA NORTE", "REGION NORTE" -> Macrozona.NORTE;
            case "CENTRO", "MACROZONA CENTRO", "REGION CENTRO" -> Macrozona.CENTRO;
            case "SUR", "MACROZONA SUR", "REGION SUR" -> Macrozona.SUR;
            case "AMAZONIA", "MACROZONA AMAZONIA", "REGION AMAZONIA" -> Macrozona.AMAZONIA;
            default -> null;
        };
    }

    private static String limpiarNumeroAviso(String numero) {
        if (numero == null || numero.isBlank()) {
            return "S/N";
        }
        String limpio = numero.trim();
        if (limpio.toUpperCase().startsWith("N°")) {
            limpio = limpio.substring(2).trim();
        } else if (limpio.toUpperCase().startsWith("Nº")) {
            limpio = limpio.substring(2).trim();
        } else if (limpio.toUpperCase().startsWith("NRO.")) {
            limpio = limpio.substring(4).trim();
        } else if (limpio.toUpperCase().startsWith("NRO")) {
            limpio = limpio.substring(3).trim();
        }
        return limpio.isEmpty() ? "S/N" : limpio;
    }

    /**
     * Indica si el aviso se encuentra vigente en la fecha evaluada:
     * {@code fechaInicio <= fechaEvaluada <= fechaFin}.
     */
    public boolean estaVigente(LocalDate fechaEvaluada) {
        if (fechaEvaluada == null) {
            return false;
        }
        if (estaVencido(fechaEvaluada)) {
            return false;
        }
        if (fechaInicio != null && fechaEvaluada.isBefore(fechaInicio)) {
            return false;
        }
        return true;
    }

    /**
     * Indica si el aviso está vencido respecto a la fecha evaluada
     * ({@code fechaFin} anterior a {@code fechaEvaluada}).
     * Un aviso vencido no se aplica al nivel de riesgo y se muestra como vencido.
     */
    public boolean estaVencido(LocalDate fechaEvaluada) {
        if (fechaEvaluada == null || fechaFin == null) {
            return false;
        }
        return fechaFin.isBefore(fechaEvaluada);
    }

    /**
     * Determina si este aviso oficial (por departamento o por macrozona) aplica a un departamento dado.
     */
    public boolean aplicaADepartamento(String nombreDepartamento, ConfiguracionRiesgo config) {
        if (nombreDepartamento == null || nombreDepartamento.isBlank()) {
            return false;
        }
        if (tipoAlcance == TipoAlcance.DEPARTAMENTO) {
            return normalizarTexto(this.departamento).equals(normalizarTexto(nombreDepartamento));
        } else {
            Macrozona macroDepto = (config != null)
                    ? config.obtenerMacrozonaDepartamento(nombreDepartamento)
                    : Macrozona.desdeTexto(nombreDepartamento);
            return this.macrozona == macroDepto;
        }
    }

    /**
     * Devuelve el mensaje requerido para el panel de detalle cuando el aviso oficial define el nivel:
     * {@code "Nivel establecido por Aviso Senamhi N° X (vigente hasta FECHA)"}.
     */
    public String getMensajeNivelEstablecido() {
        return String.format("Nivel establecido por Aviso Senamhi N° %s (vigente hasta %s)",
                numeroAviso, fechaFin);
    }

    /**
     * Devuelve el texto descriptivo cuando el aviso está vencido en la fecha evaluada.
     */
    public String getMensajeAvisoVencido() {
        return String.format("Aviso Senamhi N° %s (%s) — VENCIDO (venció el %s, no se aplica)",
                numeroAviso, getColorSenamhi(), fechaFin);
    }

    /**
     * Devuelve el estado legible del aviso para la fecha evaluada ("VIGENTE", "VENCIDO" o "PROGRAMADO").
     */
    public String getEstadoVigenciaTexto(LocalDate fechaEvaluada) {
        if (estaVencido(fechaEvaluada)) {
            return "VENCIDO (venció el " + fechaFin + ")";
        }
        if (estaVigente(fechaEvaluada)) {
            return "VIGENTE (del " + fechaInicio + " al " + fechaFin + ")";
        }
        return "PROGRAMADO (inicia el " + fechaInicio + ")";
    }

    public TipoAlcance getTipoAlcance() {
        return tipoAlcance;
    }

    public boolean esPorMacrozona() {
        return tipoAlcance == TipoAlcance.MACROZONA;
    }

    public String getDepartamento() {
        return departamento;
    }

    public Macrozona getMacrozona() {
        return macrozona;
    }

    /**
     * Devuelve el identificador del ámbito (nombre del departamento o clave de la macrozona).
     */
    public String getAmbitoTexto() {
        return (tipoAlcance == TipoAlcance.MACROZONA)
                ? "Macrozona " + macrozona.getEtiqueta()
                : departamento;
    }

    public String getClaveAmbitoUnica() {
        return (tipoAlcance == TipoAlcance.MACROZONA)
                ? "MACROZONA:" + macrozona.name()
                : "DEPARTAMENTO:" + normalizarTexto(departamento);
    }

    public String getNumeroAviso() {
        return numeroAviso;
    }

    public NivelRiesgo getNivel() {
        return nivel;
    }

    public String getColorSenamhi() {
        return nivel.getColorSenamhi();
    }

    public LocalDate getFechaInicio() {
        return fechaInicio;
    }

    public LocalDate getFechaFin() {
        return fechaFin;
    }

    private static String normalizarTexto(String texto) {
        if (texto == null) {
            return "";
        }
        String sinTildes = Normalizer.normalize(texto.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return sinTildes.toUpperCase();
    }

    @Override
    public String toString() {
        return String.format("Aviso Senamhi N° %s [%s - %s] | %s | Vigencia: %s a %s",
                numeroAviso, getColorSenamhi(), nivel.getEtiqueta(),
                getAmbitoTexto(), fechaInicio, fechaFin);
    }
}
