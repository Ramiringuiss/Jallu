package modelo;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;

/**
 * Contiene los parámetros configurables del Índice de Riesgo Hidrometeorológico,
 * los factores multiplicadores del estado oficial del ENFEN diferenciados por macrozona
 * (NORTE, CENTRO, SUR y AMAZONÍA), los pisos absolutos provisionales de lluvia diferenciados
 * por macrozona, los topes configurables por categoría de intensidad de lluvia
 * (SENAMHI sección 5.4: Ligera, Moderada, Fuerte, Muy fuerte, Extraordinaria),
 * los Avisos Meteorológicos Oficiales de SENAMHI (por departamento o por macrozona),
 * el nivel mínimo configurable para emitir alertas activas y los parámetros de zonas desérticas.
 */
public class ConfiguracionRiesgo {

    public static final String COMUNICADO_ENFEN_DEFECTO =
            "Alerta — Comunicado ENFEN N° 19-2026 (verificar en enfen.imarpe.gob.pe)";
    public static final String FECHA_COMUNICADO_ENFEN_DEFECTO = "2026-11-01";

    public static final String DEPTOS_NORTE_DEFECTO =
            "Tumbes,Piura,Lambayeque,La Libertad,Cajamarca";
    public static final String DEPTOS_CENTRO_DEFECTO =
            "Ancash,Lima,Callao,Ica,Huanuco,Pasco,Junin,Huancavelica";
    public static final String DEPTOS_SUR_DEFECTO =
            "Arequipa,Moquegua,Tacna,Puno,Cusco,Apurimac,Ayacucho,Madre de Dios";
    public static final String DEPTOS_AMAZONIA_DEFECTO =
            "Loreto,Ucayali,San Martin,Amazonas";

    // Pisos absolutos de lluvia por macrozona (mm) — VALORES INICIALES PROVISIONALES:
    // Deben tomarse de las tablas de umbrales del documento técnico de SENAMHI
    // ("Determinación de umbrales de temperatura y precipitación de la cuenca del río Chicama"
    // y estudios regionales homólogos de SENAMHI).
    public static final double PISO_24H_ALTO_NORTE_PROVISIONAL = 15.0;
    public static final double PISO_24H_CRITICO_NORTE_PROVISIONAL = 25.0;
    public static final double PISO_72H_CRITICO_NORTE_PROVISIONAL = 45.0;

    public static final double PISO_24H_ALTO_CENTRO_PROVISIONAL = 10.0;
    public static final double PISO_24H_CRITICO_CENTRO_PROVISIONAL = 20.0;
    public static final double PISO_72H_CRITICO_CENTRO_PROVISIONAL = 35.0;

    public static final double PISO_24H_ALTO_SUR_PROVISIONAL = 8.0;
    public static final double PISO_24H_CRITICO_SUR_PROVISIONAL = 18.0;
    public static final double PISO_72H_CRITICO_SUR_PROVISIONAL = 30.0;

    public static final double PISO_24H_ALTO_AMAZONIA_PROVISIONAL = 25.0;
    public static final double PISO_24H_CRITICO_AMAZONIA_PROVISIONAL = 45.0;
    public static final double PISO_72H_CRITICO_AMAZONIA_PROVISIONAL = 80.0;

    private double pesoPrecipitacion24h;
    private double pesoPrecipitacion72h;
    private double pesoAnomaliaTermica;

    private double umbralBajoMaximo;
    private double umbralMedioMaximo;
    private double umbralAltoMaximo;

    // Factores globales (compatibilidad y asignados por defecto a la macrozona NORTE)
    private double factorEnfenNoActivo;
    private double factorEnfenVigilancia;
    private double factorEnfenAlerta;

    // Factores ENFEN por Macrozona (índice = Macrozona.ordinal()) y por EstadoEnfen
    private final double[] factoresNoActivoPorMacrozona;
    private final double[] factoresVigilanciaPorMacrozona;
    private final double[] factoresAlertaPorMacrozona;

    // Pisos absolutos de lluvia por Macrozona (índice = Macrozona.ordinal())
    private final double[] lluvia24hMinimaAltoPorMacrozona;
    private final double[] lluvia24hMinimaCriticoPorMacrozona;
    private final double[] lluvia72hMinimaCriticoPorMacrozona;

    // Listas editables de departamentos por macrozona (separadas por coma)
    private final String[] departamentosPorMacrozona;

    // Topes configurables de nivel de riesgo por categoría de lluvia (índice = CategoriaLluvia.ordinal())
    private final NivelRiesgo[] topesPorCategoriaLluvia;

