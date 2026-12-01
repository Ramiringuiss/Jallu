package vista;

import datos.LectorGeoJson;
import logica.SistemaAlertaNino;
import modelo.Alerta;
import modelo.DepartamentoMapa;
import modelo.FuenteDatos;
import modelo.Macrozona;
import modelo.NivelRiesgo;

import javax.swing.JPanel;
import javax.swing.ToolTipManager;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Stroke;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseMotionAdapter;
import java.awt.geom.AffineTransform;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.function.Consumer;

/**
 * Panel gráfico que dibuja el mapa departamental del Perú usando exclusivamente
 * {@link Path2D} y {@link Graphics2D} a partir del archivo GeoJSON oficial simplificado
 * (/datos/peru_departamental_simple.geojson), sin requerir conexión a internet ni tiles externos.
 *
 * Características de usabilidad:
 * - Tres modos de visualización ("Ver en el mapa"):
 *   1) Nivel de Riesgo (colores discretos con explicación clara en una línea por nivel).
 *   2) Lluvia en 24 h (mm) con escala de color continua y leyenda graduada en milímetros.
 *   3) Temperatura máxima (°C) con escala de color continua y leyenda graduada en grados Celsius.
 * - Filtro por Región / Macrozona (Todas, Norte, Centro, Sur, Amazonía) que atenúa los
 *   departamentos fuera de la región seleccionada para facilitar el enfoque visual.
 * - Recuadro aparte interactivo para la Provincia Constitucional del Callao (responde a clic
 *   y muestra tooltip al pasar el mouse) conectado con línea guía a su ubicación costera.
 * - Etiquetas de departamentos con desplazamientos y líneas guía hacia afuera más ajuste
 *   antisolapamiento para evitar que se pisen (CAJAMARCA/LAMBAYEQUE, APURÍMAC/AYACUCHO,
 *   LIMA/CALLAO, HUANCAVELICA/JUNÍN/PASCO, etc.).
 * - Borde grueso resaltado para el departamento seleccionado dibujado antes de las etiquetas
 *   para no tapar nunca el nombre del departamento.
 */
public class PanelMapaPeru extends JPanel {

    /**
     * Modos de visualización disponibles en el desplegable "Ver en el mapa".
     */
    public enum ModoMapa {
        RIESGO("Riesgo"),
        LLUVIA_24H("Lluvia en 24 h (mm)"),
        TEMPERATURA_MAX("Temperatura máxima (°C)");

        private final String etiqueta;

        ModoMapa(String etiqueta) {
            this.etiqueta = etiqueta;
        }

        public String getEtiqueta() {
            return etiqueta;
        }

        @Override
        public String toString() {
            return etiqueta;
        }
    }

    // Colores oficiales por nivel de riesgo
    public static final Color COLOR_BAJO = new Color(76, 175, 80);       // Verde
    public static final Color COLOR_MEDIO = new Color(255, 213, 79);     // Amarillo
    public static final Color COLOR_ALTO = new Color(255, 152, 0);       // Naranja
    public static final Color COLOR_CRITICO = new Color(229, 57, 53);    // Rojo
    public static final Color COLOR_SIN_DATOS = new Color(189, 189, 189);

    // Rangos de referencia para las escalas continuas de lluvia (mm) y temperatura máxima (°C)
    private static final double MIN_LLUVIA_ESCALA = 0.0;
    private static final double MAX_LLUVIA_ESCALA = 90.0;
    private static final double MIN_TEMP_ESCALA = 10.0;
    private static final double MAX_TEMP_ESCALA = 38.0;

    private final SistemaAlertaNino sistema;
    private final ArrayList<DepartamentoMapa> departamentosGeoJson;
    private final ArrayList<Shape> formasEnPantalla;
    private final Rectangle2D limitesGlobalesLonLat;

    private ModoMapa modoMapaActual = ModoMapa.RIESGO;
    private Macrozona filtroMacrozona = null; // null = Todas las regiones

    private String departamentoHover;
    private String departamentoSeleccionado;
    private final Consumer<String> listenerSeleccionDepartamento;

    // Recuadro interactivo aparte para Callao en la esquina/lateral del mapa
    private Rectangle2D recuadroCallaoPantalla;

    public PanelMapaPeru(SistemaAlertaNino sistema, Consumer<String> listenerSeleccionDepartamento) {
        this.sistema = sistema;
        this.listenerSeleccionDepartamento = listenerSeleccionDepartamento;
        this.departamentosGeoJson = new LectorGeoJson().leerDepartamentosGeoJson(LectorGeoJson.RUTA_GEOJSON_PERU);
        this.formasEnPantalla = new ArrayList<>();
        this.limitesGlobalesLonLat = calcularLimitesGlobales(this.departamentosGeoJson);

        setBackground(new Color(232, 244, 248)); // Color océano suave
        setPreferredSize(new Dimension(650, 700));

        // Activar tooltips inmediatos al mover el cursor sobre los departamentos o el recuadro de Callao
        ToolTipManager.sharedInstance().registerComponent(this);
        ToolTipManager.sharedInstance().setInitialDelay(80);
        ToolTipManager.sharedInstance().setDismissDelay(15000);

        configurarEventosMouse();
    }

