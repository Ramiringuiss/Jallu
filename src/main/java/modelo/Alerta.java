package modelo;

import java.time.LocalDate;

/**
 * Representa una Alerta Hidrometeorológica evaluada para un departamento y fecha específicos.
 * Implementa {@link Comparable} para ser gestionada directamente en la {@code ColaPrioridad<Alerta>}
 * (Montículo Binario de Máximos), de modo que las alertas de nivel CRÍTICO y mayor puntaje
 * del Índice de Riesgo (R) se atiendan siempre primero.
 */
public class Alerta implements Comparable<Alerta> {

    public static final String ADVERTENCIA_DISCREPANCIA_SENAMHI =
            "El pronóstico del modelo no refleja el aviso oficial. Siga las indicaciones de Senamhi e INDECI.";

    private final String departamento;
    private final String regionNatural;
    private final LocalDate fecha;
    private final double indiceRiesgo;
    private final NivelRiesgo nivelRiesgo;
    private final NivelRiesgo nivelCalculadoSistema;
    private final NivelRiesgo nivelSinLimitacion;
    private final boolean limitadoPorCategoriaLluvia;
    private final boolean limitadoPorPisoAbsoluto;
    private final CategoriaLluvia categoriaLluvia;
    private final AvisoSenamhi avisoSenamhiVigente;
    private final AvisoSenamhi avisoSenamhiVencido;
    private final boolean establecidoPorAvisoSenamhi;
    private final double p24Normalizado;
    private final double p72Normalizado;
    private final double anomTNormalizado;
    private final double precip24Mm;
    private final double precip72Mm;
    private final double tmaxC;
    private final EstadoEnfen estadoEnfen;
    private final String recomendacion;

    public Alerta(String departamento,
                  String regionNatural,
                  LocalDate fecha,
                  double indiceRiesgo,
                  NivelRiesgo nivelRiesgo,
                  double p24Normalizado,
                  double p72Normalizado,
                  double anomTNormalizado,
                  double precip24Mm,
                  double precip72Mm,
                  double tmaxC,
                  EstadoEnfen estadoEnfen,
                  String recomendacion) {
        this(
                departamento,
                regionNatural,
                fecha,
                indiceRiesgo,
                nivelRiesgo,
                nivelRiesgo,
                nivelRiesgo,
                false,
                false,
                CategoriaLluvia.LIGERA,
                null,
                null,
                false,
                p24Normalizado,
                p72Normalizado,
                anomTNormalizado,
                precip24Mm,
                precip72Mm,
                tmaxC,
                estadoEnfen,
                recomendacion
        );
    }

    public Alerta(String departamento,
                  String regionNatural,
                  LocalDate fecha,
                  double p24Normalizado,
                  double p72Normalizado,
                  double anomTNormalizado,
                  double indiceRiesgo,
                  NivelRiesgo nivelRiesgo,
                  EstadoEnfen estadoEnfen,
                  double precip24Mm,
                  double precip72Mm,
                  double tmaxC,
                  String recomendacion) {
        this(
                departamento,
                regionNatural,
                fecha,
                indiceRiesgo,
                nivelRiesgo,
                p24Normalizado,
                p72Normalizado,
                anomTNormalizado,
                precip24Mm,
                precip72Mm,
                tmaxC,
                estadoEnfen,
                recomendacion
        );
    }

    public Alerta(String departamento,
                  String regionNatural,
                  LocalDate fecha,
                  double indiceRiesgo,
                  NivelRiesgo nivelRiesgo,
                  NivelRiesgo nivelSinLimitacion,
                  boolean limitadoPorCategoriaLluvia,
                  double p24Normalizado,
                  double p72Normalizado,
                  double anomTNormalizado,
                  double precip24Mm,
                  double precip72Mm,
                  double tmaxC,
                  EstadoEnfen estadoEnfen,
                  String recomendacion) {
        this(
                departamento,
                regionNatural,
                fecha,
                indiceRiesgo,
                nivelRiesgo,
                nivelRiesgo,
                nivelSinLimitacion,
                limitadoPorCategoriaLluvia,
                false,
                CategoriaLluvia.LIGERA,
                null,
                null,
                false,
                p24Normalizado,
                p72Normalizado,
                anomTNormalizado,
                precip24Mm,
                precip72Mm,
                tmaxC,
                estadoEnfen,
                recomendacion
        );
    }