    // Avisos meteorológicos oficiales de SENAMHI (por departamento o por macrozona)
    private final ArrayList<AvisoSenamhi> avisosSenamhi;

    private EstadoEnfen estadoEnfenActual;
    private NivelRiesgo nivelMinimoAlerta;

    // Parámetros de calibración para días lluviosos y zonas desérticas
    private double umbralDiaLluvioso;
    private double minimoP90ZonaDesertica;
    private double minimoP95ZonaDesertica;

    // Metadatos del comunicado ENFEN y última actualización de datos reales
    private String numeroComunicadoEnfen;
    private String fechaComunicadoEnfen;
    private String ultimaActualizacionReales;

    /**
     * Crea la configuración con los valores oficiales por defecto del modelo matemático:
     * R = 0.50 * P24_norm + 0.30 * P72_norm + 0.20 * AnomT_norm
     * Niveles: 0-25 BAJO, 26-50 MEDIO, 51-75 ALTO, 76-100 CRÍTICO.
     * Nivel mínimo para generar alerta en ColaPrioridad: MEDIO.
     * Umbral de día lluvioso: 1.0 mm (SENAMHI usa 0.1 mm en estaciones de superficie).
     */
    public ConfiguracionRiesgo() {
        this.pesoPrecipitacion24h = 0.50;
        this.pesoPrecipitacion72h = 0.30;
        this.pesoAnomaliaTermica = 0.20;

        this.umbralBajoMaximo = 25.0;
        this.umbralMedioMaximo = 50.0;
        this.umbralAltoMaximo = 75.0;

        this.factorEnfenNoActivo = 1.00;
        this.factorEnfenVigilancia = 1.10;
        this.factorEnfenAlerta = 1.25;

        int numMacrozonas = Macrozona.values().length;
        this.factoresNoActivoPorMacrozona = new double[numMacrozonas];
        this.factoresVigilanciaPorMacrozona = new double[numMacrozonas];
        this.factoresAlertaPorMacrozona = new double[numMacrozonas];
        this.lluvia24hMinimaAltoPorMacrozona = new double[numMacrozonas];
        this.lluvia24hMinimaCriticoPorMacrozona = new double[numMacrozonas];
        this.lluvia72hMinimaCriticoPorMacrozona = new double[numMacrozonas];
        this.departamentosPorMacrozona = new String[numMacrozonas];

        // Por defecto el factor del estado ENFEN se aplica a NORTE; las demás macrozonas quedan en 1.00
        for (Macrozona m : Macrozona.values()) {
            int i = m.ordinal();
            this.factoresNoActivoPorMacrozona[i] = 1.00;
            this.factoresVigilanciaPorMacrozona[i] = (m == Macrozona.NORTE) ? this.factorEnfenVigilancia : 1.00;
            this.factoresAlertaPorMacrozona[i] = (m == Macrozona.NORTE) ? this.factorEnfenAlerta : 1.00;
        }

        // Pisos absolutos iniciales PROVISIONALES por macrozona (deben tomarse de las tablas del documento técnico de SENAMHI)
        setPisosLluviaMacrozona(Macrozona.NORTE,
                PISO_24H_ALTO_NORTE_PROVISIONAL, PISO_24H_CRITICO_NORTE_PROVISIONAL, PISO_72H_CRITICO_NORTE_PROVISIONAL);
        setPisosLluviaMacrozona(Macrozona.CENTRO,
                PISO_24H_ALTO_CENTRO_PROVISIONAL, PISO_24H_CRITICO_CENTRO_PROVISIONAL, PISO_72H_CRITICO_CENTRO_PROVISIONAL);
        setPisosLluviaMacrozona(Macrozona.SUR,
                PISO_24H_ALTO_SUR_PROVISIONAL, PISO_24H_CRITICO_SUR_PROVISIONAL, PISO_72H_CRITICO_SUR_PROVISIONAL);
        setPisosLluviaMacrozona(Macrozona.AMAZONIA,
                PISO_24H_ALTO_AMAZONIA_PROVISIONAL, PISO_24H_CRITICO_AMAZONIA_PROVISIONAL, PISO_72H_CRITICO_AMAZONIA_PROVISIONAL);

        this.departamentosPorMacrozona[Macrozona.NORTE.ordinal()] = DEPTOS_NORTE_DEFECTO;
        this.departamentosPorMacrozona[Macrozona.CENTRO.ordinal()] = DEPTOS_CENTRO_DEFECTO;
        this.departamentosPorMacrozona[Macrozona.SUR.ordinal()] = DEPTOS_SUR_DEFECTO;
        this.departamentosPorMacrozona[Macrozona.AMAZONIA.ordinal()] = DEPTOS_AMAZONIA_DEFECTO;

        // Topes por categoría de lluvia (SENAMHI sección 5.4)
        CategoriaLluvia[] categorias = CategoriaLluvia.values();
        this.topesPorCategoriaLluvia = new NivelRiesgo[categorias.length];
        for (CategoriaLluvia cat : categorias) {
            this.topesPorCategoriaLluvia[cat.ordinal()] = cat.getTopePorDefecto();
        }

        this.avisosSenamhi = new ArrayList<>();

        this.estadoEnfenActual = EstadoEnfen.ALERTA;
        this.nivelMinimoAlerta = NivelRiesgo.MEDIO;

        this.umbralDiaLluvioso = 1.0;
        this.minimoP90ZonaDesertica = 8.0;
        this.minimoP95ZonaDesertica = 15.0;

        this.numeroComunicadoEnfen = COMUNICADO_ENFEN_DEFECTO;
        this.fechaComunicadoEnfen = FECHA_COMUNICADO_ENFEN_DEFECTO;
        this.ultimaActualizacionReales = "Sin descargas recientes";
    }

