package logica;

import modelo.Alerta;
import modelo.AvisoSenamhi;
import modelo.CategoriaLluvia;
import modelo.ClimaDiario;
import modelo.Climatologia;
import modelo.ConfiguracionRiesgo;
import modelo.Macrozona;
import modelo.NivelRiesgo;
import modelo.UmbralLluvia;
import modelo.Zona;

/**
 * Motor matemático encargado de calcular el Índice de Riesgo Hidrometeorológico (R)
 * en la escala [0, 100] según la definición del proyecto:
 *
 *   R_base = 0.50 * P24_norm + 0.30 * P72_norm + 0.20 * AnomT_norm
 *   R = min(100, R_base * Factor_ENFEN_Macrozona)
 *
 * Calibración de lluvia, pisos regionales, categorías de intensidad y avisos oficiales de SENAMHI:
 * - Si la lluvia del día es menor al umbral de día lluvioso ({@code umbral_dia_lluvioso},
 *   por defecto 1.0 mm), el puntaje de lluvia {@code P24_norm} es 0.
 * - Si la lluvia acumulada de 72 horas es menor a {@code umbral_dia_lluvioso}, {@code P72_norm} es 0.
 * - Factor ENFEN diferenciado por macrozona (NORTE, CENTRO, SUR y AMAZONÍA).
 * - Pisos absolutos de lluvia diferenciados por macrozona (Norte, Centro, Sur, Amazonía),
 *   editables en la configuración.
 * - Tope de nivel de riesgo según la categoría anual de la lluvia de 24 h del departamento
 *   ({@link CategoriaLluvia}: Ligera hasta P50, Moderada P50 a P90, Fuerte P90 a P95,
 *   Muy fuerte P95 a P99, Extraordinaria desde P99).
 * - Integración con Avisos Meteorológicos Oficiales de SENAMHI: el nivel final mostrado en el mapa
 *   y en la cola de alertas es el MÁXIMO entre el nivel calculado por el sistema y el nivel del
 *   aviso oficial vigente en esa fecha (los avisos vencidos no se aplican y se marcan como vencidos).
 */
public class CalculadorRiesgo {

    private final ConfiguracionRiesgo configuracion;

    public CalculadorRiesgo(ConfiguracionRiesgo configuracion) {
        if (configuracion == null) {
            throw new IllegalArgumentException("La configuración de riesgo no puede ser nula.");
        }
        this.configuracion = configuracion;
    }

    /**
     * Normaliza la precipitación de 24 horas (mm) a un puntaje en el rango [0, 100]
     * comparándola contra la media mensual y los percentiles históricos P90 y P95.
     *
     * REGLA DE DÍA SECO: Si {@code precip24Mm < umbral_dia_lluvioso} (1.0 mm por defecto),
     * el puntaje de lluvia es 0.
     *
     * Escala por tramos para días lluviosos:
     * - [0 .. media]     -> [0 .. 25]   (Rango Normal / Bajo)
     * - (media .. P90]   -> (25 .. 50]  (Rango Moderado / Medio)
     * - (P90 .. P95]     -> (50 .. 75]  (Rango Severo / Alto - supera percentil 90)
     * - > P95            -> (75 .. 100] (Rango Extremo / Crítico - supera percentil 95)
     */
    public double normalizarPrecipitacion24h(double precip24Mm, Climatologia clim) {
        if (precip24Mm <= 0 || precip24Mm < configuracion.getUmbralDiaLluvioso()) {
            return 0.0;
        }
        double media = Math.max(0.5, clim.getPrecipMedia());
        double p90 = Math.max(media + 1.0, clim.getP90());
        double p95 = Math.max(p90 + 1.0, clim.getP95());
        double topeCritico = p95 * 1.5;

        double puntaje;
        if (precip24Mm <= media) {
            puntaje = (precip24Mm / media) * 25.0;
        } else if (precip24Mm <= p90) {
            puntaje = 25.0 + ((precip24Mm - media) / (p90 - media)) * 25.0;
        } else if (precip24Mm <= p95) {
            puntaje = 50.0 + ((precip24Mm - p90) / (p95 - p90)) * 25.0;
        } else {
            double exceso = (precip24Mm - p95) / Math.max(1.0, topeCritico - p95);
            puntaje = 75.0 + exceso * 25.0;
        }
        return acotar0a100(puntaje);
    }

    /**
     * Alias de {@link #normalizarPrecipitacion24h(double, Climatologia)}.
     */
    public double normalizarP24(double precip24Mm, Climatologia clim) {
        return normalizarPrecipitacion24h(precip24Mm, clim);
    }