    public Alerta(String departamento,
                  String regionNatural,
                  LocalDate fecha,
                  double indiceRiesgo,
                  NivelRiesgo nivelRiesgo,
                  NivelRiesgo nivelSinLimitacion,
                  boolean limitadoPorCategoriaLluvia,
                  CategoriaLluvia categoriaLluvia,
                  double p24Normalizado,
                  double p72Normalizado,
                  double anomTNormalizado,
                  double precip24Mm,
                  double precip72Mm,
                  double tmaxC,
                  EstadoEnfen estadoEnfen,
                  String recomendacion) {
        this(
                departamento,
                regionNatural,
                fecha,
                indiceRiesgo,
                nivelRiesgo,
                nivelRiesgo,
                nivelSinLimitacion,
                limitadoPorCategoriaLluvia,
                false,
                categoriaLluvia,
                null,
                null,
                false,
                p24Normalizado,
                p72Normalizado,
                anomTNormalizado,
                precip24Mm,
                precip72Mm,
                tmaxC,
                estadoEnfen,
                recomendacion
        );
    }

    public Alerta(String departamento,
                  String regionNatural,
                  LocalDate fecha,
                  double indiceRiesgo,
                  NivelRiesgo nivelRiesgo,
                  NivelRiesgo nivelCalculadoSistema,
                  NivelRiesgo nivelSinLimitacion,
                  boolean limitadoPorCategoriaLluvia,
                  boolean limitadoPorPisoAbsoluto,
                  CategoriaLluvia categoriaLluvia,
                  AvisoSenamhi avisoSenamhiVigente,
                  AvisoSenamhi avisoSenamhiVencido,
                  boolean establecidoPorAvisoSenamhi,
                  double p24Normalizado,
                  double p72Normalizado,
                  double anomTNormalizado,
                  double precip24Mm,
                  double precip72Mm,
                  double tmaxC,
                  EstadoEnfen estadoEnfen,
                  String recomendacion) {
        this.departamento = departamento;
        this.regionNatural = regionNatural;
        this.fecha = fecha;
        this.indiceRiesgo = indiceRiesgo;
        this.nivelRiesgo = (nivelRiesgo != null) ? nivelRiesgo : NivelRiesgo.BAJO;
        this.nivelCalculadoSistema = (nivelCalculadoSistema != null) ? nivelCalculadoSistema : this.nivelRiesgo;
        this.nivelSinLimitacion = (nivelSinLimitacion != null) ? nivelSinLimitacion : this.nivelCalculadoSistema;
        this.limitadoPorCategoriaLluvia = limitadoPorCategoriaLluvia;
        this.limitadoPorPisoAbsoluto = limitadoPorPisoAbsoluto;
        this.categoriaLluvia = (categoriaLluvia != null) ? categoriaLluvia : CategoriaLluvia.LIGERA;
        this.avisoSenamhiVigente = avisoSenamhiVigente;
        this.avisoSenamhiVencido = avisoSenamhiVencido;
        this.establecidoPorAvisoSenamhi = establecidoPorAvisoSenamhi;
        this.p24Normalizado = p24Normalizado;
        this.p72Normalizado = p72Normalizado;
        this.anomTNormalizado = anomTNormalizado;
        this.precip24Mm = precip24Mm;
        this.precip72Mm = precip72Mm;
        this.tmaxC = tmaxC;
        this.estadoEnfen = estadoEnfen;
        this.recomendacion = recomendacion;
    }

    public String getDepartamento() {
        return departamento;
    }

    public String getRegionNatural() {
        return regionNatural;
    }

    public LocalDate getFecha() {
        return fecha;
    }