    /**
     * Constructor parametrizado completo (mantenido para pruebas unitarias).
     */
    public ConfiguracionRiesgo(double pesoPrecipitacion24h,
                               double pesoPrecipitacion72h,
                               double pesoAnomaliaTermica,
                               double umbralBajoMaximo,
                               double umbralMedioMaximo,
                               double umbralAltoMaximo,
                               double factorEnfenNoActivo,
                               double factorEnfenVigilancia,
                               double factorEnfenAlerta,
                               EstadoEnfen estadoEnfenActual,
                               NivelRiesgo nivelMinimoAlerta,
                               double umbralDiaLluvioso,
                               int minDiasLluviososIgnored,
                               double minimoP90ZonaDesertica,
                               double minimoP95ZonaDesertica,
                               String numeroComunicadoEnfen,
                               String fechaComunicadoEnfen,
                               String ultimaActualizacionReales) {
        this();
        this.pesoPrecipitacion24h = pesoPrecipitacion24h;
        this.pesoPrecipitacion72h = pesoPrecipitacion72h;
        this.pesoAnomaliaTermica = pesoAnomaliaTermica;
        this.umbralBajoMaximo = umbralBajoMaximo;
        this.umbralMedioMaximo = umbralMedioMaximo;
        this.umbralAltoMaximo = umbralAltoMaximo;
        setFactorEnfenNoActivo(factorEnfenNoActivo);
        setFactorEnfenVigilancia(factorEnfenVigilancia);
        setFactorEnfenAlerta(factorEnfenAlerta);
        setEstadoEnfenActual(estadoEnfenActual);
        setNivelMinimoAlerta(nivelMinimoAlerta);
        this.umbralDiaLluvioso = umbralDiaLluvioso;
        this.minimoP90ZonaDesertica = minimoP90ZonaDesertica;
        this.minimoP95ZonaDesertica = minimoP95ZonaDesertica;
        setNumeroComunicadoEnfen(numeroComunicadoEnfen);
        setFechaComunicadoEnfen(fechaComunicadoEnfen);
        setUltimaActualizacionReales(ultimaActualizacionReales);
    }

    /**
     * Devuelve el factor multiplicador nacional de referencia (correspondiente a la macrozona NORTE).
     */
    public double obtenerFactorActual() {
        return obtenerFactorMacrozona(Macrozona.NORTE, estadoEnfenActual);
    }

    /**
     * Devuelve el factor multiplicador correspondiente a una macrozona y un estado ENFEN específicos.
     */
    public double obtenerFactorMacrozona(Macrozona macrozona, EstadoEnfen estado) {
        Macrozona m = (macrozona != null) ? macrozona : Macrozona.NORTE;
        EstadoEnfen e = (estado != null) ? estado : estadoEnfenActual;
        int idx = m.ordinal();
        return switch (e) {
            case NO_ACTIVO -> factoresNoActivoPorMacrozona[idx];
            case VIGILANCIA -> factoresVigilanciaPorMacrozona[idx];
            case ALERTA -> factoresAlertaPorMacrozona[idx];
        };
    }