    /**
     * Normaliza la precipitación acumulada en 72 horas (3 días consecutivos) al rango [0, 100].
     * Si el acumulado de 3 días es menor al umbral de día lluvioso, el puntaje es 0.
     */
    public double normalizarPrecipitacion72h(double precip72Mm, Climatologia clim) {
        if (precip72Mm <= 0 || precip72Mm < configuracion.getUmbralDiaLluvioso()) {
            return 0.0;
        }
        double media72 = Math.max(1.5, clim.getPrecipMedia() * 2.5);
        double umbralMedio72 = Math.max(media72 + 2.0, clim.getP90() * 2.0);
        double umbralAlto72 = Math.max(umbralMedio72 + 2.0, clim.getP95() * 2.2);
        double topeCritico72 = umbralAlto72 * 1.5;

        double puntaje;
        if (precip72Mm <= media72) {
            puntaje = (precip72Mm / media72) * 25.0;
        } else if (precip72Mm <= umbralMedio72) {
            puntaje = 25.0 + ((precip72Mm - media72) / (umbralMedio72 - media72)) * 25.0;
        } else if (precip72Mm <= umbralAlto72) {
            puntaje = 50.0 + ((precip72Mm - umbralMedio72) / (umbralAlto72 - umbralMedio72)) * 25.0;
        } else {
            double exceso = (precip72Mm - umbralAlto72) / Math.max(1.0, topeCritico72 - umbralAlto72);
            puntaje = 75.0 + exceso * 25.0;
        }
        return acotar0a100(puntaje);
    }

    /**
     * Normaliza la anomalía térmica (en desviaciones estándar Z = (Tmax - Tmax_media) / Tmax_desv)
     * al rango [0, 100].
     */
    public double normalizarAnomaliaTermica(double tmaxActual, Climatologia clim) {
        double desv = Math.max(0.5, clim.getTmaxDesv());
        double zScore = (tmaxActual - clim.getTmaxMedia()) / desv;

        if (zScore <= 0.0) {
            return 0.0;
        }
        double puntaje = (zScore / 3.0) * 100.0;
        return acotar0a100(puntaje);
    }

    /**
     * Calcula el puntaje compuesto R en [0, 100] usando el factor ENFEN de la macrozona NORTE.
     */
    public double calcularPuntajeRiesgo(double p24Norm, double p72Norm, double anomTNorm) {
        return calcularPuntajeRiesgoConFactor(p24Norm, p72Norm, anomTNorm, configuracion.obtenerFactorActual());
    }

    /**
     * Calcula el puntaje compuesto R en [0, 100] aplicando el factor ENFEN específico del departamento
     * según su macrozona configurada (NORTE, CENTRO, SUR o AMAZONÍA).
     */
    public double calcularPuntajeRiesgoParaDepartamento(double p24Norm,
                                                        double p72Norm,
                                                        double anomTNorm,
                                                        String nombreDepartamento) {
        double factorDepto = configuracion.obtenerFactorDepartamento(nombreDepartamento);
        return calcularPuntajeRiesgoConFactor(p24Norm, p72Norm, anomTNorm, factorDepto);
    }

    private double calcularPuntajeRiesgoConFactor(double p24Norm, double p72Norm, double anomTNorm, double factorEnfen) {
        double base = (configuracion.getPesoPrecipitacion24h() * p24Norm)
                + (configuracion.getPesoPrecipitacion72h() * p72Norm)
                + (configuracion.getPesoAnomaliaTermica() * anomTNorm);

        double ajustado = base * factorEnfen;
        return acotar0a100(ajustado);
    }

    /**
     * Evalúa los datos de un día para un departamento aplicando los pisos absolutos de lluvia de su
     * macrozona y los avisos oficiales vigentes de SENAMHI.
     */
    public Alerta evaluarRiesgoDiario(ClimaDiario diaActual,
                                      double precipAcumulada72h,
                                      Climatologia climatologia,
                                      Zona zona) {
        return evaluarRiesgoDiario(diaActual, precipAcumulada72h, climatologia, zona, null);
    }