    public double getIndiceRiesgo() {
        return indiceRiesgo;
    }

    /**
     * Nivel final efectivo mostrado en el mapa y en la cola de alertas:
     * es el MÁXIMO entre el nivel calculado por el sistema y el nivel del aviso oficial vigente de SENAMHI.
     */
    public NivelRiesgo getNivelRiesgo() {
        return nivelRiesgo;
    }

    /**
     * Nivel calculado por el sistema (tras aplicar topes de categoría/pisos de lluvia al índice R),
     * antes de compararlo con un eventual aviso oficial vigente de SENAMHI.
     */
    public NivelRiesgo getNivelCalculadoSistema() {
        return nivelCalculadoSistema;
    }

    /**
     * Nivel bruto derivado únicamente del puntaje R en [0, 100] antes de aplicar topes o pisos de lluvia.
     */
    public NivelRiesgo getNivelSinLimitacion() {
        return nivelSinLimitacion;
    }

    /**
     * Indica si el nivel calculado por el sistema fue limitado por el tope de la categoría de lluvia (SENAMHI sección 5.4).
     */
    public boolean isLimitadoPorCategoriaLluvia() {
        return limitadoPorCategoriaLluvia;
    }

    /**
     * Indica si el nivel calculado por el sistema fue limitado por el piso absoluto de lluvia de su macrozona.
     */
    public boolean isLimitadoPorPisoAbsoluto() {
        return limitadoPorPisoAbsoluto;
    }

    /**
     * Categoría de intensidad de la lluvia de 24 h (Ligera, Moderada, Fuerte, Muy fuerte, Extraordinaria).
     */
    public CategoriaLluvia getCategoriaLluvia() {
        return categoriaLluvia;
    }

    /**
     * Devuelve el mensaje de limitación para mostrar en el panel de detalle cuando el nivel se reduce
     * por el tope de la categoría de lluvia:
     * {@code "Nivel limitado: la lluvia es de categoría X para este departamento"}.
     */
    public String getMensajeLimitacionCategoria() {
        if (!limitadoPorCategoriaLluvia) {
            return "";
        }
        return "Nivel limitado: la lluvia es de categoría " + categoriaLluvia.getEtiqueta() + " para este departamento";
    }

    /**
     * Devuelve el mensaje de limitación cuando el nivel se reduce por el piso absoluto de lluvia de su macrozona.
     */
    public String getMensajeLimitacionPiso() {
        if (!limitadoPorPisoAbsoluto) {
            return "";
        }
        return "Nivel limitado por piso absoluto de lluvia";
    }

    public AvisoSenamhi getAvisoSenamhiVigente() {
        return avisoSenamhiVigente;
    }

    public AvisoSenamhi getAvisoSenamhiVencido() {
        return avisoSenamhiVencido;
    }

    /**
     * Indica si el nivel mostrado fue establecido por un Aviso Meteorológico Oficial vigente de SENAMHI.
     */
    public boolean isEstablecidoPorAvisoSenamhi() {
        return establecidoPorAvisoSenamhi && avisoSenamhiVigente != null;
    }

    /**
     * Devuelve el mensaje oficial cuando el nivel lo establece un aviso vigente de SENAMHI:
     * {@code "Nivel establecido por Aviso Senamhi N° X (vigente hasta FECHA)"}.
     */
    public String getMensajeAvisoSenamhi() {
        if (!isEstablecidoPorAvisoSenamhi()) {
            return "";
        }
        return avisoSenamhiVigente.getMensajeNivelEstablecido();
    }

    /**
     * Indica si existe un aviso oficial de SENAMHI vencido para este departamento en la fecha evaluada.
     */
    public boolean tieneAvisoSenamhiVencido() {
        return avisoSenamhiVencido != null;
    }

    /**
     * Devuelve el mensaje descriptivo del aviso vencido (que no se aplica al nivel de riesgo).
     */
    public String getMensajeAvisoSenamhiVencido() {
        if (avisoSenamhiVencido == null) {
            return "";
        }
        return avisoSenamhiVencido.getMensajeAvisoVencido();
    }