    /**
     * Devuelve el factor ENFEN activo aplicable a un departamento específico según su macrozona.
     */
    public double obtenerFactorDepartamento(String nombreDepartamento) {
        Macrozona macrozona = obtenerMacrozonaDepartamento(nombreDepartamento);
        return obtenerFactorMacrozona(macrozona, estadoEnfenActual);
    }

    /**
     * Determina a qué macrozona pertenece un departamento comparando nombres normalizados
     * (sin tildes y en mayúsculas) contra las listas editables de la configuración.
     */
    public Macrozona obtenerMacrozonaDepartamento(String nombreDepartamento) {
        if (nombreDepartamento == null || nombreDepartamento.isBlank()) {
            return Macrozona.CENTRO;
        }
        String buscado = normalizarNombre(nombreDepartamento);
        for (Macrozona m : Macrozona.values()) {
            String lista = departamentosPorMacrozona[m.ordinal()];
            if (lista != null) {
                String[] partes = lista.split(",");
                for (String p : partes) {
                    if (normalizarNombre(p).equals(buscado)) {
                        return m;
                    }
                }
            }
        }
        return Macrozona.CENTRO;
    }

    public void setFactorMacrozona(Macrozona macrozona, EstadoEnfen estado, double factor) {
        if (macrozona == null || estado == null || factor <= 0) {
            return;
        }
        int idx = macrozona.ordinal();
        switch (estado) {
            case NO_ACTIVO -> {
                factoresNoActivoPorMacrozona[idx] = factor;
                if (macrozona == Macrozona.NORTE) {
                    this.factorEnfenNoActivo = factor;
                }
            }
            case VIGILANCIA -> {
                factoresVigilanciaPorMacrozona[idx] = factor;
                if (macrozona == Macrozona.NORTE) {
                    this.factorEnfenVigilancia = factor;
                }
            }
            case ALERTA -> {
                factoresAlertaPorMacrozona[idx] = factor;
                if (macrozona == Macrozona.NORTE) {
                    this.factorEnfenAlerta = factor;
                }
            }
        }
    }

    public String getDepartamentosMacrozona(Macrozona macrozona) {
        if (macrozona == null) {
            return "";
        }
        return departamentosPorMacrozona[macrozona.ordinal()];
    }

    public void setDepartamentosMacrozona(Macrozona macrozona, String listaDepartamentosCsv) {
        if (macrozona != null && listaDepartamentosCsv != null && !listaDepartamentosCsv.isBlank()) {
            departamentosPorMacrozona[macrozona.ordinal()] = listaDepartamentosCsv.trim();
        }
    }

    // =========================================================================
    // PISOS ABSOLUTOS DE LLUVIA POR MACROZONA (Norte, Centro, Sur, Amazonía)
    // =========================================================================

    public void setPisosLluviaMacrozona(Macrozona macrozona,
                                        double min24hAlto,
                                        double min24hCritico,
                                        double min72hCritico) {
        if (macrozona == null) {
            return;
        }
        int idx = macrozona.ordinal();
        this.lluvia24hMinimaAltoPorMacrozona[idx] = Math.max(0.0, min24hAlto);
        this.lluvia24hMinimaCriticoPorMacrozona[idx] = Math.max(0.0, min24hCritico);
        this.lluvia72hMinimaCriticoPorMacrozona[idx] = Math.max(0.0, min72hCritico);
    }

    public double getLluvia24hMinimaAlto(Macrozona macrozona) {
        Macrozona m = (macrozona != null) ? macrozona : Macrozona.NORTE;
        return lluvia24hMinimaAltoPorMacrozona[m.ordinal()];
    }

    public void setLluvia24hMinimaAlto(Macrozona macrozona, double mm) {
        if (macrozona != null && mm >= 0.0) {
            lluvia24hMinimaAltoPorMacrozona[macrozona.ordinal()] = mm;
        }
    }

    public double getLluvia24hMinimaCritico(Macrozona macrozona) {
        Macrozona m = (macrozona != null) ? macrozona : Macrozona.NORTE;
        return lluvia24hMinimaCriticoPorMacrozona[m.ordinal()];
    }

    public void setLluvia24hMinimaCritico(Macrozona macrozona, double mm) {
        if (macrozona != null && mm >= 0.0) {
            lluvia24hMinimaCriticoPorMacrozona[macrozona.ordinal()] = mm;
        }
    }

    public double getLluvia72hMinimaCritico(Macrozona macrozona) {
        Macrozona m = (macrozona != null) ? macrozona : Macrozona.NORTE;
        return lluvia72hMinimaCriticoPorMacrozona[m.ordinal()];
    }

