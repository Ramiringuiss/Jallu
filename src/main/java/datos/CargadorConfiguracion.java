package datos;

import modelo.AvisoSenamhi;
import modelo.CategoriaLluvia;
import modelo.ConfiguracionRiesgo;
import modelo.EstadoEnfen;
import modelo.Macrozona;
import modelo.NivelRiesgo;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Properties;

/**
 * Lee y guarda los parámetros configurables del Índice de Riesgo, estado y comunicado ENFEN,
 * factores ENFEN diferenciados por macrozona (NORTE, CENTRO, SUR y AMAZONÍA),
 * pisos absolutos provisionales de lluvia por macrozona,
 * topes configurables por categoría de intensidad de lluvia (SENAMHI sección 5.4:
 * Ligera, Moderada, Fuerte, Muy fuerte, Extraordinaria),
 * avisos meteorológicos oficiales de SENAMHI (por departamento o por macrozona),
 * umbral de día lluvioso y mínimos de zonas desérticas desde un archivo {@code .properties} externo.
 */
public class CargadorConfiguracion {

    public static final String RUTA_CONFIG_DEFECTO = "datos/configuracion_riesgo.properties";

    /**
     * Carga la configuración desde el archivo indicado. Si no existe, lo crea con los valores por defecto.
     */
    public ConfiguracionRiesgo cargar(String rutaArchivo) {
        ConfiguracionRiesgo config = new ConfiguracionRiesgo();
        Path path = Path.of(rutaArchivo);

        if (!Files.exists(path)) {
            guardar(rutaArchivo, config);
            return config;
        }

        Properties props = new Properties();
        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            props.load(reader);

            config.setPesoPrecipitacion24h(leerDouble(props, "peso.precipitacion.24h", config.getPesoPrecipitacion24h()));
            config.setPesoPrecipitacion72h(leerDouble(props, "peso.precipitacion.72h", config.getPesoPrecipitacion72h()));
            config.setPesoAnomaliaTermica(leerDouble(props, "peso.anomalia.termica", config.getPesoAnomaliaTermica()));

            config.setUmbralBajoMaximo(leerDouble(props, "umbral.bajo.maximo", config.getUmbralBajoMaximo()));
            config.setUmbralMedioMaximo(leerDouble(props, "umbral.medio.maximo", config.getUmbralMedioMaximo()));
            config.setUmbralAltoMaximo(leerDouble(props, "umbral.alto.maximo", config.getUmbralAltoMaximo()));

            config.setFactorEnfenNoActivo(leerDouble(props, "factor.enfen.no_activo", config.getFactorEnfenNoActivo()));
            config.setFactorEnfenVigilancia(leerDouble(props, "factor.enfen.vigilancia", config.getFactorEnfenVigilancia()));
            config.setFactorEnfenAlerta(leerDouble(props, "factor.enfen.alerta", config.getFactorEnfenAlerta()));

            // Listas de departamentos, factores ENFEN y pisos absolutos de lluvia por macrozona
            for (Macrozona m : Macrozona.values()) {
                String claveMacro = m.getClavePropiedad();
                String deptosProp = props.getProperty("macrozona." + claveMacro + ".departamentos");
                if (deptosProp != null && !deptosProp.trim().isEmpty()) {
                    config.setDepartamentosMacrozona(m, deptosProp.trim());
                }

                double defNoActivo = config.obtenerFactorMacrozona(m, EstadoEnfen.NO_ACTIVO);
                double defVigilancia = (m == Macrozona.NORTE)
                        ? config.getFactorEnfenVigilancia()
                        : config.obtenerFactorMacrozona(m, EstadoEnfen.VIGILANCIA);
                double defAlerta = (m == Macrozona.NORTE)
                        ? config.getFactorEnfenAlerta()
                        : config.obtenerFactorMacrozona(m, EstadoEnfen.ALERTA);

                config.setFactorMacrozona(m, EstadoEnfen.NO_ACTIVO,
                        leerDouble(props, "factor.enfen." + claveMacro + ".no_activo", defNoActivo));
                config.setFactorMacrozona(m, EstadoEnfen.VIGILANCIA,
                        leerDouble(props, "factor.enfen." + claveMacro + ".vigilancia", defVigilancia));
                config.setFactorMacrozona(m, EstadoEnfen.ALERTA,
                        leerDouble(props, "factor.enfen." + claveMacro + ".alerta", defAlerta));

                // Pisos absolutos de lluvia por macrozona (con soporte de claves equivalentes)
                double piso24Alto = leerDouble(
                        props,
                        "lluvia_24h_minima_alto." + claveMacro,
                        leerDouble(props, "piso.lluvia.24h.alto." + claveMacro, config.getLluvia24hMinimaAlto(m))
                );
                double piso24Critico = leerDouble(
                        props,
                        "lluvia_24h_minima_critico." + claveMacro,
                        leerDouble(props, "piso.lluvia.24h.critico." + claveMacro, config.getLluvia24hMinimaCritico(m))
                );
                double piso72Critico = leerDouble(
                        props,
                        "lluvia_72h_minima_critico." + claveMacro,
                        leerDouble(props, "piso.lluvia.72h.critico." + claveMacro, config.getLluvia72hMinimaCritico(m))
                );
                config.setPisosLluviaMacrozona(m, piso24Alto, piso24Critico, piso72Critico);
            }

            // Topes configurables por categoría de lluvia (SENAMHI sección 5.4)
            config.setTopeCategoria(CategoriaLluvia.LIGERA,
                    leerNivelRiesgo(props, "tope.categoria.ligera", config.getTopeCategoria(CategoriaLluvia.LIGERA)));
            config.setTopeCategoria(CategoriaLluvia.MODERADA,
                    leerNivelRiesgo(props, "tope.categoria.moderada", config.getTopeCategoria(CategoriaLluvia.MODERADA)));
            config.setTopeCategoria(CategoriaLluvia.FUERTE,
                    leerNivelRiesgo(props, "tope.categoria.fuerte", config.getTopeCategoria(CategoriaLluvia.FUERTE)));
            config.setTopeCategoria(CategoriaLluvia.MUY_FUERTE,
                    leerNivelRiesgo(props, "tope.categoria.muy_fuerte", config.getTopeCategoria(CategoriaLluvia.MUY_FUERTE)));
            config.setTopeCategoria(CategoriaLluvia.EXTRAORDINARIA,
                    leerNivelRiesgo(props, "tope.categoria.extraordinaria", config.getTopeCategoria(CategoriaLluvia.EXTRAORDINARIA)));

            // Avisos meteorológicos oficiales de SENAMHI guardados en la configuración
            cargarAvisosSenamhiDesdeProperties(props, config);

            String estadoStr = props.getProperty("estado.enfen.actual", config.getEstadoEnfenActual().name());
            config.setEstadoEnfenActual(EstadoEnfen.desdeTexto(estadoStr));

            String nivelMinStr = props.getProperty(
                    "nivel_minimo_alerta",
                    props.getProperty("nivel.minimo.alerta", config.getNivelMinimoAlerta().name())
            );
            config.setNivelMinimoAlerta(NivelRiesgo.desdeTexto(nivelMinStr));

            // Parámetros de calibración para días lluviosos y zonas desérticas
            double umbralLluvioso = leerDouble(
                    props,
                    "umbral_dia_lluvioso",
                    leerDouble(props, "umbral.dia.lluvioso", config.getUmbralDiaLluvioso())
            );
            config.setUmbralDiaLluvioso(umbralLluvioso);

            config.setMinimoP90ZonaDesertica(
                    leerDouble(props, "minimo.p90.zona.desertica", config.getMinimoP90ZonaDesertica())
            );
            config.setMinimoP95ZonaDesertica(
                    leerDouble(props, "minimo.p95.zona.desertica", config.getMinimoP95ZonaDesertica())
            );

            String comunicado = props.getProperty("enfen.comunicado.numero", config.getNumeroComunicadoEnfen());
            config.setNumeroComunicadoEnfen(comunicado);

            String fechaCom = props.getProperty("enfen.comunicado.fecha", config.getFechaComunicadoEnfen());
            config.setFechaComunicadoEnfen(fechaCom);

            String ultActualizacion = props.getProperty("datos.reales.ultima_actualizacion", config.getUltimaActualizacionReales());
            config.setUltimaActualizacionReales(ultActualizacion);

        } catch (IOException e) {
            throw new RuntimeException("Error al leer el archivo de configuración: " + rutaArchivo, e);
        }