    /**
     * Indica si el nivel calculado por el modelo es BAJO pero existe un aviso oficial vigente
     * de nivel Naranja (ALTO) o Rojo (CRÍTICO), por lo que debe mostrarse la advertencia de discrepancia.
     */
    public boolean tieneAdvertenciaDiscrepanciaSenamhi() {
        if (nivelCalculadoSistema != NivelRiesgo.BAJO || avisoSenamhiVigente == null) {
            return false;
        }
        NivelRiesgo nivelOficial = avisoSenamhiVigente.getNivel();
        return nivelOficial == NivelRiesgo.ALTO || nivelOficial == NivelRiesgo.CRITICO;
    }

    /**
     * Devuelve la advertencia visible cuando el nivel calculado es BAJO y hay un aviso oficial naranja o rojo:
     * {@code "El pronóstico del modelo no refleja el aviso oficial. Siga las indicaciones de Senamhi e INDECI."}
     */
    public String getMensajeAdvertenciaSenamhi() {
        if (!tieneAdvertenciaDiscrepanciaSenamhi()) {
            return "";
        }
        return ADVERTENCIA_DISCREPANCIA_SENAMHI;
    }

    public double getP24Normalizado() {
        return p24Normalizado;
    }

    public double getP72Normalizado() {
        return p72Normalizado;
    }

    public double getAnomTNormalizado() {
        return anomTNormalizado;
    }

    public double getPrecip24Mm() {
        return precip24Mm;
    }

    public double getPrecip72Mm() {
        return precip72Mm;
    }

    public double getTmaxC() {
        return tmaxC;
    }

    public EstadoEnfen getEstadoEnfen() {
        return estadoEnfen;
    }

    public String getRecomendacion() {
        return recomendacion;
    }

    /**
     * Criterio de prioridad para la ColaPrioridad (Max-Heap):
     * 1. Mayor nivel de severidad (CRÍTICO > ALTO > MEDIO > BAJO).
     * 2. Mayor puntaje numérico del Índice de Riesgo R (0 a 100).
     * 3. Mayor precipitación acumulada en 24h.
     * 4. Fecha más reciente.
     */
    @Override
    public int compareTo(Alerta otra) {
        int cmpNivel = Integer.compare(this.nivelRiesgo.getPrioridad(), otra.nivelRiesgo.getPrioridad());
        if (cmpNivel != 0) {
            return cmpNivel;
        }
        int cmpIndice = Double.compare(this.indiceRiesgo, otra.indiceRiesgo);
        if (cmpIndice != 0) {
            return cmpIndice;
        }
        int cmpPrecip = Double.compare(this.precip24Mm, otra.precip24Mm);
        if (cmpPrecip != 0) {
            return cmpPrecip;
        }
        return this.fecha.compareTo(otra.fecha);
    }

    @Override
    public String toString() {
        StringBuilder extras = new StringBuilder();
        if (isEstablecidoPorAvisoSenamhi()) {
            extras.append(" [").append(getMensajeAvisoSenamhi())
                    .append(" | Calculado=").append(nivelCalculadoSistema.getEtiqueta()).append("]");
        } else if (limitadoPorCategoriaLluvia) {
            extras.append(" [").append(getMensajeLimitacionCategoria()).append("]");
        } else if (limitadoPorPisoAbsoluto) {
            extras.append(" [").append(getMensajeLimitacionPiso()).append("]");
        }
        return String.format("[%s | R=%5.1f/100] %-13s (%-6s) | %s | P24=%5.1fmm (%s), P72=%5.1fmm, Tmax=%4.1f°C | ENFEN: %s%s",
                nivelRiesgo.getEtiqueta(), indiceRiesgo, departamento, regionNatural, fecha,
                precip24Mm, categoriaLluvia.getEtiqueta(), precip72Mm, tmaxC, estadoEnfen.getEtiqueta(), extras);
    }
}