    public void setLluvia72hMinimaCritico(Macrozona macrozona, double mm) {
        if (macrozona != null && mm >= 0.0) {
            lluvia72hMinimaCriticoPorMacrozona[macrozona.ordinal()] = mm;
        }
    }

    public double obtenerLluvia24hMinimaAltoDepartamento(String nombreDepartamento) {
        return getLluvia24hMinimaAlto(obtenerMacrozonaDepartamento(nombreDepartamento));
    }

    public double obtenerLluvia24hMinimaCriticoDepartamento(String nombreDepartamento) {
        return getLluvia24hMinimaCritico(obtenerMacrozonaDepartamento(nombreDepartamento));
    }

    public double obtenerLluvia72hMinimaCriticoDepartamento(String nombreDepartamento) {
        return getLluvia72hMinimaCritico(obtenerMacrozonaDepartamento(nombreDepartamento));
    }

    /**
     * Aplica el piso absoluto de lluvia correspondiente a la macrozona indicada:
     * - Para alcanzar CRÍTICO se requiere {@code precip24Mm >= lluvia_24h_minima_critico.<macrozona>}
     *   y {@code precip72Mm >= lluvia_72h_minima_critico.<macrozona>}.
     * - Para alcanzar ALTO se requiere {@code precip24Mm >= lluvia_24h_minima_alto.<macrozona>}.
     * - Si el nivel calculado por R es ALTO o CRÍTICO pero no alcanza el piso de su macrozona,
     *   se limita al máximo nivel permitido (ALTO o MEDIO).
     */
    public NivelRiesgo aplicarPisoAbsolutoLluvia(NivelRiesgo nivelPorIndice,
                                                 double precip24Mm,
                                                 double precip72Mm,
                                                 Macrozona macrozona) {
        if (nivelPorIndice == null) {
            return NivelRiesgo.BAJO;
        }
        Macrozona m = (macrozona != null) ? macrozona : Macrozona.NORTE;
        double min24Alto = getLluvia24hMinimaAlto(m);
        double min24Critico = getLluvia24hMinimaCritico(m);
        double min72Critico = getLluvia72hMinimaCritico(m);

        if (nivelPorIndice == NivelRiesgo.CRITICO) {
            if (precip24Mm >= min24Critico && precip72Mm >= min72Critico) {
                return NivelRiesgo.CRITICO;
            }
            if (precip24Mm >= min24Alto) {
                return NivelRiesgo.ALTO;
            }
            return NivelRiesgo.MEDIO;
        }
        if (nivelPorIndice == NivelRiesgo.ALTO) {
            if (precip24Mm >= min24Alto) {
                return NivelRiesgo.ALTO;
            }
            return NivelRiesgo.MEDIO;
        }
        return nivelPorIndice;
    }

    public NivelRiesgo aplicarPisoAbsolutoLluviaDepartamento(NivelRiesgo nivelPorIndice,
                                                             double precip24Mm,
                                                             double precip72Mm,
                                                             String nombreDepartamento) {
        return aplicarPisoAbsolutoLluvia(
                nivelPorIndice, precip24Mm, precip72Mm, obtenerMacrozonaDepartamento(nombreDepartamento)
        );
    }

    // =========================================================================
    // AVISOS METEOROLÓGICOS OFICIALES DE SENAMHI (Vigentes y Vencidos)
    // =========================================================================

    /**
     * Registra o actualiza un aviso meteorológico oficial de SENAMHI (por departamento o por macrozona).
     */
    public void registrarAvisoSenamhi(AvisoSenamhi nuevoAviso) {
        if (nuevoAviso == null) {
            return;
        }
        String claveNueva = nuevoAviso.getClaveAmbitoUnica();
        for (int i = 0; i < avisosSenamhi.size(); i++) {
            if (avisosSenamhi.get(i).getClaveAmbitoUnica().equals(claveNueva)) {
                avisosSenamhi.set(i, nuevoAviso);
                return;
            }
        }
        avisosSenamhi.add(nuevoAviso);
    }

    public void registrarAvisoSenamhiPorDepartamento(String departamento,
                                                     String numeroAviso,
                                                     NivelRiesgo nivel,
                                                     LocalDate fechaInicio,
                                                     LocalDate fechaFin) {
        registrarAvisoSenamhi(AvisoSenamhi.porDepartamento(departamento, numeroAviso, nivel, fechaInicio, fechaFin));
    }