        return config;
    }

    private void cargarAvisosSenamhiDesdeProperties(Properties props, ConfiguracionRiesgo config) {
        config.limpiarAvisosSenamhi();
        int cantidad = (int) Math.round(leerDouble(props, "aviso.senamhi.cantidad", 0.0));
        for (int i = 1; i <= cantidad; i++) {
            String prefijo = "aviso.senamhi." + i + ".";
            String tipo = props.getProperty(prefijo + "tipo", "DEPARTAMENTO").trim();
            String ambito = props.getProperty(prefijo + "ambito", "").trim();
            String numero = props.getProperty(prefijo + "numero", "").trim();
            String nivelStr = props.getProperty(prefijo + "nivel", "AMARILLO").trim();
            String inicioStr = props.getProperty(prefijo + "fecha_inicio", "").trim();
            String finStr = props.getProperty(prefijo + "fecha_fin", "").trim();

            AvisoSenamhi aviso = construirAvisoDesdeCampos(tipo, ambito, numero, nivelStr, inicioStr, finStr);
            if (aviso != null) {
                config.registrarAvisoSenamhi(aviso);
            }
        }

        // Soporte adicional para claves simples directas (aviso.senamhi.numero, aviso.senamhi.ambito, etc.)
        if (cantidad == 0) {
            String ambitoDirecto = props.getProperty("aviso.senamhi.ambito", "").trim();
            String numeroDirecto = props.getProperty("aviso.senamhi.numero", "").trim();
            if (!ambitoDirecto.isEmpty() && !numeroDirecto.isEmpty()) {
                String tipoDirecto = props.getProperty("aviso.senamhi.tipo", "DEPARTAMENTO").trim();
                String nivelDirecto = props.getProperty("aviso.senamhi.nivel", "AMARILLO").trim();
                String inicioDirecto = props.getProperty("aviso.senamhi.fecha_inicio", "").trim();
                String finDirecto = props.getProperty("aviso.senamhi.fecha_fin", "").trim();
                AvisoSenamhi aviso = construirAvisoDesdeCampos(
                        tipoDirecto, ambitoDirecto, numeroDirecto, nivelDirecto, inicioDirecto, finDirecto
                );
                if (aviso != null) {
                    config.registrarAvisoSenamhi(aviso);
                }
            }
        }
    }

    private AvisoSenamhi construirAvisoDesdeCampos(String tipo,
                                                   String ambito,
                                                   String numero,
                                                   String nivelStr,
                                                   String inicioStr,
                                                   String finStr) {
        if (ambito == null || ambito.isEmpty() || numero == null || numero.isEmpty()) {
            return null;
        }
        try {
            NivelRiesgo nivel = NivelRiesgo.desdeTexto(nivelStr);
            LocalDate inicio = LocalDate.parse(inicioStr);
            LocalDate fin = LocalDate.parse(finStr);
            if ("MACROZONA".equalsIgnoreCase(tipo)) {
                return AvisoSenamhi.porMacrozona(Macrozona.desdeTexto(ambito), numero, nivel, inicio, fin);
            }
            return new AvisoSenamhi(ambito, numero, nivel, inicio, fin);
        } catch (Exception ignored) {
            return null;
        }
    }

    /**
     * Guarda la configuración actual en el archivo .properties indicado.
     */
    public void guardar(String rutaArchivo, ConfiguracionRiesgo config) {
        try {
            Path path = Path.of(rutaArchivo);
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }

            try (BufferedWriter writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                writer.write("# =============================================================================\n");
                writer.write("# CONFIGURACIÓN EXTERNA DEL ÍNDICE DE RIESGO - SISTEMA DE ALERTA EL NIÑO (PERÚ)\n");
                writer.write("# AVISO IMPORTANTE: Los umbrales del índice de riesgo, los factores ENFEN por\n");
                writer.write("# macrozona, los pisos absolutos de lluvia por macrozona, los topes por categoría\n");
                writer.write("# de lluvia (metodología SENAMHI Cajamarca, cuenca del río Chicama, sección 5.4)\n");
                writer.write("# y los avisos oficiales de SENAMHI se persisten en este archivo.\n");
                writer.write("# =============================================================================\n\n");

                writer.write("# Pesos de las tres variables normalizadas (deben sumar 1.00)\n");
                writer.write(String.format(Locale.US, "peso.precipitacion.24h=%.2f%n", config.getPesoPrecipitacion24h()));
                writer.write(String.format(Locale.US, "peso.precipitacion.72h=%.2f%n", config.getPesoPrecipitacion72h()));
                writer.write(String.format(Locale.US, "peso.anomalia.termica=%.2f%n%n", config.getPesoAnomaliaTermica()));

                writer.write("# Umbrales máximos para cada nivel de riesgo en escala [0 - 100]\n");
                writer.write("# 0-25 = BAJO | 26-50 = MEDIO | 51-75 = ALTO | 76-100 = CRITICO\n");
                writer.write(String.format(Locale.US, "umbral.bajo.maximo=%.1f%n", config.getUmbralBajoMaximo()));
                writer.write(String.format(Locale.US, "umbral.medio.maximo=%.1f%n", config.getUmbralMedioMaximo()));
                writer.write(String.format(Locale.US, "umbral.alto.maximo=%.1f%n%n", config.getUmbralAltoMaximo()));

                writer.write("# Macrozonas iniciales editables (departamentos separados por coma)\n");
                for (Macrozona m : Macrozona.values()) {
                    writer.write(String.format(
                            "macrozona.%s.departamentos=%s%n",
                            m.getClavePropiedad(),
                            config.getDepartamentosMacrozona(m)
                    ));
                }
                writer.write("\n");

                writer.write("# Factores multiplicadores del estado oficial del ENFEN por macrozona\n");
                writer.write("# El factor del estado ENFEN actual se aplica a NORTE; las demás macrozonas quedan en 1.00 por defecto\n");
                writer.write(String.format(Locale.US, "factor.enfen.no_activo=%.2f%n",
                        config.obtenerFactorMacrozona(Macrozona.NORTE, EstadoEnfen.NO_ACTIVO)));
                writer.write(String.format(Locale.US, "factor.enfen.vigilancia=%.2f%n",
                        config.obtenerFactorMacrozona(Macrozona.NORTE, EstadoEnfen.VIGILANCIA)));
                writer.write(String.format(Locale.US, "factor.enfen.alerta=%.2f%n",
                        config.obtenerFactorMacrozona(Macrozona.NORTE, EstadoEnfen.ALERTA)));

                for (Macrozona m : Macrozona.values()) {
                    String claveMacro = m.getClavePropiedad();
                    writer.write(String.format(Locale.US, "factor.enfen.%s.no_activo=%.2f%n",
                            claveMacro, config.obtenerFactorMacrozona(m, EstadoEnfen.NO_ACTIVO)));
                    writer.write(String.format(Locale.US, "factor.enfen.%s.vigilancia=%.2f%n",
                            claveMacro, config.obtenerFactorMacrozona(m, EstadoEnfen.VIGILANCIA)));
                    writer.write(String.format(Locale.US, "factor.enfen.%s.alerta=%.2f%n",
                            claveMacro, config.obtenerFactorMacrozona(m, EstadoEnfen.ALERTA)));
                }
                writer.write("\n");

                writer.write("# Pisos absolutos de lluvia por macrozona (mm) — VALORES INICIALES PROVISIONALES\n");
                writer.write("# NOTA TÉCNICA: Estos valores iniciales son provisionales y deben tomarse de las tablas\n");
                writer.write("# de umbrales del documento técnico de SENAMHI (\"Determinación de umbrales de temperatura\n");
                writer.write("# y precipitación de la cuenca del río Chicama\" y estudios regionales de SENAMHI).\n");
                for (Macrozona m : Macrozona.values()) {
                    String claveMacro = m.getClavePropiedad();
                    writer.write(String.format(Locale.US, "lluvia_24h_minima_alto.%s=%.1f%n",
                            claveMacro, config.getLluvia24hMinimaAlto(m)));
                    writer.write(String.format(Locale.US, "lluvia_24h_minima_critico.%s=%.1f%n",
                            claveMacro, config.getLluvia24hMinimaCritico(m)));
                    writer.write(String.format(Locale.US, "lluvia_72h_minima_critico.%s=%.1f%n",
                            claveMacro, config.getLluvia72hMinimaCritico(m)));
                }
                writer.write("\n");

                writer.write("# Tope de nivel de riesgo por categoría de lluvia de 24 h (SENAMHI sección 5.4)\n");
                writer.write("# Categorías: Ligera (hasta P50), Moderada (P50 a P90), Fuerte (P90 a P95),\n");
                writer.write("#             Muy fuerte (P95 a P99), Extraordinaria (desde P99)\n");
                writer.write("tope.categoria.ligera=" + config.getTopeCategoria(CategoriaLluvia.LIGERA).name() + "\n");
                writer.write("tope.categoria.moderada=" + config.getTopeCategoria(CategoriaLluvia.MODERADA).name() + "\n");
                writer.write("tope.categoria.fuerte=" + config.getTopeCategoria(CategoriaLluvia.FUERTE).name() + "\n");
                writer.write("tope.categoria.muy_fuerte=" + config.getTopeCategoria(CategoriaLluvia.MUY_FUERTE).name() + "\n");
                writer.write("tope.categoria.extraordinaria=" + config.getTopeCategoria(CategoriaLluvia.EXTRAORDINARIA).name() + "\n\n");

                writer.write("# Avisos meteorológicos oficiales vigentes/registrados de SENAMHI\n");
                writer.write("# Niveles: Verde (BAJO), Amarillo (MEDIO), Naranja (ALTO), Rojo (CRITICO)\n");
                ArrayList<AvisoSenamhi> avisos = config.getAvisosSenamhi();
                writer.write("aviso.senamhi.cantidad=" + avisos.size() + "\n");
                for (int i = 0; i < avisos.size(); i++) {
                    AvisoSenamhi a = avisos.get(i);
                    String prefijo = "aviso.senamhi." + (i + 1) + ".";
                    writer.write(prefijo + "tipo=" + a.getTipoAlcance().name() + "\n");
                    writer.write(prefijo + "ambito=" + (a.esPorMacrozona() ? a.getMacrozona().name() : a.getDepartamento()) + "\n");
                    writer.write(prefijo + "numero=" + a.getNumeroAviso() + "\n");
                    writer.write(prefijo + "nivel=" + a.getColorSenamhi().toUpperCase() + "\n");
                    writer.write(prefijo + "fecha_inicio=" + a.getFechaInicio() + "\n");
                    writer.write(prefijo + "fecha_fin=" + a.getFechaFin() + "\n");
                }
                writer.write("\n");

                writer.write("# Estado actual del ENFEN (NO_ACTIVO, VIGILANCIA o ALERTA) y datos del comunicado\n");
                writer.write("estado.enfen.actual=" + config.getEstadoEnfenActual().name() + "\n");
                writer.write("enfen.comunicado.numero=" + config.getNumeroComunicadoEnfen() + "\n");
                writer.write("enfen.comunicado.fecha=" + config.getFechaComunicadoEnfen() + "\n\n");

                writer.write("# Nivel mínimo para generar alerta activa en la ColaPrioridad (MEDIO, ALTO o CRITICO)\n");
                writer.write("nivel_minimo_alerta=" + config.getNivelMinimoAlerta().name() + "\n\n");

                writer.write("# Calibración de días lluviosos y zonas desérticas\n");
                writer.write("# (SENAMHI usa 0.1 mm en estaciones; por defecto 1.0 mm para reanálisis en grilla ERA5)\n");
                writer.write(String.format(Locale.US, "umbral_dia_lluvioso=%.1f%n", config.getUmbralDiaLluvioso()));
                writer.write(String.format(Locale.US, "minimo.p90.zona.desertica=%.1f%n", config.getMinimoP90ZonaDesertica()));
                writer.write(String.format(Locale.US, "minimo.p95.zona.desertica=%.1f%n%n", config.getMinimoP95ZonaDesertica()));

                writer.write("# Fecha y hora de la última actualización de datos reales desde Open-Meteo\n");
                writer.write("datos.reales.ultima_actualizacion=" + config.getUltimaActualizacionReales() + "\n");
            }
        } catch (IOException e) {
            throw new RuntimeException("Error al guardar el archivo de configuración: " + rutaArchivo, e);
        }
    }

    private double leerDouble(Properties props, String clave, double valorPorDefecto) {
        String val = props.getProperty(clave);
        if (val == null || val.trim().isEmpty()) {
            return valorPorDefecto;
        }
        try {
            return Double.parseDouble(val.trim());
        } catch (NumberFormatException e) {
            return valorPorDefecto;
        }
    }

    private NivelRiesgo leerNivelRiesgo(Properties props, String clave, NivelRiesgo valorPorDefecto) {
        String val = props.getProperty(clave);
        if (val == null || val.trim().isEmpty()) {
            return valorPorDefecto;
        }
        return NivelRiesgo.desdeTexto(val.trim());
    }
}