    /**
     * Evalúa los datos de un día para un departamento y construye siempre el objeto {@link Alerta}
     * resultante con:
     * 1) El puntaje R original en [0, 100].
     * 2) El nivel calculado por el sistema (aplicando el piso absoluto de lluvia por macrozona
     *    y el tope configurable por categoría de lluvia de SENAMHI sección 5.4).
     * 3) El nivel final efectivo como el MÁXIMO entre el nivel calculado por el sistema y el
     *    nivel del aviso meteorológico oficial vigente de SENAMHI en esa fecha (los avisos vencidos
     *    no se aplican y se informan como vencidos).
     */
    public Alerta evaluarRiesgoDiario(ClimaDiario diaActual,
                                      double precipAcumulada72h,
                                      Climatologia climatologia,
                                      Zona zona,
                                      UmbralLluvia umbralLluvia) {
        double p24Norm = normalizarPrecipitacion24h(diaActual.getPrecipMm(), climatologia);
        double p72Norm = normalizarPrecipitacion72h(precipAcumulada72h, climatologia);
        double anomTNorm = normalizarAnomaliaTermica(diaActual.getTmaxC(), climatologia);

        String nombreDepto = (zona != null) ? zona.getDepartamento() : diaActual.getDepartamento();
        double indiceFinal = calcularPuntajeRiesgoParaDepartamento(p24Norm, p72Norm, anomTNorm, nombreDepto);

        NivelRiesgo nivelSinLimitacion = configuracion.clasificarIndice(indiceFinal);

        // 1. Piso absoluto de lluvia según la macrozona del departamento (Norte, Centro, Sur, Amazonía)
        Macrozona macrozona = configuracion.obtenerMacrozonaDepartamento(nombreDepto);
        NivelRiesgo nivelTrasPiso = configuracion.aplicarPisoAbsolutoLluvia(
                nivelSinLimitacion, diaActual.getPrecipMm(), precipAcumulada72h, macrozona
        );
        boolean limitadoPorPiso = (nivelTrasPiso.getPrioridad() < nivelSinLimitacion.getPrioridad());

        // 2. Categoría de intensidad de lluvia en 24 h (SENAMHI sección 5.4)
        UmbralLluvia umbralEfectivo = (umbralLluvia != null)
                ? umbralLluvia
                : construirUmbralRespaldoDesdeClimatologia(nombreDepto, climatologia);
        CategoriaLluvia categoriaLluvia = umbralEfectivo.clasificarPrecipitacion24h(diaActual.getPrecipMm());

        boolean limitadoPorCategoria = false;
        NivelRiesgo nivelCalculadoSistema;
        if (umbralLluvia != null) {
            NivelRiesgo nivelTrasCategoria = configuracion.aplicarTopePorCategoriaLluvia(nivelSinLimitacion, categoriaLluvia);
            limitadoPorCategoria = (nivelTrasCategoria.getPrioridad() < nivelSinLimitacion.getPrioridad());
            nivelCalculadoSistema = (nivelTrasPiso.getPrioridad() < nivelTrasCategoria.getPrioridad())
                    ? nivelTrasPiso
                    : nivelTrasCategoria;
        } else {
            nivelCalculadoSistema = nivelTrasPiso;
        }

        // 3. Aviso meteorológico oficial vigente de SENAMHI (máximo entre calculado y oficial vigente)
        AvisoSenamhi avisoVigente = configuracion.obtenerAvisoSenamhiVigenteParaDepartamento(
                nombreDepto, diaActual.getFecha()
        );
        AvisoSenamhi avisoVencido = (avisoVigente == null)
                ? configuracion.obtenerAvisoSenamhiVencidoParaDepartamento(nombreDepto, diaActual.getFecha())
                : null;

        NivelRiesgo nivelFinal = nivelCalculadoSistema;
        boolean establecidoPorAviso = false;
        if (avisoVigente != null) {
            NivelRiesgo nivelOficial = avisoVigente.getNivel();
            nivelFinal = NivelRiesgo.maximo(nivelCalculadoSistema, nivelOficial);
            establecidoPorAviso = (nivelOficial.getPrioridad() > nivelCalculadoSistema.getPrioridad())
                    || (nivelOficial.getPrioridad() == nivelCalculadoSistema.getPrioridad()
                    && nivelOficial != NivelRiesgo.BAJO);
        }

        String regionNatural = (zona != null) ? zona.getRegionNatural() : "Costa";
        String recomendacion = generarRecomendacionPreventiva(
                nivelFinal, regionNatural, diaActual.getPrecipMm(), precipAcumulada72h
        );

        return new Alerta(
                diaActual.getDepartamento(),
                regionNatural,
                diaActual.getFecha(),
                indiceFinal,
                nivelFinal,
                nivelCalculadoSistema,
                nivelSinLimitacion,
                limitadoPorCategoria,
                limitadoPorPiso,
                categoriaLluvia,
                avisoVigente,
                avisoVencido,
                establecidoPorAviso,
                p24Norm,
                p72Norm,
                anomTNorm,
                diaActual.getPrecipMm(),
                precipAcumulada72h,
                diaActual.getTmaxC(),
                configuracion.getEstadoEnfenActual(),
                recomendacion
        );
    }