    public void registrarAvisoSenamhiPorMacrozona(Macrozona macrozona,
                                                  String numeroAviso,
                                                  NivelRiesgo nivel,
                                                  LocalDate fechaInicio,
                                                  LocalDate fechaFin) {
        registrarAvisoSenamhi(AvisoSenamhi.porMacrozona(macrozona, numeroAviso, nivel, fechaInicio, fechaFin));
    }

    public boolean eliminarAvisoSenamhiDepartamento(String departamento) {
        if (departamento == null) {
            return false;
        }
        String clave = "DEPARTAMENTO:" + normalizarNombre(departamento);
        return avisosSenamhi.removeIf(a -> a.getClaveAmbitoUnica().equals(clave));
    }

    public boolean eliminarAvisoSenamhiMacrozona(Macrozona macrozona) {
        if (macrozona == null) {
            return false;
        }
        String clave = "MACROZONA:" + macrozona.name();
        return avisosSenamhi.removeIf(a -> a.getClaveAmbitoUnica().equals(clave));
    }

    public void limpiarAvisosSenamhi() {
        avisosSenamhi.clear();
    }

    public ArrayList<AvisoSenamhi> getAvisosSenamhi() {
        return new ArrayList<>(avisosSenamhi);
    }

    /**
     * Busca el aviso oficial de SENAMHI VIGENTE en la {@code fechaEvaluada} para el departamento indicado
     * (considerando tanto avisos por departamento como avisos por su macrozona).
     * Si hay más de uno vigente, devuelve el de mayor nivel de riesgo (y ante empate, prioriza el departamental).
     * Un aviso vencido ({@code fechaFin < fechaEvaluada}) jamás es devuelto por este método.
     */
    public AvisoSenamhi obtenerAvisoSenamhiVigenteParaDepartamento(String nombreDepartamento, LocalDate fechaEvaluada) {
        if (nombreDepartamento == null || fechaEvaluada == null || avisosSenamhi.isEmpty()) {
            return null;
        }
        AvisoSenamhi mejor = null;
        for (AvisoSenamhi aviso : avisosSenamhi) {
            if (aviso.aplicaADepartamento(nombreDepartamento, this) && aviso.estaVigente(fechaEvaluada)) {
                if (mejor == null) {
                    mejor = aviso;
                } else {
                    int cmpNivel = Integer.compare(aviso.getNivel().getPrioridad(), mejor.getNivel().getPrioridad());
                    if (cmpNivel > 0) {
                        mejor = aviso;
                    } else if (cmpNivel == 0 && !aviso.esPorMacrozona() && mejor.esPorMacrozona()) {
                        mejor = aviso;
                    }
                }
            }
        }
        return mejor;
    }

    /**
     * Busca si existe un aviso oficial de SENAMHI VENCIDO ({@code fechaFin < fechaEvaluada})
     * para el departamento o su macrozona, con el fin de mostrarlo explícitamente como vencido
     * sin aplicarlo al cálculo del nivel de riesgo.
     */
    public AvisoSenamhi obtenerAvisoSenamhiVencidoParaDepartamento(String nombreDepartamento, LocalDate fechaEvaluada) {
        if (nombreDepartamento == null || fechaEvaluada == null || avisosSenamhi.isEmpty()) {
            return null;
        }
        AvisoSenamhi mejorVencido = null;
        for (AvisoSenamhi aviso : avisosSenamhi) {
            if (aviso.aplicaADepartamento(nombreDepartamento, this) && aviso.estaVencido(fechaEvaluada)) {
                if (mejorVencido == null
                        || aviso.getFechaFin().isAfter(mejorVencido.getFechaFin())
                        || (aviso.getFechaFin().equals(mejorVencido.getFechaFin())
                        && aviso.getNivel().getPrioridad() > mejorVencido.getNivel().getPrioridad())) {
                    mejorVencido = aviso;
                }
            }
        }
        return mejorVencido;
    }

    // =========================================================================
    // TOPES POR CATEGORÍA DE INTENSIDAD DE LLUVIA (SENAMHI sección 5.4)
    // =========================================================================

    /**
     * Obtiene el nivel máximo de riesgo permitido (tope) para una categoría de intensidad de lluvia.
     */
    public NivelRiesgo getTopeCategoria(CategoriaLluvia categoria) {
        if (categoria == null) {
            return NivelRiesgo.MEDIO;
        }
        return topesPorCategoriaLluvia[categoria.ordinal()];
    }