    /**
     * Calcula el rectángulo envolvente (bounding box) en grados lon/lat de los 25 departamentos.
     */
    private Rectangle2D calcularLimitesGlobales(ArrayList<DepartamentoMapa> lista) {
        double minLon = Double.POSITIVE_INFINITY;
        double maxLon = Double.NEGATIVE_INFINITY;
        double minLat = Double.POSITIVE_INFINITY;
        double maxLat = Double.NEGATIVE_INFINITY;

        for (DepartamentoMapa dep : lista) {
            Rectangle2D r = dep.getRutaLonLat().getBounds2D();
            if (r.getMinX() < minLon) minLon = r.getMinX();
            if (r.getMaxX() > maxLon) maxLon = r.getMaxX();
            if (r.getMinY() < minLat) minLat = r.getMinY();
            if (r.getMaxY() > maxLat) maxLat = r.getMaxY();
        }
        if (minLon == Double.POSITIVE_INFINITY) {
            return new Rectangle2D.Double(-81.5, -18.5, 13.0, 18.5);
        }
        return new Rectangle2D.Double(minLon, minLat, maxLon - minLon, maxLat - minLat);
    }

    private void configurarEventosMouse() {
        addMouseMotionListener(new MouseMotionAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                String detectado = detectarDepartamentoEnPunto(e.getPoint());
                if ((detectado == null && departamentoHover != null)
                        || (detectado != null && !detectado.equals(departamentoHover))) {
                    departamentoHover = detectado;
                    repaint();
                }
            }
        });

        addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                String detectado = detectarDepartamentoEnPunto(e.getPoint());
                if (detectado != null) {
                    departamentoSeleccionado = detectado;
                    repaint();
                    if (listenerSeleccionDepartamento != null) {
                        listenerSeleccionDepartamento.accept(detectado);
                    }
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                if (departamentoHover != null) {
                    departamentoHover = null;
                    repaint();
                }
            }
        });
    }

    /**
     * Identifica qué departamento contiene el punto (x, y) del mouse.
     * Verifica primero el recuadro aparte de Callao y luego los polígonos en pantalla
     * priorizando polígonos de menor área.
     */
    private String detectarDepartamentoEnPunto(Point2D punto) {
        if (punto == null) {
            return null;
        }
        if (recuadroCallaoPantalla != null && recuadroCallaoPantalla.contains(punto)) {
            return "CALLAO";
        }
        if (formasEnPantalla.size() != departamentosGeoJson.size()) {
            return null;
        }
        String candidato = null;
        double menorArea = Double.POSITIVE_INFINITY;
        for (int i = 0; i < formasEnPantalla.size(); i++) {
            Shape s = formasEnPantalla.get(i);
            if (s != null && s.contains(punto)) {
                Rectangle2D b = s.getBounds2D();
                double area = b.getWidth() * b.getHeight();
                if (area < menorArea) {
                    menorArea = area;
                    candidato = departamentosGeoJson.get(i).getNombreGeoJson();
                }
            }
        }
        return candidato;
    }

    /**
     * Construye el texto claro en español del Tooltip al pasar el mouse sobre cualquier
     * departamento o sobre el recuadro aparte de Callao.
     */
    @Override
    public String getToolTipText(MouseEvent event) {
        String nombreGeo = detectarDepartamentoEnPunto(event.getPoint());
        if (nombreGeo == null) {
            return null;
        }
        Alerta eval = sistema.obtenerEvaluacionActualDepartamento(nombreGeo);
        if (eval == null) {
            return "<html><b>" + nombreGeo + "</b><br>Sin datos para la fecha seleccionada</html>";
        }
        Macrozona macro = sistema.getConfiguracionRiesgo().obtenerMacrozonaDepartamento(eval.getDepartamento());
        String estadoAlerta = (sistema.obtenerAlertaActivaDepartamento(nombreGeo) != null)
                ? "Alerta activa (pendiente de atención)"
                : "Sin alerta activa (condición normal)";
        String avisoFuente = (sistema.getFuenteDatosActual() == FuenteDatos.REALES)
                ? "Datos reales: Open-Meteo.com (CC BY 4.0)"
                : "DATOS DE EJEMPLO, no reales";
        String iconoNivel = obtenerIconoTextoNivel(eval.getNivelRiesgo());
        return String.format(
                "<html><div style='padding:5px;font-family:SansSerif;'>"
                        + "<b style='font-size:11pt;'>%s</b> (%s · Macrozona %s)<br>"
                        + "<b>Nivel de riesgo:</b> %s <b>%s</b> (Índice: %.1f de 100)<br>"
                        + "<b>Lluvia estimada en 24 h:</b> %.1f mm (Acumulado 3 días: %.1f mm)<br>"
                        + "<b>Temperatura máxima:</b> %.1f °C<br>"
                        + "<b>Estado:</b> %s<br>"
                        + "<i><small>%s — Clic para ver recomendaciones y detalle</small></i>"
                        + "</div></html>",
                eval.getDepartamento(), eval.getRegionNatural(), macro.getEtiqueta(),
                iconoNivel, eval.getNivelRiesgo().getEtiqueta(), eval.getIndiceRiesgo(),
                eval.getPrecip24Mm(), eval.getPrecip72Mm(),
                eval.getTmaxC(),
                estadoAlerta, avisoFuente
        );
    }

    public static String obtenerIconoTextoNivel(NivelRiesgo nivel) {
        if (nivel == null) {
            return "⚪";
        }
        return switch (nivel) {
            case BAJO -> "🟢";
            case MEDIO -> "🟡";
            case ALTO -> "🟠";
            case CRITICO -> "🔴";
        };
    }

    /**
     * Crea la transformación afín que proyecta grados (lon, lat) a píxeles (x, y) con una
     * única escala uniforme {@code s = min(escalaX, escalaY)} para no deformar ni estirar el Perú.
     */
    private AffineTransform calcularTransformacionUniforme(int anchoPanel, int altoPanel) {
        double margenIzquierdo = 55.0;
        double margenDerecho = 45.0;
        double margenSuperior = 48.0;
        double margenInferior = 35.0;

        double anchoUtil = Math.max(120.0, anchoPanel - margenIzquierdo - margenDerecho);
        double altoUtil = Math.max(120.0, altoPanel - margenSuperior - margenInferior);

        double lonSpan = limitesGlobalesLonLat.getWidth();
        double latSpan = limitesGlobalesLonLat.getHeight();

        double escala = Math.min(anchoUtil / lonSpan, altoUtil / latSpan);

        double anchoMapaPx = lonSpan * escala;
        double altoMapaPx = latSpan * escala;

        double offsetX = margenIzquierdo + (anchoUtil - anchoMapaPx) / 2.0 + 18.0;
        double offsetY = margenSuperior + (altoUtil - altoMapaPx) / 2.0;

        double minLon = limitesGlobalesLonLat.getMinX();
        double maxLat = limitesGlobalesLonLat.getMaxY();

        AffineTransform at = new AffineTransform();
        at.translate(offsetX, offsetY);
        at.scale(escala, -escala);
        at.translate(-minLon, -maxLat);
        return at;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        int w = getWidth();
        int h = getHeight();

        // Encabezado superior del lienzo
        g2.setColor(new Color(20, 45, 76));
        g2.setFont(new Font("SansSerif", Font.BOLD, 13));
        String filtroTxt = (filtroMacrozona == null) ? "Todas las regiones" : "Región " + filtroMacrozona.getEtiqueta();
        String titulo = "MAPA DEL PERÚ — Vista: " + modoMapaActual.getEtiqueta()
                + " | Filtro: " + filtroTxt;
        g2.drawString(titulo, 14, 20);

        g2.setFont(new Font("SansSerif", Font.BOLD, 11));
        if (sistema.getFuenteDatosActual() == FuenteDatos.REALES) {
            g2.setColor(new Color(27, 94, 32));
            g2.drawString("Datos reales: Open-Meteo (CC BY 4.0) · Cartografía: github.com/juaneladio/peru-geojson (MPL 2.0)", 14, 36);
        } else {
            g2.setColor(new Color(183, 28, 28));
            g2.drawString("[!] DATOS DE EJEMPLO, no reales · Cartografía: github.com/juaneladio/peru-geojson (MPL 2.0)", 14, 36);
        }

        AffineTransform transformacion = calcularTransformacionUniforme(w, h);
        formasEnPantalla.clear();

        Shape shapeSeleccionado = null;
        Shape shapeHover = null;
        Point2D puntoCostaCallao = null;

        // 1. Dibujar el relleno y borde base de cada uno de los 25 departamentos
        for (DepartamentoMapa dep : departamentosGeoJson) {
            Shape shapePantalla = transformacion.createTransformedShape(dep.getRutaLonLat());
            formasEnPantalla.add(shapePantalla);

            String nombreNorm = SistemaAlertaNino.normalizarTextoClave(dep.getNombreGeoJson());
            if ("CALLAO".equals(nombreNorm)) {
                Point2D pLonLatCallao = new Point2D.Double(dep.getCentroideLon(), dep.getCentroideLat());
                puntoCostaCallao = transformacion.transform(pLonLatCallao, null);
            }

            Alerta eval = sistema.obtenerEvaluacionActualDepartamento(dep.getNombreGeoJson());
            Color colorBase = obtenerColorSegunModo(eval, modoMapaActual);

            boolean dentroFiltro = perteneceAFiltroMacrozona(dep.getNombreGeoJson());
            boolean esHover = dep.getNombreGeoJson().equalsIgnoreCase(departamentoHover);
            boolean esSeleccionado = nombreNorm.equals(SistemaAlertaNino.normalizarTextoClave(departamentoSeleccionado));

            Color colorRelleno = dentroFiltro ? colorBase : atenuarColorFueraDeFiltro(colorBase);
            if (esHover) {
                colorRelleno = realzarColorHover(colorRelleno);
            }

            g2.setColor(colorRelleno);
            g2.fill(shapePantalla);

            g2.setColor(dentroFiltro ? new Color(60, 75, 85) : new Color(165, 178, 186));
            g2.setStroke(new BasicStroke(0.9f));
            g2.draw(shapePantalla);

            if (esHover && !esSeleccionado) {
                shapeHover = shapePantalla;
            }
            if (esSeleccionado) {
                shapeSeleccionado = shapePantalla;
            }
        }

        // 2. Dibujar el borde de hover y el BORDE GRUESO del departamento seleccionado
        //    ANTES de las etiquetas, para que el borde grueso jamás tape el nombre del departamento.
        if (shapeHover != null) {
            g2.setColor(new Color(33, 33, 33));
            g2.setStroke(new BasicStroke(2.0f));
            g2.draw(shapeHover);
        }
        if (shapeSeleccionado != null) {
            // Halo exterior blanco + borde azul marino grueso para máxima visibilidad sobre cualquier color
            g2.setColor(new Color(255, 255, 255, 220));
            g2.setStroke(new BasicStroke(5.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.draw(shapeSeleccionado);

            g2.setColor(new Color(13, 71, 161));
            g2.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.draw(shapeSeleccionado);
        }

        // 3. Dibujar recuadro aparte para CALLAO (conectado con línea guía a la costa central)
        dibujarRecuadroCallao(g2, w, h, puntoCostaCallao);

        // 4. Dibujar etiquetas de departamentos sin solapamientos y con líneas guía hacia afuera
        dibujarEtiquetasDepartamentosSinSolapar(g2, transformacion);

        // 5. Dibujar Leyenda inferior según el modo de mapa activo
        dibujarLeyendaSegunModo(g2, 14, h - 142);

        g2.dispose();
    }

    /**
     * Dibuja un recuadro aparte para el Callao en el margen izquierdo (sobre el océano Pacífico,
     * frente a la costa central), con su color actual, nombre, valor según el modo del mapa y
     * estado de selección/hover.
     */
    private void dibujarRecuadroCallao(Graphics2D g2, int anchoPanel, int altoPanel, Point2D puntoCostaCallao) {
        int anchoCaja = 162;
        int altoCaja = 58;
        int xCaja = 14;
        int yCaja = Math.max(58, Math.min(altoPanel - 215, (int) (altoPanel * 0.47)));

        recuadroCallaoPantalla = new Rectangle2D.Double(xCaja, yCaja, anchoCaja, altoCaja);

        Alerta evalCallao = sistema.obtenerEvaluacionActualDepartamento("CALLAO");
        Color colorCallao = obtenerColorSegunModo(evalCallao, modoMapaActual);
        boolean dentroFiltro = perteneceAFiltroMacrozona("CALLAO");
        if (!dentroFiltro) {
            colorCallao = atenuarColorFueraDeFiltro(colorCallao);
        }

        boolean esHover = "CALLAO".equalsIgnoreCase(SistemaAlertaNino.normalizarTextoClave(departamentoHover));
        boolean esSeleccionado = "CALLAO".equalsIgnoreCase(SistemaAlertaNino.normalizarTextoClave(departamentoSeleccionado));

        // Línea guía punteada desde el recuadro aparte hasta la ubicación real del Callao en la costa
        if (puntoCostaCallao != null) {
            Stroke strokePrevio = g2.getStroke();
            g2.setColor(esSeleccionado ? new Color(13, 71, 161) : new Color(80, 100, 115, 190));
            g2.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_BEVEL,
                    0, new float[]{4f, 3f}, 0));
            g2.draw(new Line2D.Double(xCaja + anchoCaja, yCaja + altoCaja / 2.0,
                    puntoCostaCallao.getX(), puntoCostaCallao.getY()));
            g2.fillOval((int) Math.round(puntoCostaCallao.getX()) - 3,
                    (int) Math.round(puntoCostaCallao.getY()) - 3, 6, 6);
            g2.setStroke(strokePrevio);
        }

        // Fondo de la tarjeta del Callao
        g2.setColor(new Color(255, 255, 255, 242));
        g2.fillRoundRect(xCaja, yCaja, anchoCaja, altoCaja, 10, 10);

        // Franja lateral e indicador de color del Callao
        g2.setColor(esHover ? realzarColorHover(colorCallao) : colorCallao);
        g2.fillRoundRect(xCaja + 6, yCaja + 6, 22, altoCaja - 12, 6, 6);
        g2.setColor(new Color(60, 60, 60));
        g2.setStroke(new BasicStroke(1.0f));
        g2.drawRoundRect(xCaja + 6, yCaja + 6, 22, altoCaja - 12, 6, 6);

        // Borde grueso si Callao está seleccionado o con el cursor encima
        if (esSeleccionado) {
            g2.setColor(new Color(13, 71, 161));
            g2.setStroke(new BasicStroke(3.0f));
        } else if (esHover) {
            g2.setColor(Color.BLACK);
            g2.setStroke(new BasicStroke(2.0f));
        } else {
            g2.setColor(new Color(110, 130, 145));
            g2.setStroke(new BasicStroke(1.2f));
        }
        g2.drawRoundRect(xCaja, yCaja, anchoCaja, altoCaja, 10, 10);

        // Textos dentro del recuadro aparte de Callao
        g2.setColor(dentroFiltro ? new Color(20, 35, 50) : new Color(110, 120, 130));
        g2.setFont(new Font("SansSerif", Font.BOLD, 11));
        g2.drawString("CALLAO (Recuadro)", xCaja + 34, yCaja + 20);

        g2.setFont(new Font("SansSerif", Font.PLAIN, 10));
        if (evalCallao != null) {
            String lineaNivel = "Riesgo: " + evalCallao.getNivelRiesgo().getEtiqueta();
            String lineaValor = switch (modoMapaActual) {
                case RIESGO -> String.format("Índice: %.0f/100 · %.1f mm", evalCallao.getIndiceRiesgo(), evalCallao.getPrecip24Mm());
                case LLUVIA_24H -> String.format("Lluvia 24 h: %.1f mm", evalCallao.getPrecip24Mm());
                case TEMPERATURA_MAX -> String.format("Temp. máx.: %.1f °C", evalCallao.getTmaxC());
            };
            g2.drawString(lineaNivel, xCaja + 34, yCaja + 35);
            g2.setFont(new Font("SansSerif", Font.BOLD, 10));
            g2.drawString(lineaValor, xCaja + 34, yCaja + 49);
        } else {
            g2.drawString("Sin datos disponibles", xCaja + 34, yCaja + 38);
        }
    }

    /**
     * Estructura auxiliar interna para posicionar las etiquetas de los departamentos
     * con desplazamiento (offset), abreviatura legible y línea guía cuando aplica.
     */
    private static class EtiquetaMapa {
        String nombreClave;
        String textoVisible;
        double anclaX;
        double anclaY;
        Rectangle2D.Double caja;
        boolean usarLineaGuia;
        boolean dentroFiltro;
        boolean esSeleccionado;
    }

    /**
     * Dibuja los nombres de los departamentos evitando que se pisen entre sí
     * (especialmente CAJAMARCA/LAMBAYEQUE, APURÍMAC/AYACUCHO, LIMA/CALLAO,
     * HUANCAVELICA/JUNÍN/PASCO, TUMBES/PIURA y MOQUEGUA/TACNA) usando desplazamientos
     * hacia afuera con líneas guía y ajuste automático de colisiones.
     */
    private void dibujarEtiquetasDepartamentosSinSolapar(Graphics2D g2, AffineTransform transformacion) {
        g2.setFont(new Font("SansSerif", Font.BOLD, 9));
        FontMetrics fm = g2.getFontMetrics();
        ArrayList<EtiquetaMapa> etiquetas = new ArrayList<>();

        for (DepartamentoMapa dep : departamentosGeoJson) {
            String clave = SistemaAlertaNino.normalizarTextoClave(dep.getNombreGeoJson());
            // Callao ya cuenta con su propio recuadro aparte conectado con línea guía
            if ("CALLAO".equals(clave)) {
                continue;
            }

            Point2D pLonLat = new Point2D.Double(dep.getCentroideLon(), dep.getCentroideLat());
            Point2D pAncla = transformacion.transform(pLonLat, null);

            String texto = obtenerEtiquetaVisibleDepartamento(clave);
            double[] offset = obtenerDesplazamientoEtiqueta(clave);
            boolean requiereGuia = Math.hypot(offset[0], offset[1]) >= 18.0;

            double centroX = pAncla.getX() + offset[0];
            double centroY = pAncla.getY() + offset[1];

            int anchoTexto = fm.stringWidth(texto);
            int altoCaja = fm.getHeight();
            double xCaja = centroX - (anchoTexto + 6) / 2.0;
            double yCaja = centroY - altoCaja / 2.0;

            EtiquetaMapa et = new EtiquetaMapa();
            et.nombreClave = clave;
            et.textoVisible = texto;
            et.anclaX = pAncla.getX();
            et.anclaY = pAncla.getY();
            et.caja = new Rectangle2D.Double(xCaja, yCaja, anchoTexto + 6, altoCaja);
            et.usarLineaGuia = requiereGuia;
            et.dentroFiltro = perteneceAFiltroMacrozona(clave);
            et.esSeleccionado = clave.equals(SistemaAlertaNino.normalizarTextoClave(departamentoSeleccionado));
            etiquetas.add(et);
        }

        // Ajuste iterativo para garantizar que ninguna pareja de etiquetas se pise en cualquier resolución
        for (int iter = 0; iter < 6; iter++) {
            for (int i = 0; i < etiquetas.size(); i++) {
                for (int j = i + 1; j < etiquetas.size(); j++) {
                    Rectangle2D.Double r1 = etiquetas.get(i).caja;
                    Rectangle2D.Double r2 = etiquetas.get(j).caja;
                    if (r1.intersects(r2)) {
                        double dy = (r1.getCenterY() <= r2.getCenterY()) ? -3.5 : 3.5;
                        r1.y += dy;
                        r2.y -= dy;
                        double dx = (r1.getCenterX() <= r2.getCenterX()) ? -2.0 : 2.0;
                        r1.x += dx;
                        r2.x -= dx;
                        etiquetas.get(i).usarLineaGuia = true;
                        etiquetas.get(j).usarLineaGuia = true;
                    }
                }
            }
        }

        // Primero dibujar las líneas guía hacia afuera para que queden debajo de las pastillas de texto
        g2.setStroke(new BasicStroke(1.1f));
        for (EtiquetaMapa et : etiquetas) {
            if (et.usarLineaGuia) {
                double cx = et.caja.getCenterX();
                double cy = et.caja.getCenterY();
                if (Math.hypot(cx - et.anclaX, cy - et.anclaY) > 10.0) {
                    g2.setColor(et.dentroFiltro ? new Color(45, 60, 75, 200) : new Color(130, 140, 150, 140));
                    g2.draw(new Line2D.Double(et.anclaX, et.anclaY, cx, cy));
                    g2.fillOval((int) Math.round(et.anclaX) - 2, (int) Math.round(et.anclaY) - 2, 4, 4);
                }
            }
        }

        // Luego dibujar las pastillas y los textos de cada departamento
        for (EtiquetaMapa et : etiquetas) {
            int rx = (int) Math.round(et.caja.x);
            int ry = (int) Math.round(et.caja.y);
            int rw = (int) Math.round(et.caja.width);
            int rh = (int) Math.round(et.caja.height);

            if (et.esSeleccionado) {
                g2.setColor(new Color(255, 255, 255, 245));
                g2.fillRoundRect(rx - 1, ry - 1, rw + 2, rh + 2, 6, 6);
                g2.setColor(new Color(13, 71, 161));
                g2.setStroke(new BasicStroke(1.5f));
                g2.drawRoundRect(rx - 1, ry - 1, rw + 2, rh + 2, 6, 6);
                g2.setColor(new Color(13, 71, 161));
            } else {
                g2.setColor(et.dentroFiltro ? new Color(255, 255, 255, 210) : new Color(245, 247, 250, 150));
                g2.fillRoundRect(rx, ry, rw, rh, 5, 5);
                g2.setColor(et.dentroFiltro ? new Color(20, 25, 30) : new Color(120, 130, 138));
            }

            int xTexto = rx + 3;
            int yTexto = ry + fm.getAscent() - 1;
            g2.drawString(et.textoVisible, xTexto, yTexto);
        }
    }

    /**
     * Devuelve el nombre o abreviatura clara para mostrar en el mapa sin saturar zonas estrechas.
     */
    private String obtenerEtiquetaVisibleDepartamento(String claveNormalizada) {
        return switch (claveNormalizada) {
            case "MADRE DE DIOS" -> "M. DE DIOS";
            case "LA LIBERTAD" -> "LA LIBERTAD";
            case "SAN MARTIN" -> "SAN MARTÍN";
            case "HUANCAVELICA" -> "HUANCAV.";
            case "LAMBAYEQUE" -> "LAMBAYEQ.";
            case "APURIMAC" -> "APURÍMAC";
            case "HUANUCO" -> "HUÁNUCO";
            case "JUNIN" -> "JUNÍN";
            case "ANCASH" -> "ÁNCASH";
            default -> claveNormalizada;
        };
    }

    /**
     * Desplazamientos (dx, dy) en píxeles respecto al centroide para separar etiquetas vecinas
     * y proyectar hacia el océano o los costados las regiones más compactas.
     */
    private double[] obtenerDesplazamientoEtiqueta(String claveNormalizada) {
        return switch (claveNormalizada) {
            case "TUMBES" -> new double[]{-38.0, -10.0};
            case "PIURA" -> new double[]{-26.0, 2.0};
            case "LAMBAYEQUE" -> new double[]{-52.0, 12.0};   // Hacia afuera (océano) para no pisar Cajamarca
            case "CAJAMARCA" -> new double[]{12.0, -8.0};     // Ligeramente al noreste
            case "LA LIBERTAD" -> new double[]{-44.0, 12.0};
            case "ANCASH" -> new double[]{-34.0, 6.0};
            case "HUANUCO" -> new double[]{14.0, -10.0};
            case "PASCO" -> new double[]{26.0, -4.0};         // Hacia la derecha para separarse de Lima/Junín
            case "JUNIN" -> new double[]{24.0, 10.0};         // Al este de Huancavelica y Lima
            case "LIMA" -> new double[]{-32.0, 4.0};          // Hacia la costa, sin chocar con Callao ni Junín
            case "HUANCAVELICA" -> new double[]{-46.0, 24.0}; // Línea guía hacia afuera a la izquierda
            case "ICA" -> new double[]{-36.0, 18.0};
            case "AYACUCHO" -> new double[]{-16.0, 22.0};     // Abajo a la izquierda de Apurímac
            case "APURIMAC" -> new double[]{22.0, -14.0};     // Arriba a la derecha de Ayacucho
            case "CUSCO" -> new double[]{18.0, -6.0};
            case "AREQUIPA" -> new double[]{-20.0, 14.0};
            case "MOQUEGUA" -> new double[]{-44.0, 12.0};
            case "TACNA" -> new double[]{-36.0, 22.0};
            default -> new double[]{0.0, 0.0};
        };
    }

    /**
     * Dibuja la leyenda en la esquina inferior izquierda adaptada al modo de mapa seleccionado:
     * - Si es RIESGO: muestra los 4 niveles con su explicación clara en una línea.
     * - Si es LLUVIA_24H o TEMPERATURA_MAX: dibuja la barra de color continua con sus valores y unidades.
     */
    private void dibujarLeyendaSegunModo(Graphics2D g2, int x, int y) {
        if (modoMapaActual == ModoMapa.RIESGO) {
            int anchoCaja = 335;
            int altoCaja = 126;

            g2.setColor(new Color(255, 255, 255, 238));
            g2.fillRoundRect(x, y, anchoCaja, altoCaja, 10, 10);
            g2.setColor(new Color(120, 144, 156));
            g2.setStroke(new BasicStroke(1.2f));
            g2.drawRoundRect(x, y, anchoCaja, altoCaja, 10, 10);

            g2.setColor(new Color(25, 40, 60));
            g2.setFont(new Font("SansSerif", Font.BOLD, 11));
            g2.drawString("LEYENDA — NIVEL DE RIESGO", x + 10, y + 18);

            dibujarItemLeyenda(g2, x + 10, y + 27, COLOR_CRITICO,
                    "CRÍTICO: lluvias o calor extremos, actuar de inmediato");
            dibujarItemLeyenda(g2, x + 10, y + 51, COLOR_ALTO,
                    "ALTO: lluvia muy fuerte, activar prevención");
            dibujarItemLeyenda(g2, x + 10, y + 75, COLOR_MEDIO,
                    "MEDIO: lluvia superior a lo normal, mantenerse informado");
            dibujarItemLeyenda(g2, x + 10, y + 99, COLOR_BAJO,
                    "BAJO: condiciones dentro de lo normal");
        } else if (modoMapaActual == ModoMapa.LLUVIA_24H) {
            dibujarLeyendaContinua(
                    g2, x, y,
                    "LEYENDA — LLUVIA ESTIMADA EN 24 HORAS (mm)",
                    "0 mm (Seco)", "25 mm", "50 mm", "75 mm", "90+ mm (Extremo)",
                    "Escala continua en milímetros de lluvia acumulada en el día",
                    ModoMapa.LLUVIA_24H
            );
        } else {
            dibujarLeyendaContinua(
                    g2, x, y,
                    "LEYENDA — TEMPERATURA MÁXIMA DIARIA (°C)",
                    "10 °C (Frío)", "17 °C", "24 °C", "31 °C", "38+ °C (Muy cálido)",
                    "Escala continua en grados Celsius de temperatura máxima",
                    ModoMapa.TEMPERATURA_MAX
            );
        }
    }

    private void dibujarLeyendaContinua(Graphics2D g2, int x, int y,
                                        String titulo,
                                        String etiq0, String etiq25, String etiq50, String etiq75, String etiq100,
                                        String notaInferior,
                                        ModoMapa modo) {
        int anchoCaja = 335;
        int altoCaja = 112;
        int yAjustado = y + 14;

        g2.setColor(new Color(255, 255, 255, 238));
        g2.fillRoundRect(x, yAjustado, anchoCaja, altoCaja, 10, 10);
        g2.setColor(new Color(120, 144, 156));
        g2.setStroke(new BasicStroke(1.2f));
        g2.drawRoundRect(x, yAjustado, anchoCaja, altoCaja, 10, 10);

        g2.setColor(new Color(25, 40, 60));
        g2.setFont(new Font("SansSerif", Font.BOLD, 11));
        g2.drawString(titulo, x + 12, yAjustado + 20);

        int barraX = x + 14;
        int barraY = yAjustado + 32;
        int barraAncho = anchoCaja - 28;
        int barraAlto = 20;

        // Dibujar el gradiente continuo paso a paso usando la misma función del mapa
        for (int i = 0; i < barraAncho; i++) {
            double fraccion = (double) i / (double) Math.max(1, barraAncho - 1);
            Color c = (modo == ModoMapa.LLUVIA_24H)
                    ? obtenerColorContinuoLluvia(MIN_LLUVIA_ESCALA + fraccion * (MAX_LLUVIA_ESCALA - MIN_LLUVIA_ESCALA))
                    : obtenerColorContinuoTemperatura(MIN_TEMP_ESCALA + fraccion * (MAX_TEMP_ESCALA - MIN_TEMP_ESCALA));
            g2.setColor(c);
            g2.drawLine(barraX + i, barraY, barraX + i, barraY + barraAlto);
        }

        g2.setColor(Color.DARK_GRAY);
        g2.setStroke(new BasicStroke(1.0f));
        g2.drawRect(barraX, barraY, barraAncho, barraAlto);

        // Marcas y valores de la escala continua
        g2.setFont(new Font("SansSerif", Font.BOLD, 10));
        g2.setColor(new Color(33, 33, 33));
        String[] marcas = {etiq0, etiq25, etiq50, etiq75, etiq100};
        double[] posiciones = {0.0, 0.25, 0.50, 0.75, 1.0};
        FontMetrics fm = g2.getFontMetrics();
        for (int i = 0; i < marcas.length; i++) {
            int px = barraX + (int) Math.round(posiciones[i] * barraAncho);
            g2.drawLine(px, barraY + barraAlto, px, barraY + barraAlto + 4);
            int tw = fm.stringWidth(marcas[i]);
            int tx = px - tw / 2;
            if (i == 0) tx = barraX;
            if (i == marcas.length - 1) tx = barraX + barraAncho - tw;
            g2.drawString(marcas[i], tx, barraY + barraAlto + 16);
        }

        g2.setFont(new Font("SansSerif", Font.ITALIC, 10));
        g2.setColor(new Color(80, 90, 100));
        g2.drawString(notaInferior, x + 14, yAjustado + 96);
    }

    private void dibujarItemLeyenda(Graphics2D g2, int x, int y, Color color, String texto) {
        g2.setColor(color);
        g2.fillRoundRect(x, y, 16, 15, 4, 4);
        g2.setColor(Color.DARK_GRAY);
        g2.setStroke(new BasicStroke(1.0f));
        g2.drawRoundRect(x, y, 16, 15, 4, 4);
        g2.setFont(new Font("SansSerif", Font.PLAIN, 11));
        g2.setColor(new Color(33, 33, 33));
        g2.drawString(texto, x + 23, y + 12);
    }

    /**
     * Determina el color del departamento según el modo de mapa activo (Riesgo, Lluvia 24h o Temperatura máx.).
     */
    public static Color obtenerColorSegunModo(Alerta eval, ModoMapa modo) {
        if (eval == null) {
            return COLOR_SIN_DATOS;
        }
        if (modo == null || modo == ModoMapa.RIESGO) {
            return obtenerColorPorNivel(eval.getNivelRiesgo());
        }
        if (modo == ModoMapa.LLUVIA_24H) {
            return obtenerColorContinuoLluvia(eval.getPrecip24Mm());
        }
        return obtenerColorContinuoTemperatura(eval.getTmaxC());
    }

    /**
     * Escala continua para Lluvia en 24 h (mm):
     * 0 mm (blanco azulado muy claro) -> 15 mm (celeste) -> 40 mm (azul intenso) -> 90+ mm (azul marino/violeta).
     */
    public static Color obtenerColorContinuoLluvia(double mm) {
        double v = Math.max(MIN_LLUVIA_ESCALA, Math.min(MAX_LLUVIA_ESCALA, mm));
        double t = (v - MIN_LLUVIA_ESCALA) / (MAX_LLUVIA_ESCALA - MIN_LLUVIA_ESCALA);
        if (t <= 0.25) {
            return interpolarColor(new Color(240, 249, 255), new Color(129, 212, 250), t / 0.25);
        } else if (t <= 0.60) {
            return interpolarColor(new Color(129, 212, 250), new Color(25, 118, 210), (t - 0.25) / 0.35);
        } else {
            return interpolarColor(new Color(25, 118, 210), new Color(49, 27, 146), (t - 0.60) / 0.40);
        }
    }

    /**
     * Escala continua para Temperatura máxima (°C):
     * 10 °C (azul fresco) -> 19 °C (verde agua/templado) -> 26 °C (amarillo cálido)
     * -> 32 °C (naranja) -> 38+ °C (rojo intenso).
     */
    public static Color obtenerColorContinuoTemperatura(double gradosC) {
        double v = Math.max(MIN_TEMP_ESCALA, Math.min(MAX_TEMP_ESCALA, gradosC));
        double t = (v - MIN_TEMP_ESCALA) / (MAX_TEMP_ESCALA - MIN_TEMP_ESCALA);
        if (t <= 0.30) {
            return interpolarColor(new Color(66, 165, 245), new Color(102, 187, 106), t / 0.30);
        } else if (t <= 0.58) {
            return interpolarColor(new Color(102, 187, 106), new Color(255, 213, 79), (t - 0.30) / 0.28);
        } else if (t <= 0.80) {
            return interpolarColor(new Color(255, 213, 79), new Color(251, 140, 0), (t - 0.58) / 0.22);
        } else {
            return interpolarColor(new Color(251, 140, 0), new Color(198, 40, 40), (t - 0.80) / 0.20);
        }
    }

    private static Color interpolarColor(Color c1, Color c2, double fraccion) {
        double f = Math.max(0.0, Math.min(1.0, fraccion));
        int r = (int) Math.round(c1.getRed() + f * (c2.getRed() - c1.getRed()));
        int g = (int) Math.round(c1.getGreen() + f * (c2.getGreen() - c1.getGreen()));
        int b = (int) Math.round(c1.getBlue() + f * (c2.getBlue() - c1.getBlue()));
        return new Color(r, g, b);
    }

    /**
     * Atenúa el color de los departamentos que no pertenecen a la región/macrozona filtrada.
     */
    private Color atenuarColorFueraDeFiltro(Color original) {
        Color grisClaro = new Color(224, 232, 236);
        return interpolarColor(original, grisClaro, 0.78);
    }

    private Color realzarColorHover(Color c) {
        return interpolarColor(c, Color.WHITE, 0.22);
    }

    public boolean perteneceAFiltroMacrozona(String nombreDepartamento) {
        if (filtroMacrozona == null) {
            return true;
        }
        Macrozona m = sistema.getConfiguracionRiesgo().obtenerMacrozonaDepartamento(nombreDepartamento);
        return m == filtroMacrozona;
    }

    public static Color obtenerColorPorEvaluacion(Alerta eval) {
        if (eval == null) {
            return COLOR_SIN_DATOS;
        }
        return obtenerColorPorNivel(eval.getNivelRiesgo());
    }

    public static Color obtenerColorPorNivel(NivelRiesgo nivel) {
        if (nivel == null) {
            return COLOR_SIN_DATOS;
        }
        return switch (nivel) {
            case BAJO -> COLOR_BAJO;
            case MEDIO -> COLOR_MEDIO;
            case ALTO -> COLOR_ALTO;
            case CRITICO -> COLOR_CRITICO;
        };
    }

    public void setModoMapaActual(ModoMapa modoMapaActual) {
        if (modoMapaActual != null) {
            this.modoMapaActual = modoMapaActual;
            repaint();
        }
    }

    public ModoMapa getModoMapaActual() {
        return modoMapaActual;
    }

    public void setFiltroMacrozona(Macrozona filtroMacrozona) {
        this.filtroMacrozona = filtroMacrozona;
        repaint();
    }

    public Macrozona getFiltroMacrozona() {
        return filtroMacrozona;
    }

    public void setDepartamentoSeleccionado(String departamentoSeleccionado) {
        this.departamentoSeleccionado = departamentoSeleccionado;
        repaint();
    }

    public String getDepartamentoSeleccionado() {
        return departamentoSeleccionado;
    }

    public ArrayList<DepartamentoMapa> getDepartamentosGeoJson() {
        return departamentosGeoJson;
    }
}