    /**
     * Construye un {@link UmbralLluvia} de respaldo a partir de la {@link Climatologia} cuando se invoca
     * la sobrecarga de 4 argumentos sin archivo de umbrales explícito.
     */
    private UmbralLluvia construirUmbralRespaldoDesdeClimatologia(String departamento, Climatologia climatologia) {
        double umbralDia = configuracion.getUmbralDiaLluvioso();
        if (climatologia == null) {
            return new UmbralLluvia(
                    departamento,
                    Math.max(umbralDia, 3.0),
                    configuracion.getMinimoP90ZonaDesertica(),
                    configuracion.getMinimoP95ZonaDesertica(),
                    configuracion.getMinimoP95ZonaDesertica() * 1.35
            );
        }
        double p90 = Math.max(umbralDia + 1.0, climatologia.getP90());
        double p95 = Math.max(p90 + 0.5, climatologia.getP95());
        double p50 = Math.max(umbralDia, Math.min(p90 * 0.65, Math.max(umbralDia + 0.5, climatologia.getPrecipMedia())));
        double p99 = p95 + 1.85 * Math.max(0.8, p95 - p90);
        return new UmbralLluvia(departamento, p50, p90, p95, p99);
    }

    /**
     * Evalúa si corresponde generar una alerta activa en la {@code ColaPrioridad}.
     */
    public Alerta evaluarAlerta(ClimaDiario diaActual,
                                double precipAcumulada72h,
                                Climatologia climatologia,
                                Zona zona) {
        return evaluarAlerta(diaActual, precipAcumulada72h, climatologia, zona, null);
    }

    /**
     * Evalúa si corresponde generar una alerta activa en la {@code ColaPrioridad} considerando
     * el {@link UmbralLluvia} del departamento y cualquier {@link AvisoSenamhi} vigente.
     * Solo se genera alerta si el nivel final (máximo entre calculado y oficial vigente)
     * alcanza o supera {@code nivel_minimo_alerta} (por defecto MEDIO).
     */
    public Alerta evaluarAlerta(ClimaDiario diaActual,
                                double precipAcumulada72h,
                                Climatologia climatologia,
                                Zona zona,
                                UmbralLluvia umbralLluvia) {
        Alerta evaluada = evaluarRiesgoDiario(diaActual, precipAcumulada72h, climatologia, zona, umbralLluvia);
        if (configuracion.debeGenerarAlerta(evaluada.getNivelRiesgo())) {
            return evaluada;
        }
        return null;
    }

    /**
     * Genera recomendaciones de prevención específicas según el nivel de riesgo y la región natural.
     */
    public String generarRecomendacionPreventiva(NivelRiesgo nivel,
                                                 String regionNatural,
                                                 double precip24Mm,
                                                 double precip72Mm) {
        return switch (nivel) {
            case CRITICO -> {
                if ("Costa".equalsIgnoreCase(regionNatural)) {
                    yield "EVACUACIÓN INMEDIATA de quebradas secas y riberas (riesgo inminente de desborde e inundación urbana por El Niño Costero). Activar COER/INDECI.";
                } else if ("Sierra".equalsIgnoreCase(regionNatural)) {
                    yield "ALERTA MÁXIMA DE HUAICOS y deslizamientos en taludes y carreteras interprovinciales. Restringir tránsito pesado y evacuar laderas inestables.";
                } else {
                    yield "ALERTA ROJA HIDROLÓGICA por crecida extraordinaria de ríos amazónicos. Reubicar población ribereña a zonas altas.";
                }
            }
            case ALTO -> {
                if ("Costa".equalsIgnoreCase(regionNatural)) {
                    yield "Activar defensas ribereñas, motobombas y limpieza urgente de drenes pluviales. Alerta ante activación de quebradas.";
                } else if ("Sierra".equalsIgnoreCase(regionNatural)) {
                    yield "Monitoreo permanente de quebradas y cuencas medias; preparar maquinaria vial ante posibles derrumbes y huaicos.";
                } else {
                    yield "Vigilancia de niveles de ríos y erosión fluvial en comunidades nativas y puertos fluviales.";
                }
            }
            case MEDIO -> "Precaución meteorológica: limpiar canaletas y techos, vigilar el incremento de caudal de ríos y seguir los boletines del SENAMHI y ENFEN.";
            case BAJO -> "Condiciones dentro de los parámetros habituales o de déficit hídrico. Mantener limpieza preventiva de cauces y canales.";
        };
    }

    public ConfiguracionRiesgo getConfiguracion() {
        return configuracion;
    }

    private double acotar0a100(double valor) {
        if (valor < 0.0) {
            return 0.0;
        }
        if (valor > 100.0) {
            return 100.0;
        }
        return valor;
    }
}