    /**
     * Configura el nivel máximo de riesgo permitido (tope) para una categoría de intensidad de lluvia.
     */
    public void setTopeCategoria(CategoriaLluvia categoria, NivelRiesgo topeMaximo) {
        if (categoria != null && topeMaximo != null) {
            topesPorCategoriaLluvia[categoria.ordinal()] = topeMaximo;
        }
    }

    /**
     * Determina el NivelRiesgo bruto a partir del puntaje final R en la escala [0, 100].
     */
    public NivelRiesgo clasificarIndice(double indiceR) {
        if (indiceR > umbralAltoMaximo) {
            return NivelRiesgo.CRITICO;
        } else if (indiceR > umbralMedioMaximo) {
            return NivelRiesgo.ALTO;
        } else if (indiceR > umbralBajoMaximo) {
            return NivelRiesgo.MEDIO;
        } else {
            return NivelRiesgo.BAJO;
        }
    }

    /**
     * Aplica el tope configurable según la categoría de intensidad de la lluvia de 24 horas:
     * - Por defecto: Ligera y Moderada limitan el nivel a MEDIO; Fuerte a ALTO;
     *   Muy fuerte y Extraordinaria permiten CRÍTICO.
     * - Si el nivel calculado por el índice R supera el tope de la categoría, se reduce al tope.
     */
    public NivelRiesgo aplicarTopePorCategoriaLluvia(NivelRiesgo nivelPorIndice, CategoriaLluvia categoria) {
        if (nivelPorIndice == null) {
            return NivelRiesgo.BAJO;
        }
        NivelRiesgo tope = getTopeCategoria(categoria);
        if (nivelPorIndice.getPrioridad() > tope.getPrioridad()) {
            return tope;
        }
        return nivelPorIndice;
    }

    private static String normalizarNombre(String texto) {
        if (texto == null) {
            return "";
        }
        String sinTildes = Normalizer.normalize(texto.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
        return sinTildes.toUpperCase();
    }

    /**
     * Verifica si un nivel de riesgo alcanza o supera el umbral mínimo configurado para emitir alerta.
     */
    public boolean debeGenerarAlerta(NivelRiesgo nivel) {
        if (nivel == null) {
            return false;
        }
        return nivel.getPrioridad() >= nivelMinimoAlerta.getPrioridad();
    }

    public double getPesoPrecipitacion24h() {
        return pesoPrecipitacion24h;
    }

    public void setPesoPrecipitacion24h(double pesoPrecipitacion24h) {
        this.pesoPrecipitacion24h = pesoPrecipitacion24h;
    }

    public double getPesoPrecipitacion72h() {
        return pesoPrecipitacion72h;
    }

    public void setPesoPrecipitacion72h(double pesoPrecipitacion72h) {
        this.pesoPrecipitacion72h = pesoPrecipitacion72h;
    }

    public double getPesoAnomaliaTermica() {
        return pesoAnomaliaTermica;
    }

    public void setPesoAnomaliaTermica(double pesoAnomaliaTermica) {
        this.pesoAnomaliaTermica = pesoAnomaliaTermica;
    }

    public double getUmbralBajoMaximo() {
        return umbralBajoMaximo;
    }

    public void setUmbralBajoMaximo(double umbralBajoMaximo) {
        this.umbralBajoMaximo = umbralBajoMaximo;
    }

    public double getUmbralMedioMaximo() {
        return umbralMedioMaximo;
    }

    public void setUmbralMedioMaximo(double umbralMedioMaximo) {
        this.umbralMedioMaximo = umbralMedioMaximo;
    }

    public double getUmbralAltoMaximo() {
        return umbralAltoMaximo;
    }

    public void setUmbralAltoMaximo(double umbralAltoMaximo) {
        this.umbralAltoMaximo = umbralAltoMaximo;
    }

    public double getFactorEnfenNoActivo() {
        return factorEnfenNoActivo;
    }

    public void setFactorEnfenNoActivo(double factorEnfenNoActivo) {
        this.factorEnfenNoActivo = factorEnfenNoActivo;
        this.factoresNoActivoPorMacrozona[Macrozona.NORTE.ordinal()] = factorEnfenNoActivo;
    }

    public double getFactorEnfenVigilancia() {
        return factorEnfenVigilancia;
    }

    public void setFactorEnfenVigilancia(double factorEnfenVigilancia) {
        this.factorEnfenVigilancia = factorEnfenVigilancia;
        this.factoresVigilanciaPorMacrozona[Macrozona.NORTE.ordinal()] = factorEnfenVigilancia;
    }

    public double getFactorEnfenAlerta() {
        return factorEnfenAlerta;
    }

    public void setFactorEnfenAlerta(double factorEnfenAlerta) {
        this.factorEnfenAlerta = factorEnfenAlerta;
        this.factoresAlertaPorMacrozona[Macrozona.NORTE.ordinal()] = factorEnfenAlerta;
    }

    public EstadoEnfen getEstadoEnfenActual() {
        return estadoEnfenActual;
    }

    public void setEstadoEnfenActual(EstadoEnfen estadoEnfenActual) {
        if (estadoEnfenActual != null) {
            this.estadoEnfenActual = estadoEnfenActual;
        }
    }

    public NivelRiesgo getNivelMinimoAlerta() {
        return nivelMinimoAlerta;
    }

    public void setNivelMinimoAlerta(NivelRiesgo nivelMinimoAlerta) {
        if (nivelMinimoAlerta != null) {
            this.nivelMinimoAlerta = nivelMinimoAlerta;
        }
    }

    public double getUmbralDiaLluvioso() {
        return umbralDiaLluvioso;
    }

    public void setUmbralDiaLluvioso(double umbralDiaLluvioso) {
        this.umbralDiaLluvioso = umbralDiaLluvioso;
    }

    public double getMinimoP90ZonaDesertica() {
        return minimoP90ZonaDesertica;
    }

    public void setMinimoP90ZonaDesertica(double minimoP90ZonaDesertica) {
        this.minimoP90ZonaDesertica = minimoP90ZonaDesertica;
    }

    public double getMinimoP95ZonaDesertica() {
        return minimoP95ZonaDesertica;
    }

    public void setMinimoP95ZonaDesertica(double minimoP95ZonaDesertica) {
        this.minimoP95ZonaDesertica = minimoP95ZonaDesertica;
    }

    public String getNumeroComunicadoEnfen() {
        return numeroComunicadoEnfen;
    }

    public void setNumeroComunicadoEnfen(String numeroComunicadoEnfen) {
        if (numeroComunicadoEnfen != null && !numeroComunicadoEnfen.trim().isEmpty()) {
            this.numeroComunicadoEnfen = numeroComunicadoEnfen.trim();
        }
    }

    public String getFechaComunicadoEnfen() {
        return fechaComunicadoEnfen;
    }

    public void setFechaComunicadoEnfen(String fechaComunicadoEnfen) {
        if (fechaComunicadoEnfen != null && !fechaComunicadoEnfen.trim().isEmpty()) {
            this.fechaComunicadoEnfen = fechaComunicadoEnfen.trim();
        }
    }

    public String getUltimaActualizacionReales() {
        return ultimaActualizacionReales;
    }

    public void setUltimaActualizacionReales(String ultimaActualizacionReales) {
        if (ultimaActualizacionReales != null && !ultimaActualizacionReales.trim().isEmpty()) {
            this.ultimaActualizacionReales = ultimaActualizacionReales.trim();
        }
    }

    @Override
    public String toString() {
        return String.format(
                "Pesos[P24=%.2f, P72=%.2f, AnomT=%.2f] | Estado ENFEN=%s (Factor Norte=%.2f, Centro=%.2f, Sur=%.2f, Amazonía=%.2f) "
                        + "| Topes[Ligera=%s, Moderada=%s, Fuerte=%s, MuyFuerte=%s, Extraordinaria=%s] | Avisos SENAMHI=%d | Nivel Mín. Alerta=%s",
                pesoPrecipitacion24h, pesoPrecipitacion72h, pesoAnomaliaTermica,
                estadoEnfenActual.getEtiqueta(),
                obtenerFactorMacrozona(Macrozona.NORTE, estadoEnfenActual),
                obtenerFactorMacrozona(Macrozona.CENTRO, estadoEnfenActual),
                obtenerFactorMacrozona(Macrozona.SUR, estadoEnfenActual),
                obtenerFactorMacrozona(Macrozona.AMAZONIA, estadoEnfenActual),
                getTopeCategoria(CategoriaLluvia.LIGERA).getEtiqueta(),
                getTopeCategoria(CategoriaLluvia.MODERADA).getEtiqueta(),
                getTopeCategoria(CategoriaLluvia.FUERTE).getEtiqueta(),
                getTopeCategoria(CategoriaLluvia.MUY_FUERTE).getEtiqueta(),
                getTopeCategoria(CategoriaLluvia.EXTRAORDINARIA).getEtiqueta(),
                avisosSenamhi.size(),
                nivelMinimoAlerta.getEtiqueta()
        );
    }
}
