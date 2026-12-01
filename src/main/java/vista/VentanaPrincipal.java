package vista;

import datos.ClienteHttpJava;
import datos.DescargadorDatos;
import datos.GeneradorDatosEjemplo;
import estructuras.ArbolBST;
import estructuras.ArbolGeneral;
import estructuras.ColaPrioridad;
import estructuras.ListaSimple;
import estructuras.Nodo;
import estructuras.Pila;
import estructuras.TablaHash;
import logica.SistemaAlertaNino;
import modelo.Alerta;
import modelo.AvisoSenamhi;
import modelo.CategoriaLluvia;
import modelo.ClimaDiario;
import modelo.Climatologia;
import modelo.ConsultaHistorial;
import modelo.EstadoEnfen;
import modelo.FuenteDatos;
import modelo.Macrozona;
import modelo.NivelRiesgo;
import modelo.UmbralLluvia;
import modelo.Zona;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.UIManager;
import javax.swing.border.EmptyBorder;
import javax.swing.border.TitledBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.text.JTextComponent;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.PrintStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Ventana principal en Swing para el "Sistema de Alerta y Prevención ante El Niño" (Perú).
 *
 * Diseñada con criterios de usabilidad en español claro para usuarios sin formación técnica,
 * manteniendo intactas todas las estructuras de datos propias ({@code TablaHash}, {@code ColaPrioridad},
 * {@code ArbolBST}, {@code Pila} y {@code ArbolGeneral}) e incluyendo una cuarta pestaña
 * "Estructuras de Datos" para la sustentación académica.
 */
public class VentanaPrincipal extends JFrame {

    static {
        try {
            System.setOut(new PrintStream(System.out, true, StandardCharsets.UTF_8));
            System.setErr(new PrintStream(System.err, true, StandardCharsets.UTF_8));
        } catch (Exception ignored) {
        }
    }

    /**
     * Opciones del desplegable "Región" basadas en las macrozonas de la configuración.
     */
    public enum FiltroRegion {
        TODAS("Todas", null),
        NORTE("Norte", Macrozona.NORTE),
        CENTRO("Centro", Macrozona.CENTRO),
        SUR("Sur", Macrozona.SUR),
        AMAZONIA("Amazonía", Macrozona.AMAZONIA);

        private final String etiqueta;
        private final Macrozona macrozona;

        FiltroRegion(String etiqueta, Macrozona macrozona) {
            this.etiqueta = etiqueta;
            this.macrozona = macrozona;
        }

        public String getEtiqueta() {
            return etiqueta;
        }

        public Macrozona getMacrozona() {
            return macrozona;
        }

        @Override
        public String toString() {
            return etiqueta;
        }
    }

    private static final String[] NOMBRES_DIAS_CORTOS = {
            "Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom"
    };
    private static final String[] NOMBRES_MESES_CORTOS = {
            "ene", "feb", "mar", "abr", "may", "jun",
            "jul", "ago", "sep", "oct", "nov", "dic"
    };
    private static final String[] NOMBRES_MESES_LARGOS = {
            "enero", "febrero", "marzo", "abril", "mayo", "junio",
            "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"
    };

    private final SistemaAlertaNino sistema;
    private final ArrayList<String> nombresDepartamentosOrdenados;

    // Banner dinámico superior y enlace Open-Meteo
    private JPanel panelBannerSuperior;
    private JLabel labelBannerTexto;
    private JLabel labelCreditoOpenMeteo;

    // Controles de navegación, filtros, fecha, mapa y ENFEN
    private JComboBox<FuenteDatos> comboFuenteDatos;
    private JButton btnReintentarFaltantes;
    private boolean actualizandoControlesProgramaticamente = false;
    private JComboBox<LocalDate> comboFechas;
    private JButton btnDiaAnterior;
    private JButton btnDiaSiguiente;
    private JButton btnHoy;
    private JComboBox<PanelMapaPeru.ModoMapa> comboModoMapa;
    private JComboBox<FiltroRegion> comboFiltroRegion;
    private JComboBox<String> comboBuscarDepto;
    private JComboBox<EstadoEnfen> comboEstadoEnfen;
    private JTextField campoComunicadoEnfen;
    private JTextField campoFechaComunicadoEnfen;
    private JLabel etiquetaResumenAlertas;

    // Panel "Aviso meteorológico oficial vigente (Senamhi)"
    private JComboBox<String> comboTipoAlcanceSenamhi;
    private JComboBox<String> comboAmbitoSenamhi;
    private JTextField campoNumeroAvisoSenamhi;
    private JComboBox<String> comboNivelAvisoSenamhi;
    private JTextField campoFechaInicioSenamhi;
    private JTextField campoFechaFinSenamhi;
    private JLabel lblResumenAvisoSenamhiBarra;

    // Pestaña 1: Mapa y Panel Lateral de Detalle Entendible
    private PanelMapaPeru panelMapa;
    private JLabel lblDetalleNombre;
    private JLabel lblDetalleSubtituloZona;
    private JLabel lblDetalleNivelGrande;
    private JLabel lblDetalleAvisoSenamhi;
    private JLabel lblDetalleNivelCalculadoSistema;
    private JLabel lblAdvertenciaDiscrepanciaSenamhi;
    private JLabel lblDetalleLimitacionPiso;
    private JTextArea txtExplicacionNatural;
    private JTextArea txtRecomendacionQueHacer;
    private BarraComparacionLluvia barraComparacionLluvia;
    private BarraComparacionTemperatura barraComparacionTemperatura;

    // Etiquetas claras (sin jerga técnica) + Categoría SENAMHI, umbrales y pisos regionales en mm
    private JLabel lblLluvia24hClaro;
    private JLabel lblCategoriaSenamhiClaro;
    private JLabel lblUmbralesDeptoClaro;
    private JLabel lblPisosRegionalesClaro;
    private JLabel lblLluvia3DiasClaro;
    private JLabel lblTempMaxClaro;
    private JLabel lblIndiceRiesgoClaro;
    private JLabel lblEstadoAlertaClaro;

    // Bloque colapsable "Ver detalles técnicos" (cerrado por defecto)
    private JButton btnToggleDetallesTecnicos;
    private JPanel panelDetallesTecnicos;
    private JLabel lblTecnicoFormula;
    private JLabel lblTecnicoPuntajes;
    private JLabel lblTecnicoClimatologia;
    private JLabel lblTecnicoCoordenadas;

    // Tabla de evolución diaria del departamento
    private DefaultTableModel modeloTablaSerieDepto;

    // Pestaña 2: Alertas (ColaPrioridad + Consulta BST)
    private DefaultTableModel modeloTablaAlertas;
    private JLabel lblResumenColaAlertas;
    private JTextField campoUmbralMmBst;
    private DefaultTableModel modeloTablaBst;

    // Pestaña 3: Historial (Pila LIFO)
    private DefaultTableModel modeloTablaHistorial;
    private JLabel lblEstadoPilaHistorial;

    // Pestaña 4: Estructuras de Datos (en vivo para sustentación académica)
    private JLabel lblVivoColaTamano;
    private JLabel lblVivoColaRaiz;
    private JLabel lblVivoPilaTamano;
    private JLabel lblVivoPilaTope;
    private JLabel lblVivoBstTamano;
    private JLabel lblVivoBstMinimo;
    private JLabel lblVivoBstMaximo;
    private JLabel lblVivoHashZonas;
    private JLabel lblVivoHashClimatologia;
    private JLabel lblVivoHashAlertas;
    private JLabel lblVivoArbolResumen;
    private JTextArea txtVivoArbolJerarquia;

    public VentanaPrincipal() {
        super("Sistema Nacional de Alerta y Prevención ante El Niño - Perú");
        this.sistema = new SistemaAlertaNino();
        this.nombresDepartamentosOrdenados = obtenerNombresDepartamentosOrdenados();

        configurarVentana();
        construirMenuSuperior();
        construirInterfaz();

        Alerta tope = sistema.getColaAlertasPrioritarias().estaVacia()
                ? null
                : sistema.getColaAlertasPrioritarias().verMaximo();
        String deptoInicial = (tope != null) ? tope.getDepartamento() : "Piura";
        panelMapa.setDepartamentoSeleccionado(deptoInicial);
        seleccionarEnComboDepartamentoSinDisparar(deptoInicial);
        mostrarDetalleDepartamento(deptoInicial, false);
        refrescarVistas();
    }

    private ArrayList<String> obtenerNombresDepartamentosOrdenados() {
        ArrayList<String> lista = new ArrayList<>();
        ListaSimple<Zona> zonas = sistema.getTablaZonasPorNombre().obtenerValores();
        Nodo<Zona> actual = zonas.getCabeza();
        while (actual != null) {
            lista.add(actual.getDato().getDepartamento());
            actual = actual.getSiguiente();
        }
        Collections.sort(lista, String.CASE_INSENSITIVE_ORDER);
        return lista;
    }

    private void configurarVentana() {
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1420, 880);
        setMinimumSize(new Dimension(1150, 740));
        setLocationRelativeTo(null);
        setLayout(new BorderLayout(6, 6));
    }

    private void construirMenuSuperior() {
        JMenuBar menuBar = new JMenuBar();

        JMenu menuArchivo = new JMenu("Datos y Open-Meteo");
        JMenuItem itemActualizarPronostico = new JMenuItem("Actualizar pronóstico (16 días + 7 pasados)...");
        itemActualizarPronostico.addActionListener(e -> iniciarDescargaConProgreso(false));

        JMenuItem itemRecalcularClimatologia = new JMenuItem("Recalcular climatología histórica (1995-2025 por tramos)...");
        itemRecalcularClimatologia.addActionListener(e -> confirmarYRecalcularClimatologia());

        JMenuItem itemReintentarFaltantes = new JMenuItem("Reintentar departamentos faltantes de climatología...");
        itemReintentarFaltantes.addActionListener(e -> iniciarDescargaConProgreso(true));

        JMenuItem itemSalir = new JMenuItem("Salir");
        itemSalir.addActionListener(e -> dispose());

        menuArchivo.add(itemActualizarPronostico);
        menuArchivo.add(itemRecalcularClimatologia);
        menuArchivo.add(itemReintentarFaltantes);
        menuArchivo.addSeparator();
        menuArchivo.add(itemSalir);

        JMenu menuAyuda = new JMenu("Ayuda");
        JMenuItem itemComoLeer = new JMenuItem("¿Cómo leer este mapa?...");
        itemComoLeer.addActionListener(e -> mostrarDialogoComoLeerMapa());

        JMenuItem itemAcercaDe = new JMenuItem("Acerca de y créditos...");
        itemAcercaDe.addActionListener(e -> mostrarVentanaAcercaDe());

        menuAyuda.add(itemComoLeer);
        menuAyuda.addSeparator();
        menuAyuda.add(itemAcercaDe);

        menuBar.add(menuArchivo);
        menuBar.add(menuAyuda);
        setJMenuBar(menuBar);
    }

    private void construirInterfaz() {
        JPanel contenedorNorte = new JPanel(new BorderLayout());

        // 1. Banner superior dinámico (Ejemplo vs Reales)
        panelBannerSuperior = new JPanel(new FlowLayout(FlowLayout.CENTER, 14, 4));
        labelBannerTexto = new JLabel();
        labelBannerTexto.setFont(new Font("SansSerif", Font.BOLD, 12));

        labelCreditoOpenMeteo = new JLabel("<html><u>Weather data by Open-Meteo.com (CC BY 4.0)</u></html>");
        labelCreditoOpenMeteo.setFont(new Font("SansSerif", Font.BOLD, 12));
        labelCreditoOpenMeteo.setForeground(new Color(13, 71, 161));
        labelCreditoOpenMeteo.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        labelCreditoOpenMeteo.setToolTipText("Abrir https://open-meteo.com en el navegador (Licencia CC BY 4.0)");
        labelCreditoOpenMeteo.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                abrirEnlaceExterno("https://open-meteo.com/");
            }
        });

        panelBannerSuperior.add(labelBannerTexto);
        panelBannerSuperior.add(labelCreditoOpenMeteo);
        contenedorNorte.add(panelBannerSuperior, BorderLayout.NORTH);

        // 2. Panel de controles superiores en tres filas claras y con tooltips explicativos
        JPanel panelFilasControles = new JPanel(new GridLayout(3, 1, 2, 2));
        panelFilasControles.setBackground(new Color(245, 247, 250));
        panelFilasControles.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(200, 205, 210)));

        // --- FILA 1: Navegación del Mapa (Ver en el mapa, Región, Departamento con autocompletado y Guía) ---
        JPanel fila1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 3));
        fila1.setOpaque(false);

        JLabel lblVerEnMapa = new JLabel("Ver en el mapa:");
        lblVerEnMapa.setFont(new Font("SansSerif", Font.BOLD, 12));
        fila1.add(lblVerEnMapa);

        comboModoMapa = new JComboBox<>(PanelMapaPeru.ModoMapa.values());
        comboModoMapa.setToolTipText("Elige qué variable colorear en el mapa: el nivel de riesgo, los milímetros de lluvia en 24 horas o la temperatura máxima del día.");
        comboModoMapa.addActionListener(e -> {
            PanelMapaPeru.ModoMapa modo = (PanelMapaPeru.ModoMapa) comboModoMapa.getSelectedItem();
            if (modo != null && panelMapa != null) {
                panelMapa.setModoMapaActual(modo);
            }
        });
        fila1.add(comboModoMapa);

        JLabel lblRegion = new JLabel("| Región:");
        lblRegion.setFont(new Font("SansSerif", Font.BOLD, 12));
        fila1.add(lblRegion);

        comboFiltroRegion = new JComboBox<>(FiltroRegion.values());
        comboFiltroRegion.setToolTipText("Filtra el mapa y la lista de alertas por macrozona (Todas, Norte, Centro, Sur o Amazonía), atenuando los demás departamentos.");
        comboFiltroRegion.addActionListener(e -> {
            if (actualizandoControlesProgramaticamente) {
                return;
            }
            FiltroRegion filtro = (FiltroRegion) comboFiltroRegion.getSelectedItem();
            if (filtro != null && panelMapa != null) {
                panelMapa.setFiltroMacrozona(filtro.getMacrozona());
                refrescarVistas();
            }
        });
        fila1.add(comboFiltroRegion);

        JLabel lblBuscarDepto = new JLabel("| Departamento:");
        lblBuscarDepto.setFont(new Font("SansSerif", Font.BOLD, 12));
        fila1.add(lblBuscarDepto);

        comboBuscarDepto = new JComboBox<>(nombresDepartamentosOrdenados.toArray(new String[0]));
        comboBuscarDepto.setEditable(true);
        comboBuscarDepto.setPreferredSize(new Dimension(165, 26));
        comboBuscarDepto.setToolTipText("Selecciona uno de los 25 departamentos o escribe su nombre para autocompletarlo y consultarlo en la TablaHash.");
        configurarAutocompletadoDepartamentos();
        fila1.add(comboBuscarDepto);

        JButton btnIrDepto = new JButton("Ver departamento");
        btnIrDepto.setToolTipText("Busca el departamento elegido en la TablaHash (O(1)) y muestra su evaluación detallada.");
        btnIrDepto.addActionListener(e -> ejecutarBusquedaDesdeCombo());
        fila1.add(btnIrDepto);

        JButton btnComoLeer = new JButton("¿Cómo leer este mapa?");
        btnComoLeer.setBackground(new Color(227, 242, 253));
        btnComoLeer.setForeground(new Color(13, 71, 161));
        btnComoLeer.setFont(new Font("SansSerif", Font.BOLD, 12));
        btnComoLeer.setToolTipText("Abre una guía sencilla que explica qué significa cada color, cómo se calcula el riesgo y las limitaciones académicas del sistema.");
        btnComoLeer.addActionListener(e -> mostrarDialogoComoLeerMapa());
        fila1.add(btnComoLeer);

        // --- FILA 2: Selector de Fecha legible con botones Día anterior, Día siguiente, Hoy + Fuente de datos ---
        JPanel fila2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 7, 3));
        fila2.setOpaque(false);

        JLabel lblFechaMapa = new JLabel("Fecha del mapa:");
        lblFechaMapa.setFont(new Font("SansSerif", Font.BOLD, 12));
        fila2.add(lblFechaMapa);

        btnDiaAnterior = new JButton("◀ día anterior");
        btnDiaAnterior.setToolTipText("Retrocede al día anterior disponible en la serie meteorológica.");
        btnDiaAnterior.addActionListener(e -> desplazarFechaSeleccionada(-1));
        fila2.add(btnDiaAnterior);

        comboFechas = new JComboBox<>();
        comboFechas.setPreferredSize(new Dimension(215, 26));
        comboFechas.setToolTipText("Selecciona la fecha que deseas consultar en el mapa y en las alertas (muestra el día de la semana, fecha y si corresponde a hoy).");
        comboFechas.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean isSelected, boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof LocalDate fecha) {
                    setText(formatearFechaLegible(fecha));
                }
                return this;
            }
        });
        sincronizarComboFechas();
        comboFechas.addActionListener(e -> {
            if (actualizandoControlesProgramaticamente) {
                return;
            }
            Object item = comboFechas.getSelectedItem();
            if (item instanceof LocalDate seleccionada) {
                if (!seleccionada.equals(sistema.getFechaSeleccionada())) {
                    solicitarCambioDeFechaEnInterfaz(seleccionada);
                }
            } else if (item != null) {
                try {
                    LocalDate escrita = LocalDate.parse(item.toString().trim());
                    solicitarCambioDeFechaEnInterfaz(escrita);
                } catch (Exception ignored) {
                }
            }
        });
        fila2.add(comboFechas);

        btnDiaSiguiente = new JButton("día siguiente ▶");
        btnDiaSiguiente.setToolTipText("Avanza al día siguiente disponible en el pronóstico o historial.");
        btnDiaSiguiente.addActionListener(e -> desplazarFechaSeleccionada(1));
        fila2.add(btnDiaSiguiente);

        btnHoy = new JButton("Hoy");
        btnHoy.setFont(new Font("SansSerif", Font.BOLD, 11));
        btnHoy.setToolTipText("Vuelve inmediatamente a la fecha de hoy (o a la fecha disponible más cercana a hoy).");
        btnHoy.addActionListener(e -> irAFechaDeHoy());
        fila2.add(btnHoy);

        fila2.add(new JLabel("| Fuente de datos:"));
        comboFuenteDatos = new JComboBox<>(FuenteDatos.values());
        comboFuenteDatos.setSelectedItem(sistema.getFuenteDatosActual());
        comboFuenteDatos.setToolTipText("Alterna entre los datos de ejemplo académicos y los datos reales descargados desde Open-Meteo (sin mezclarlos nunca).");
        comboFuenteDatos.addActionListener(e -> {
            if (actualizandoControlesProgramaticamente) {
                return;
            }
            FuenteDatos solicitada = (FuenteDatos) comboFuenteDatos.getSelectedItem();
            if (solicitada != null) {
                FuenteDatos efectiva = sistema.cambiarFuenteDatos(solicitada);
                sincronizarComboFechas();
                if (lblDetalleNombre != null && lblDetalleNombre.getText() != null) {
                    mostrarDetalleDepartamento(lblDetalleNombre.getText(), false);
                }
                refrescarVistas();
                if (solicitada == FuenteDatos.REALES && efectiva == FuenteDatos.EJEMPLO) {
                    JOptionPane.showMessageDialog(this,
                            sistema.getUltimoMensajeEstadoDatos(),
                            "Aviso: Sin CSV Reales Guardados",
                            JOptionPane.WARNING_MESSAGE);
                }
            }
        });
        fila2.add(comboFuenteDatos);

        JButton btnActualizarPronostico = new JButton("Actualizar pronóstico");
        btnActualizarPronostico.setToolTipText("Descarga desde Open-Meteo los 16 días de pronóstico y los últimos 7 días para los 25 departamentos.");
        btnActualizarPronostico.addActionListener(e -> iniciarDescargaConProgreso(false));
        fila2.add(btnActualizarPronostico);

        JButton btnRecalcularClimatologia = new JButton("Recalcular climatología");
        btnRecalcularClimatologia.setToolTipText("Descarga el historial 1995-2025 en tramos de 5 años desde Open-Meteo y guarda el avance por departamento.");
        btnRecalcularClimatologia.addActionListener(e -> confirmarYRecalcularClimatologia());
        fila2.add(btnRecalcularClimatologia);

        btnReintentarFaltantes = new JButton("Reintentar faltantes");
        btnReintentarFaltantes.setBackground(new Color(230, 81, 0));
        btnReintentarFaltantes.setForeground(Color.WHITE);
        btnReintentarFaltantes.setFont(new Font("SansSerif", Font.BOLD, 11));
        btnReintentarFaltantes.setToolTipText("Reanuda la descarga de climatología solo para los departamentos que faltaron en el intento anterior.");
        btnReintentarFaltantes.setVisible(false);
        btnReintentarFaltantes.addActionListener(e -> iniciarDescargaConProgreso(true));
        fila2.add(btnReintentarFaltantes);

        // --- FILA 3: Estado ENFEN, Comunicado y Resumen Nacional ---
        JPanel fila3 = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 3));
        fila3.setOpaque(false);

        fila3.add(new JLabel("Estado oficial ENFEN:"));
        comboEstadoEnfen = new JComboBox<>(EstadoEnfen.values());
        comboEstadoEnfen.setSelectedItem(sistema.getConfiguracionRiesgo().getEstadoEnfenActual());
        comboEstadoEnfen.setToolTipText("Selecciona el estado actual declarado por la Comisión Multisectorial ENFEN (ajusta el factor de riesgo por macrozona).");
        fila3.add(comboEstadoEnfen);

        fila3.add(new JLabel("Comunicado:"));
        campoComunicadoEnfen = new JTextField(sistema.getConfiguracionRiesgo().getNumeroComunicadoEnfen(), 26);
        campoComunicadoEnfen.setToolTipText("Número o título del comunicado oficial del ENFEN que respalda el estado seleccionado.");
        fila3.add(campoComunicadoEnfen);

        fila3.add(new JLabel("Fecha comunicado:"));
        campoFechaComunicadoEnfen = new JTextField(sistema.getConfiguracionRiesgo().getFechaComunicadoEnfen(), 9);
        campoFechaComunicadoEnfen.setToolTipText("Fecha de publicación del comunicado oficial del ENFEN (formato AAAA-MM-DD).");
        fila3.add(campoFechaComunicadoEnfen);

        JButton btnGuardarEnfen = new JButton("Aplicar estado ENFEN");
        btnGuardarEnfen.setToolTipText("Guarda el estado ENFEN en el archivo de configuración y recalcula de inmediato las alertas de todo el país.");
        btnGuardarEnfen.addActionListener(e -> {
            EstadoEnfen estado = (EstadoEnfen) comboEstadoEnfen.getSelectedItem();
            String comunicado = campoComunicadoEnfen.getText().trim();
            String fechaCom = campoFechaComunicadoEnfen.getText().trim();
            sistema.actualizarComunicadoEnfen(estado, comunicado, fechaCom);
            if (lblDetalleNombre != null && lblDetalleNombre.getText() != null) {
                mostrarDetalleDepartamento(lblDetalleNombre.getText(), false);
            }
            refrescarVistas();
            JOptionPane.showMessageDialog(this,
                    "Estado del ENFEN actualizado y guardado en datos/configuracion_riesgo.properties\n"
                            + "Estado: " + estado.getEtiqueta() + " (Factor Norte=" + sistema.getConfiguracionRiesgo().obtenerFactorActual() + ")\n"
                            + "Comunicado: " + sistema.getConfiguracionRiesgo().getNumeroComunicadoEnfen()
                            + " [" + sistema.getConfiguracionRiesgo().getFechaComunicadoEnfen() + "]",
                    "ENFEN Actualizado", JOptionPane.INFORMATION_MESSAGE);
        });
        fila3.add(btnGuardarEnfen);

        etiquetaResumenAlertas = new JLabel();
        etiquetaResumenAlertas.setFont(new Font("SansSerif", Font.BOLD, 12));
        etiquetaResumenAlertas.setForeground(new Color(183, 28, 28));
        etiquetaResumenAlertas.setToolTipText("Resumen en vivo de cuántos departamentos tienen alerta activa en la fecha seleccionada.");
        fila3.add(etiquetaResumenAlertas);

        panelFilasControles.add(fila1);
        panelFilasControles.add(fila2);
        panelFilasControles.add(fila3);
        contenedorNorte.add(panelFilasControles, BorderLayout.CENTER);

        // --- Panel "Aviso meteorológico oficial vigente (Senamhi)" ---
        JPanel panelAvisoSenamhi = construirPanelAvisoSenamhiSuperior();
        contenedorNorte.add(panelAvisoSenamhi, BorderLayout.SOUTH);

        add(contenedorNorte, BorderLayout.NORTH);

        // 3. Pestañas principales: Mapa, Alertas, Historial y Estructuras de Datos
        JTabbedPane pestanas = new JTabbedPane();
        pestanas.setFont(new Font("SansSerif", Font.BOLD, 13));

        pestanas.addTab("Mapa y Detalle", construirPestanaMapa());
        pestanas.addTab("Alertas Activas", construirPestanaAlertas());
        pestanas.addTab("Historial de Consultas", construirPestanaHistorial());
        pestanas.addTab("Estructuras de Datos", construirPestanaEstructurasDatos());

        add(pestanas, BorderLayout.CENTER);
        actualizarEstadoBotonesFecha();
    }

    /**
     * Construye el panel "Aviso meteorológico oficial vigente (Senamhi)" con ingreso manual
     * por departamento o por macrozona, número de aviso, nivel (Verde/Amarillo/Naranja/Rojo),
     * fecha de inicio y de fin, y persistencia inmediata en {@code datos/configuracion_riesgo.properties}.
     */
    private JPanel construirPanelAvisoSenamhiSuperior() {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.LEFT, 7, 3));
        panel.setBackground(new Color(255, 250, 240));
        panel.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(new Color(210, 160, 90)),
                "Aviso meteorológico oficial vigente (Senamhi)",
                TitledBorder.LEFT, TitledBorder.TOP,
                new Font("SansSerif", Font.BOLD, 11), new Color(140, 60, 0)
        ));

        panel.add(new JLabel("Ámbito:"));
        comboTipoAlcanceSenamhi = new JComboBox<>(new String[]{"Por departamento", "Por macrozona"});
        comboTipoAlcanceSenamhi.setToolTipText("Elige si el aviso oficial de SENAMHI se registra para un departamento específico o para toda una macrozona.");
        panel.add(comboTipoAlcanceSenamhi);

        comboAmbitoSenamhi = new JComboBox<>();
        comboAmbitoSenamhi.setPreferredSize(new Dimension(145, 25));
        comboAmbitoSenamhi.setToolTipText("Selecciona el departamento o la macrozona (Norte, Centro, Sur, Amazonía) cubierta por el aviso oficial.");
        poblarComboAmbitoSenamhi();
        comboTipoAlcanceSenamhi.addActionListener(e -> poblarComboAmbitoSenamhi());
        panel.add(comboAmbitoSenamhi);

        panel.add(new JLabel("N° Aviso:"));
        campoNumeroAvisoSenamhi = new JTextField("245", 5);
        campoNumeroAvisoSenamhi.setToolTipText("Número del aviso meteorológico oficial publicado por SENAMHI (por ejemplo, 245).");
        panel.add(campoNumeroAvisoSenamhi);

        panel.add(new JLabel("Nivel:"));
        comboNivelAvisoSenamhi = new JComboBox<>(new String[]{"Verde", "Amarillo", "Naranja", "Rojo"});
        comboNivelAvisoSenamhi.setSelectedItem("Naranja");
        comboNivelAvisoSenamhi.setToolTipText("Nivel oficial del aviso de SENAMHI: Verde (Bajo), Amarillo (Medio), Naranja (Alto) o Rojo (Crítico).");
        panel.add(comboNivelAvisoSenamhi);

        LocalDate fechaRef = (sistema.getFechaSeleccionada() != null) ? sistema.getFechaSeleccionada() : LocalDate.now();
        panel.add(new JLabel("Inicio:"));
        campoFechaInicioSenamhi = new JTextField(fechaRef.toString(), 8);
        campoFechaInicioSenamhi.setToolTipText("Fecha de inicio de vigencia del aviso oficial (formato AAAA-MM-DD).");
        panel.add(campoFechaInicioSenamhi);

        panel.add(new JLabel("Fin:"));
        campoFechaFinSenamhi = new JTextField(fechaRef.plusDays(2).toString(), 8);
        campoFechaFinSenamhi.setToolTipText("Fecha de fin de vigencia del aviso oficial (formato AAAA-MM-DD). Si es anterior a la fecha evaluada, se muestra como vencido.");
        panel.add(campoFechaFinSenamhi);

        JButton btnGuardarAviso = new JButton("Guardar aviso");
        btnGuardarAviso.setBackground(new Color(230, 81, 0));
        btnGuardarAviso.setForeground(Color.WHITE);
        btnGuardarAviso.setFont(new Font("SansSerif", Font.BOLD, 11));
        btnGuardarAviso.setToolTipText("Registra el aviso oficial de SENAMHI, lo guarda en configuracion_riesgo.properties y recalcula el mapa y las alertas.");
        btnGuardarAviso.addActionListener(e -> guardarAvisoSenamhiDesdePanel());
        panel.add(btnGuardarAviso);

        JButton btnQuitarAviso = new JButton("Quitar aviso");
        btnQuitarAviso.setFont(new Font("SansSerif", Font.PLAIN, 11));
        btnQuitarAviso.setToolTipText("Elimina el aviso oficial registrado para el departamento o macrozona seleccionado (o limpia los avisos) y guarda en configuración.");
        btnQuitarAviso.addActionListener(e -> quitarAvisoSenamhiDesdePanel());
        panel.add(btnQuitarAviso);

        lblResumenAvisoSenamhiBarra = new JLabel("Sin avisos oficiales registrados");
        lblResumenAvisoSenamhiBarra.setFont(new Font("SansSerif", Font.BOLD, 11));
        lblResumenAvisoSenamhiBarra.setForeground(new Color(90, 60, 20));
        lblResumenAvisoSenamhiBarra.setToolTipText("Estado de los avisos oficiales de SENAMHI registrados frente a la fecha seleccionada en el mapa.");
        panel.add(lblResumenAvisoSenamhiBarra);

        return panel;
    }

    private void poblarComboAmbitoSenamhi() {
        if (comboAmbitoSenamhi == null || comboTipoAlcanceSenamhi == null) {
            return;
        }
        comboAmbitoSenamhi.removeAllItems();
        boolean esMacrozona = comboTipoAlcanceSenamhi.getSelectedIndex() == 1;
        if (esMacrozona) {
            for (Macrozona m : Macrozona.values()) {
                comboAmbitoSenamhi.addItem(m.getEtiqueta());
            }
        } else {
            for (String depto : nombresDepartamentosOrdenados) {
                comboAmbitoSenamhi.addItem(depto);
            }
            if (lblDetalleNombre != null && lblDetalleNombre.getText() != null) {
                comboAmbitoSenamhi.setSelectedItem(lblDetalleNombre.getText());
            }
        }
    }

    private void guardarAvisoSenamhiDesdePanel() {
        try {
            String numero = campoNumeroAvisoSenamhi.getText().trim();
            if (numero.isEmpty()) {
                JOptionPane.showMessageDialog(this,
                        "Ingrese el número del aviso oficial de SENAMHI (por ejemplo, 245).",
                        "Número requerido", JOptionPane.WARNING_MESSAGE);
                return;
            }
            String colorStr = (String) comboNivelAvisoSenamhi.getSelectedItem();
            NivelRiesgo nivel = NivelRiesgo.desdeTexto(colorStr);
            LocalDate inicio = LocalDate.parse(campoFechaInicioSenamhi.getText().trim());
            LocalDate fin = LocalDate.parse(campoFechaFinSenamhi.getText().trim());
            if (fin.isBefore(inicio)) {
                JOptionPane.showMessageDialog(this,
                        "La fecha de fin no puede ser anterior a la fecha de inicio.",
                        "Fechas inválidas", JOptionPane.WARNING_MESSAGE);
                return;
            }

            boolean esMacrozona = comboTipoAlcanceSenamhi.getSelectedIndex() == 1;
            String ambitoSeleccionado = (String) comboAmbitoSenamhi.getSelectedItem();
            AvisoSenamhi aviso;
            if (esMacrozona) {
                Macrozona macro = Macrozona.desdeTexto(ambitoSeleccionado);
                aviso = AvisoSenamhi.porMacrozona(macro, numero, nivel, inicio, fin);
            } else {
                aviso = AvisoSenamhi.porDepartamento(ambitoSeleccionado, numero, nivel, inicio, fin);
            }

            sistema.registrarAvisoSenamhi(aviso);
            if (lblDetalleNombre != null && lblDetalleNombre.getText() != null) {
                mostrarDetalleDepartamento(lblDetalleNombre.getText(), false);
            }
            refrescarVistas();

            LocalDate fechaMapa = sistema.getFechaSeleccionada();
            String estadoVigencia = aviso.getEstadoVigenciaTexto(fechaMapa);
            JOptionPane.showMessageDialog(this,
                    "Aviso oficial de SENAMHI guardado en datos/configuracion_riesgo.properties:\n\n"
                            + "• Aviso: N° " + aviso.getNumeroAviso() + " — Nivel " + aviso.getColorSenamhi()
                            + " (" + aviso.getNivel().getEtiqueta() + ")\n"
                            + "• Ámbito: " + aviso.getAmbitoTexto() + "\n"
                            + "• Vigencia: del " + aviso.getFechaInicio() + " al " + aviso.getFechaFin() + "\n"
                            + "• Estado en la fecha del mapa (" + fechaMapa + "): " + estadoVigencia,
                    "Aviso SENAMHI Guardado", JOptionPane.INFORMATION_MESSAGE);
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this,
                    "Verifique el formato de las fechas (debe ser AAAA-MM-DD, por ejemplo 2026-11-10).\nDetalle: " + ex.getMessage(),
                    "Error en fechas del aviso", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void quitarAvisoSenamhiDesdePanel() {
        boolean esMacrozona = comboTipoAlcanceSenamhi.getSelectedIndex() == 1;
        String ambitoSeleccionado = (String) comboAmbitoSenamhi.getSelectedItem();
        boolean eliminado;
        if (esMacrozona) {
            eliminado = sistema.eliminarAvisoSenamhiMacrozona(Macrozona.desdeTexto(ambitoSeleccionado));
        } else {
            eliminado = sistema.eliminarAvisoSenamhiDepartamento(ambitoSeleccionado);
        }
        if (!eliminado && !sistema.getConfiguracionRiesgo().getAvisosSenamhi().isEmpty()) {
            int resp = JOptionPane.showConfirmDialog(this,
                    "No había un aviso específico para '" + ambitoSeleccionado + "'.\n¿Desea eliminar todos los avisos oficiales registrados?",
                    "Limpiar Avisos SENAMHI", JOptionPane.YES_NO_OPTION);
            if (resp == JOptionPane.YES_OPTION) {
                sistema.limpiarAvisosSenamhi();
                eliminado = true;
            }
        }
        if (lblDetalleNombre != null && lblDetalleNombre.getText() != null) {
            mostrarDetalleDepartamento(lblDetalleNombre.getText(), false);
        }
        refrescarVistas();
        if (eliminado) {
            JOptionPane.showMessageDialog(this,
                    "Aviso oficial de SENAMHI retirado y configuración actualizada.",
                    "Aviso Retirado", JOptionPane.INFORMATION_MESSAGE);
        }
    }

    /**
     * Configura el autocompletado interactivo al escribir en el JComboBox de los 25 departamentos,
     * manteniendo internamente la búsqueda en la TablaHash.
     */
    private void configurarAutocompletadoDepartamentos() {
        Component editorComp = comboBuscarDepto.getEditor().getEditorComponent();
        if (editorComp instanceof JTextComponent editorTexto) {
            editorTexto.setToolTipText("Escribe las primeras letras del departamento (ej. 'Piu', 'Lamb', 'Anc') y presiona Enter.");
            editorTexto.addKeyListener(new KeyAdapter() {
                @Override
                public void keyReleased(KeyEvent e) {
                    int code = e.getKeyCode();
                    if (code == KeyEvent.VK_ENTER) {
                        ejecutarBusquedaDesdeCombo();
                        return;
                    }
                    if (code == KeyEvent.VK_UP || code == KeyEvent.VK_DOWN
                            || code == KeyEvent.VK_LEFT || code == KeyEvent.VK_RIGHT
                            || code == KeyEvent.VK_ESCAPE || code == KeyEvent.VK_TAB
                            || e.isActionKey()) {
                        return;
                    }
                    if (code == KeyEvent.VK_BACK_SPACE || code == KeyEvent.VK_DELETE) {
                        return;
                    }
                    String escrito = editorTexto.getText();
                    if (escrito == null || escrito.isEmpty()) {
                        return;
                    }
                    String normEscrito = SistemaAlertaNino.normalizarTextoClave(escrito);
                    for (String candidato : nombresDepartamentosOrdenados) {
                        String normCand = SistemaAlertaNino.normalizarTextoClave(candidato);
                        if (normCand.startsWith(normEscrito)) {
                            int posCursor = escrito.length();
                            editorTexto.setText(candidato);
                            editorTexto.setCaretPosition(candidato.length());
                            editorTexto.moveCaretPosition(posCursor);
                            break;
                        }
                    }
                }
            });
        }

        comboBuscarDepto.addActionListener(e -> {
            if (actualizandoControlesProgramaticamente) {
                return;
            }
            if ("comboBoxChanged".equals(e.getActionCommand())) {
                ejecutarBusquedaDesdeCombo();
            }
        });
    }

    private void seleccionarEnComboDepartamentoSinDisparar(String nombreDepartamento) {
        if (comboBuscarDepto == null || nombreDepartamento == null) {
            return;
        }
        actualizandoControlesProgramaticamente = true;
        try {
            String norm = SistemaAlertaNino.normalizarTextoClave(nombreDepartamento);
            for (String item : nombresDepartamentosOrdenados) {
                if (SistemaAlertaNino.normalizarTextoClave(item).equals(norm)) {
                    comboBuscarDepto.setSelectedItem(item);
                    return;
                }
            }
            comboBuscarDepto.setSelectedItem(nombreDepartamento);
        } finally {
            actualizandoControlesProgramaticamente = false;
        }
    }

    /**
     * Formatea una fecha con formato claro y amigable en español:
     * ej. "Mar 10 nov 2026 · hoy", "Mié 11 nov 2026 · mañana", "Lun 09 nov 2026 · ayer".
     */
    public static String formatearFechaLegible(LocalDate fecha) {
        if (fecha == null) {
            return "-";
        }
        String diaSemana = NOMBRES_DIAS_CORTOS[fecha.getDayOfWeek().getValue() - 1];
        String mesCorto = NOMBRES_MESES_CORTOS[fecha.getMonthValue() - 1];
        String base = String.format("%s %02d %s %d", diaSemana, fecha.getDayOfMonth(), mesCorto, fecha.getYear());

        LocalDate hoy = LocalDate.now();
        long diff = ChronoUnit.DAYS.between(hoy, fecha);
        if (diff == 0) {
            return base + " · hoy";
        } else if (diff == 1) {
            return base + " · mañana";
        } else if (diff == -1) {
            return base + " · ayer";
        }
        return base;
    }

    private void desplazarFechaSeleccionada(int deltaIndices) {
        if (comboFechas == null || comboFechas.getItemCount() == 0) {
            return;
        }
        int idxActual = comboFechas.getSelectedIndex();
        int idxNuevo = idxActual + deltaIndices;
        if (idxNuevo >= 0 && idxNuevo < comboFechas.getItemCount()) {
            comboFechas.setSelectedIndex(idxNuevo);
        }
    }

    private void irAFechaDeHoy() {
        solicitarCambioDeFechaEnInterfaz(sistema.obtenerFechaHoy());
    }

    /**
     * Solicita cambiar a {@code fechaSolicitada}; si está fuera del rango de datos disponibles,
     * el sistema selecciona el día más cercano y la interfaz avisa al usuario con
     * {@code "No hay datos para esa fecha; se muestra el día más cercano: X"} en lugar de cambiarla en silencio.
     */
    private void solicitarCambioDeFechaEnInterfaz(LocalDate fechaSolicitada) {
        if (fechaSolicitada == null) {
            return;
        }
        sistema.seleccionarFecha(fechaSolicitada);
        LocalDate efectiva = sistema.getFechaSeleccionada();
        actualizandoControlesProgramaticamente = true;
        try {
            comboFechas.setSelectedItem(efectiva);
            actualizarEstadoBotonesFecha();
        } finally {
            actualizandoControlesProgramaticamente = false;
        }
        if (lblDetalleNombre != null && lblDetalleNombre.getText() != null && !lblDetalleNombre.getText().isEmpty()) {
            mostrarDetalleDepartamento(lblDetalleNombre.getText(), false);
        }
        refrescarVistas();

        String avisoFueraDeRango = sistema.getUltimoAvisoFechaFueraDeRango();
        if (avisoFueraDeRango != null && !avisoFueraDeRango.isEmpty()) {
            JOptionPane.showMessageDialog(
                    this,
                    avisoFueraDeRango,
                    "Fecha fuera del rango de datos",
                    JOptionPane.WARNING_MESSAGE
            );
        }
    }

    private void actualizarEstadoBotonesFecha() {
        if (comboFechas == null || btnDiaAnterior == null || btnDiaSiguiente == null) {
            return;
        }
        int idx = comboFechas.getSelectedIndex();
        int total = comboFechas.getItemCount();
        btnDiaAnterior.setEnabled(idx > 0);
        btnDiaSiguiente.setEnabled(idx >= 0 && idx < total - 1);
    }

    private void sincronizarComboFechas() {
        actualizandoControlesProgramaticamente = true;
        try {
            comboFechas.removeAllItems();
            ListaSimple<LocalDate> fechas = sistema.obtenerFechasDisponibles();
            Nodo<LocalDate> nodo = fechas.getCabeza();
            while (nodo != null) {
                comboFechas.addItem(nodo.getDato());
                nodo = nodo.getSiguiente();
            }
            comboFechas.setSelectedItem(sistema.getFechaSeleccionada());
            actualizarEstadoBotonesFecha();
        } finally {
            actualizandoControlesProgramaticamente = false;
        }
    }

    private void confirmarYRecalcularClimatologia() {
        int respuesta = JOptionPane.showConfirmDialog(
                this,
                "El recálculo de climatología descargará el historial 1995-2025 de Open-Meteo (ERA5)\n"
                        + "dividido en tramos de 5 años (timeout 60 s, pausa 2 s entre tramos y 5 s entre departamentos).\n\n"
                        + "• Cada departamento completado se guarda de inmediato en datos/cache_historial.\n"
                        + "• Si ya existen departamentos descargados previamente, se omitirán automáticamente\n"
                        + "  y solo se descargarán los que faltan.\n"
                        + "• Esta operación solo hace falta completarla una vez.\n\n"
                        + "¿Desea iniciar o reanudar el recálculo de climatología ahora?",
                "Confirmar Recálculo / Reanudación de Climatología",
                JOptionPane.YES_NO_OPTION,
                JOptionPane.QUESTION_MESSAGE
        );
        if (respuesta == JOptionPane.YES_OPTION) {
            iniciarDescargaConProgreso(true);
        }
    }

    private void iniciarDescargaConProgreso(boolean esClimatologia) {
        String titulo = esClimatologia
                ? "Recalculando Climatología Histórica (Open-Meteo ERA5 1995-2025)"
                : "Actualizando Pronóstico Nacional (Open-Meteo 16 días)";

        JDialog dialogoProgreso = new JDialog(this, titulo, true);
        dialogoProgreso.setSize(520, 185);
        dialogoProgreso.setLocationRelativeTo(this);
        dialogoProgreso.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
        dialogoProgreso.setLayout(new BorderLayout(10, 10));

        JLabel lblEstadoProgreso = new JLabel("Preparando conexión con Open-Meteo...", SwingConstants.CENTER);
        lblEstadoProgreso.setFont(new Font("SansSerif", Font.BOLD, 12));
        lblEstadoProgreso.setBorder(new EmptyBorder(12, 12, 0, 12));

        JProgressBar barraProgreso = new JProgressBar(0, 25);
        barraProgreso.setValue(0);
        barraProgreso.setStringPainted(true);
        barraProgreso.setString("0 de 25 completados");

        JPanel panelCentro = new JPanel(new BorderLayout(6, 6));
        panelCentro.setBorder(new EmptyBorder(4, 20, 4, 20));
        panelCentro.add(barraProgreso, BorderLayout.CENTER);

        AtomicBoolean banderaCancelado = new AtomicBoolean(false);
        JButton btnCancelar = new JButton("Cancelar");

        SwingWorker<Boolean, Object[]> worker = new SwingWorker<>() {
            @Override
            protected Boolean doInBackground() {
                ClienteHttpJava cliente = new ClienteHttpJava();
                if (esClimatologia) {
                    return sistema.recalcularClimatologiaDesdeOpenMeteo(
                            cliente,
                            (completados, total, estadoTexto) -> publish(new Object[]{completados, total, estadoTexto}),
                            () -> banderaCancelado.get() || isCancelled()
                    );
                } else {
                    return sistema.actualizarPronosticoDesdeOpenMeteo(
                            cliente,
                            (completados, total, estadoTexto) -> publish(new Object[]{completados, total, estadoTexto}),
                            () -> banderaCancelado.get() || isCancelled()
                    );
                }
            }

            @Override
            protected void process(List<Object[]> chunks) {
                Object[] ultimo = chunks.get(chunks.size() - 1);
                int completados = (Integer) ultimo[0];
                int total = (Integer) ultimo[1];
                String estadoTexto = (String) ultimo[2];
                barraProgreso.setMaximum(total);
                barraProgreso.setValue(completados);
                barraProgreso.setString(String.format("%d de %d completados", completados, total));
                lblEstadoProgreso.setText(estadoTexto);
            }

            @Override
            protected void done() {
                dialogoProgreso.dispose();
                sincronizarComboFechas();
                if (lblDetalleNombre != null && lblDetalleNombre.getText() != null) {
                    mostrarDetalleDepartamento(lblDetalleNombre.getText(), false);
                }
                refrescarVistas();

                boolean exitoCompleto = false;
                try {
                    exitoCompleto = get();
                } catch (Exception ignored) {
                }

                if (exitoCompleto) {
                    JOptionPane.showMessageDialog(VentanaPrincipal.this,
                            sistema.getUltimoMensajeEstadoDatos(),
                            "Descarga Completada (Open-Meteo)",
                            JOptionPane.INFORMATION_MESSAGE);
                } else {
                    DescargadorDatos.ResultadoDescargaClimatologia res = sistema.getUltimoResultadoClimatologia();
                    String tituloAviso = (res != null && res.isDetenidoPorLimite429())
                            ? "Límite de Uso del Servidor (HTTP 429)"
                            : "Aviso en Descarga de Open-Meteo";
                    JOptionPane.showMessageDialog(VentanaPrincipal.this,
                            sistema.getUltimoMensajeEstadoDatos(),
                            tituloAviso,
                            JOptionPane.WARNING_MESSAGE);
                }
            }
        };

        btnCancelar.addActionListener(e -> {
            banderaCancelado.set(true);
            btnCancelar.setEnabled(false);
            lblEstadoProgreso.setText("Cancelando descarga (lo ya descargado queda guardado)...");
            worker.cancel(true);
        });

        JPanel panelSur = new JPanel(new FlowLayout(FlowLayout.CENTER));
        panelSur.add(btnCancelar);

        dialogoProgreso.add(lblEstadoProgreso, BorderLayout.NORTH);
        dialogoProgreso.add(panelCentro, BorderLayout.CENTER);
        dialogoProgreso.add(panelSur, BorderLayout.SOUTH);

        worker.execute();
        dialogoProgreso.setVisible(true);
    }

    private JPanel construirPestanaMapa() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(new EmptyBorder(6, 6, 6, 6));

        panelMapa = new PanelMapaPeru(sistema, nombreDepto -> {
            seleccionarEnComboDepartamentoSinDisparar(nombreDepto);
            mostrarDetalleDepartamento(nombreDepto, true);
            refrescarVistas();
        });

        JPanel panelLateralDetalle = construirPanelLateralDetalle();

        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, panelMapa, panelLateralDetalle);
        splitPane.setResizeWeight(0.56);
        splitPane.setDividerLocation(740);
        panel.add(splitPane, BorderLayout.CENTER);

        return panel;
    }

    /**
     * Construye el Panel de Detalle Entendible:
     * 1) Nivel de riesgo en grande con ícono y texto (🟢 BAJO / 🟡 MEDIO / 🟠 ALTO / 🔴 CRÍTICO).
     * 2) Aviso "Nivel limitado por piso absoluto de lluvia" cuando corresponda.
     * 3) Frase en lenguaje natural generada a partir de los datos ("Se estiman...").
     * 4) Sección "Qué hacer" con viñetas sencillas.
     * 5) Dos barras visuales de comparación (Lluvia de hoy vs normal/P90/P95 del mes, y Temp. máx. vs media del mes).
     * 6) Indicadores con etiquetas en español claro (sin jerga técnica).
     * 7) Bloque desplegable "Ver detalles técnicos" cerrado por defecto con la fórmula y puntajes.
     * 8) Tabla de evolución diaria con columnas Fecha, Lluvia (mm), Lluvia 3 días (mm), Temp. máx. (°C), Riesgo (color+texto) y Confianza.
     */
    private JPanel construirPanelLateralDetalle() {
        JPanel contenedor = new JPanel(new BorderLayout(6, 6));
        contenedor.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(new Color(150, 160, 175)),
                "Situación del Departamento Seleccionado",
                TitledBorder.LEFT, TitledBorder.TOP,
                new Font("SansSerif", Font.BOLD, 13), new Color(25, 50, 80)
        ));
        contenedor.setPreferredSize(new Dimension(560, 680));

        JPanel panelSuperiorScrollable = new JPanel();
        panelSuperiorScrollable.setLayout(new BoxLayout(panelSuperiorScrollable, BoxLayout.Y_AXIS));
        panelSuperiorScrollable.setBorder(new EmptyBorder(6, 8, 6, 8));

        // Encabezado de departamento y capital
        JPanel panelCabecera = new JPanel(new GridLayout(2, 1, 2, 2));
        panelCabecera.setOpaque(false);
        panelCabecera.setAlignmentX(Component.LEFT_ALIGNMENT);

        lblDetalleNombre = new JLabel("Seleccione un departamento");
        lblDetalleNombre.setFont(new Font("SansSerif", Font.BOLD, 19));
        lblDetalleNombre.setForeground(new Color(13, 71, 161));

        lblDetalleSubtituloZona = new JLabel("Punto de referencia (capital): - | Región: -");
        lblDetalleSubtituloZona.setFont(new Font("SansSerif", Font.PLAIN, 12));
        lblDetalleSubtituloZona.setForeground(new Color(70, 80, 90));

        panelCabecera.add(lblDetalleNombre);
        panelCabecera.add(lblDetalleSubtituloZona);
        panelSuperiorScrollable.add(panelCabecera);
        panelSuperiorScrollable.add(Box.createVerticalStrut(6));

        // Cartel grande con ícono + texto del nivel de riesgo
        lblDetalleNivelGrande = new JLabel("⚪ NIVEL: -", SwingConstants.CENTER);
        lblDetalleNivelGrande.setOpaque(true);
        lblDetalleNivelGrande.setFont(new Font("SansSerif", Font.BOLD, 16));
        lblDetalleNivelGrande.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(90, 90, 90), 1),
                new EmptyBorder(7, 10, 7, 10)
        ));
        lblDetalleNivelGrande.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        lblDetalleNivelGrande.setAlignmentX(Component.LEFT_ALIGNMENT);
        lblDetalleNivelGrande.setToolTipText("Nivel de riesgo estimado para la fecha seleccionada (máximo entre el nivel calculado y el aviso oficial vigente de SENAMHI).");
        panelSuperiorScrollable.add(lblDetalleNivelGrande);

        // Línea de Aviso Meteorológico Oficial SENAMHI (vigente o vencido) y nivel calculado aparte
        lblDetalleAvisoSenamhi = new JLabel("", SwingConstants.CENTER);
        lblDetalleAvisoSenamhi.setFont(new Font("SansSerif", Font.BOLD, 12));
        lblDetalleAvisoSenamhi.setForeground(new Color(140, 50, 0));
        lblDetalleAvisoSenamhi.setBorder(new EmptyBorder(3, 4, 1, 4));
        lblDetalleAvisoSenamhi.setAlignmentX(Component.LEFT_ALIGNMENT);
        lblDetalleAvisoSenamhi.setVisible(false);
        panelSuperiorScrollable.add(lblDetalleAvisoSenamhi);

        lblDetalleNivelCalculadoSistema = new JLabel("", SwingConstants.CENTER);
        lblDetalleNivelCalculadoSistema.setFont(new Font("SansSerif", Font.PLAIN, 12));
        lblDetalleNivelCalculadoSistema.setForeground(new Color(45, 60, 75));
        lblDetalleNivelCalculadoSistema.setBorder(new EmptyBorder(1, 4, 2, 4));
        lblDetalleNivelCalculadoSistema.setAlignmentX(Component.LEFT_ALIGNMENT);
        lblDetalleNivelCalculadoSistema.setVisible(false);
        panelSuperiorScrollable.add(lblDetalleNivelCalculadoSistema);

        // Advertencia visible cuando el modelo da BAJO pero hay un aviso oficial naranja o rojo
        lblAdvertenciaDiscrepanciaSenamhi = new JLabel("", SwingConstants.CENTER);
        lblAdvertenciaDiscrepanciaSenamhi.setOpaque(true);
        lblAdvertenciaDiscrepanciaSenamhi.setBackground(new Color(255, 235, 238));
        lblAdvertenciaDiscrepanciaSenamhi.setForeground(new Color(183, 28, 28));
        lblAdvertenciaDiscrepanciaSenamhi.setFont(new Font("SansSerif", Font.BOLD, 11));
        lblAdvertenciaDiscrepanciaSenamhi.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(211, 47, 47), 1),
                new EmptyBorder(5, 6, 5, 6)
        ));
        lblAdvertenciaDiscrepanciaSenamhi.setAlignmentX(Component.LEFT_ALIGNMENT);
        lblAdvertenciaDiscrepanciaSenamhi.setVisible(false);
        panelSuperiorScrollable.add(lblAdvertenciaDiscrepanciaSenamhi);

        lblDetalleLimitacionPiso = new JLabel("", SwingConstants.CENTER);
        lblDetalleLimitacionPiso.setFont(new Font("SansSerif", Font.BOLD, 12));
        lblDetalleLimitacionPiso.setForeground(new Color(183, 28, 28));
        lblDetalleLimitacionPiso.setBorder(new EmptyBorder(3, 4, 2, 4));
        lblDetalleLimitacionPiso.setAlignmentX(Component.LEFT_ALIGNMENT);
        lblDetalleLimitacionPiso.setVisible(false);
        panelSuperiorScrollable.add(lblDetalleLimitacionPiso);
        panelSuperiorScrollable.add(Box.createVerticalStrut(5));

        // Frase en lenguaje natural generada desde los datos
        txtExplicacionNatural = new JTextArea(3, 32);
        txtExplicacionNatural.setEditable(false);
        txtExplicacionNatural.setLineWrap(true);
        txtExplicacionNatural.setWrapStyleWord(true);
        txtExplicacionNatural.setFont(new Font("SansSerif", Font.PLAIN, 12));
        txtExplicacionNatural.setBackground(new Color(240, 246, 252));
        txtExplicacionNatural.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(190, 210, 230)),
                new EmptyBorder(6, 8, 6, 8)
        ));
        txtExplicacionNatural.setAlignmentX(Component.LEFT_ALIGNMENT);
        txtExplicacionNatural.setToolTipText("Resumen en lenguaje sencillo que compara el pronóstico del día frente a lo normal del mes en esta zona.");
        panelSuperiorScrollable.add(txtExplicacionNatural);
        panelSuperiorScrollable.add(Box.createVerticalStrut(6));

        // Sección "Qué hacer" con viñetas
        JPanel panelQueHacer = new JPanel(new BorderLayout());
        panelQueHacer.setAlignmentX(Component.LEFT_ALIGNMENT);
        panelQueHacer.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(new Color(180, 195, 205)),
                "Qué hacer (Recomendaciones de prevención)",
                TitledBorder.LEFT, TitledBorder.TOP,
                new Font("SansSerif", Font.BOLD, 12), new Color(25, 55, 85)
        ));
        txtRecomendacionQueHacer = new JTextArea(3, 32);
        txtRecomendacionQueHacer.setEditable(false);
        txtRecomendacionQueHacer.setLineWrap(true);
        txtRecomendacionQueHacer.setWrapStyleWord(true);
        txtRecomendacionQueHacer.setFont(new Font("SansSerif", Font.PLAIN, 12));
        txtRecomendacionQueHacer.setBackground(new Color(252, 252, 247));
        txtRecomendacionQueHacer.setBorder(new EmptyBorder(4, 6, 4, 6));
        panelQueHacer.add(txtRecomendacionQueHacer, BorderLayout.CENTER);
        panelSuperiorScrollable.add(panelQueHacer);
        panelSuperiorScrollable.add(Box.createVerticalStrut(6));

        // Dos barras visuales de comparación: Lluvia vs Normal/P90/P95 y Temperatura máx. vs Media del mes
        JPanel panelBarras = new JPanel(new GridLayout(2, 1, 4, 5));
        panelBarras.setAlignmentX(Component.LEFT_ALIGNMENT);
        panelBarras.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(new Color(180, 195, 205)),
                "Comparación visual frente a lo normal del mes",
                TitledBorder.LEFT, TitledBorder.TOP,
                new Font("SansSerif", Font.BOLD, 12), new Color(25, 55, 85)
        ));
        barraComparacionLluvia = new BarraComparacionLluvia();
        barraComparacionLluvia.setToolTipText("Compara la lluvia estimada en 24 h con el promedio normal del mes, el umbral muy lluvioso (P90) y el umbral extremo (P95).");
        barraComparacionTemperatura = new BarraComparacionTemperatura();
        barraComparacionTemperatura.setToolTipText("Compara la temperatura máxima estimada del día con la temperatura máxima promedio del mes en esta zona.");
        panelBarras.add(barraComparacionLluvia);
        panelBarras.add(barraComparacionTemperatura);
        panelSuperiorScrollable.add(panelBarras);
        panelSuperiorScrollable.add(Box.createVerticalStrut(6));

        // Resumen con etiquetas claras (sin jerga técnica)
        JPanel panelResumenClaro = new JPanel(new GridLayout(0, 1, 2, 2));
        panelResumenClaro.setAlignmentX(Component.LEFT_ALIGNMENT);
        panelResumenClaro.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(210, 218, 226)),
                new EmptyBorder(5, 8, 5, 8)
        ));
        panelResumenClaro.setBackground(Color.WHITE);

        lblLluvia24hClaro = new JLabel("Lluvia en 24 horas: -");
        lblCategoriaSenamhiClaro = new JLabel("Categoría de lluvia (SENAMHI): -");
        lblCategoriaSenamhiClaro.setFont(new Font("SansSerif", Font.BOLD, 12));
        lblCategoriaSenamhiClaro.setForeground(new Color(13, 71, 161));
        lblUmbralesDeptoClaro = new JLabel("Umbrales del departamento (mm): -");
        lblUmbralesDeptoClaro.setFont(new Font("SansSerif", Font.PLAIN, 11));
        lblUmbralesDeptoClaro.setForeground(new Color(60, 72, 84));
        lblPisosRegionalesClaro = new JLabel("Pisos absolutos regionales (mm): -");
        lblPisosRegionalesClaro.setFont(new Font("SansSerif", Font.PLAIN, 11));
        lblPisosRegionalesClaro.setForeground(new Color(60, 72, 84));
        lblLluvia3DiasClaro = new JLabel("Lluvia acumulada en 3 días: -");
        lblTempMaxClaro = new JLabel("Temperatura máxima: -");
        lblIndiceRiesgoClaro = new JLabel("Índice de riesgo (0 a 100): -");
        lblIndiceRiesgoClaro.setFont(new Font("SansSerif", Font.BOLD, 12));
        lblEstadoAlertaClaro = new JLabel("Estado de atención: -");
        lblEstadoAlertaClaro.setFont(new Font("SansSerif", Font.BOLD, 12));

        panelResumenClaro.add(lblLluvia24hClaro);
        panelResumenClaro.add(lblCategoriaSenamhiClaro);
        panelResumenClaro.add(lblUmbralesDeptoClaro);
        panelResumenClaro.add(lblPisosRegionalesClaro);
        panelResumenClaro.add(lblLluvia3DiasClaro);
        panelResumenClaro.add(lblTempMaxClaro);
        panelResumenClaro.add(lblIndiceRiesgoClaro);
        panelResumenClaro.add(lblEstadoAlertaClaro);
        panelSuperiorScrollable.add(panelResumenClaro);
        panelSuperiorScrollable.add(Box.createVerticalStrut(5));

        // Bloque desplegable "Ver detalles técnicos" (cerrado por defecto)
        btnToggleDetallesTecnicos = new JButton("▶ Ver detalles técnicos (fórmula y puntajes)");
        btnToggleDetallesTecnicos.setFont(new Font("SansSerif", Font.BOLD, 11));
        btnToggleDetallesTecnicos.setAlignmentX(Component.LEFT_ALIGNMENT);
        btnToggleDetallesTecnicos.setToolTipText("Muestra u oculta la fórmula matemática del índice R, los puntajes P24, P72, AnomT y los percentiles climatológicos.");

        panelDetallesTecnicos = new JPanel(new GridLayout(0, 1, 2, 2));
        panelDetallesTecnicos.setAlignmentX(Component.LEFT_ALIGNMENT);
        panelDetallesTecnicos.setBackground(new Color(245, 247, 250));
        panelDetallesTecnicos.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(176, 190, 197)),
                new EmptyBorder(6, 8, 6, 8)
        ));
        panelDetallesTecnicos.setVisible(false); // Cerrado por defecto

        lblTecnicoFormula = new JLabel("Fórmula: -");
        lblTecnicoFormula.setFont(new Font("Monospaced", Font.BOLD, 11));
        lblTecnicoPuntajes = new JLabel("Puntajes normalizados: -");
        lblTecnicoPuntajes.setFont(new Font("SansSerif", Font.PLAIN, 11));
        lblTecnicoClimatologia = new JLabel("Climatología histórica (1995-2025): -");
        lblTecnicoClimatologia.setFont(new Font("SansSerif", Font.PLAIN, 11));
        lblTecnicoCoordenadas = new JLabel("Coordenadas y estado ENFEN: -");
        lblTecnicoCoordenadas.setFont(new Font("SansSerif", Font.PLAIN, 11));

        panelDetallesTecnicos.add(lblTecnicoFormula);
        panelDetallesTecnicos.add(lblTecnicoPuntajes);
        panelDetallesTecnicos.add(lblTecnicoClimatologia);
        panelDetallesTecnicos.add(lblTecnicoCoordenadas);

        btnToggleDetallesTecnicos.addActionListener(e -> {
            boolean mostrar = !panelDetallesTecnicos.isVisible();
            panelDetallesTecnicos.setVisible(mostrar);
            btnToggleDetallesTecnicos.setText(mostrar
                    ? "▼ Ocultar detalles técnicos (fórmula y puntajes)"
                    : "▶ Ver detalles técnicos (fórmula y puntajes)");
            panelSuperiorScrollable.revalidate();
            panelSuperiorScrollable.repaint();
        });

        panelSuperiorScrollable.add(btnToggleDetallesTecnicos);
        panelSuperiorScrollable.add(panelDetallesTecnicos);

        // Tabla de evolución diaria con las 6 columnas solicitadas
        String[] colSerie = {
                "Fecha", "Lluvia (mm)", "Lluvia 3 días (mm)", "Temp. máx. (°C)", "Riesgo", "Confianza"
        };
        modeloTablaSerieDepto = new DefaultTableModel(colSerie, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        JTable tablaSerie = new JTable(modeloTablaSerieDepto);
        tablaSerie.setRowHeight(23);
        tablaSerie.setToolTipText("Evolución diaria del departamento con lluvia en 24 h, lluvia acumulada en 3 días, temperatura máxima, nivel de riesgo y nivel de confianza del dato.");
        // Renderizador con color y texto para la columna "Riesgo" (índice 4)
        tablaSerie.getColumnModel().getColumn(4).setCellRenderer(new RenderizadorCeldaRiesgo());

        JScrollPane scrollSerie = new JScrollPane(tablaSerie);
        scrollSerie.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(new Color(180, 195, 205)),
                "Evolución diaria del departamento",
                TitledBorder.LEFT, TitledBorder.TOP,
                new Font("SansSerif", Font.BOLD, 12), new Color(25, 55, 85)
        ));
        scrollSerie.setPreferredSize(new Dimension(520, 190));

        JScrollPane scrollArriba = new JScrollPane(panelSuperiorScrollable);
        scrollArriba.setBorder(null);
        scrollArriba.getVerticalScrollBar().setUnitIncrement(14);

        JSplitPane splitVerticalDetalle = new JSplitPane(JSplitPane.VERTICAL_SPLIT, scrollArriba, scrollSerie);
        splitVerticalDetalle.setResizeWeight(0.66);
        splitVerticalDetalle.setDividerLocation(465);
        splitVerticalDetalle.setBorder(null);

        contenedor.add(splitVerticalDetalle, BorderLayout.CENTER);
        return contenedor;
    }

    /**
     * Renderizador de celda para mostrar la columna "Riesgo" con su color oficial e ícono + texto.
     */
    private static class RenderizadorCeldaRiesgo extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                                                       boolean isSelected, boolean hasFocus,
                                                       int row, int column) {
            Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            setHorizontalAlignment(SwingConstants.CENTER);
            setFont(getFont().deriveFont(Font.BOLD));
            String txt = (value != null) ? value.toString().toUpperCase() : "";
            if (txt.contains("CRÍTICO") || txt.contains("CRITICO")) {
                c.setBackground(PanelMapaPeru.COLOR_CRITICO);
                c.setForeground(Color.WHITE);
            } else if (txt.contains("ALTO")) {
                c.setBackground(PanelMapaPeru.COLOR_ALTO);
                c.setForeground(Color.WHITE);
            } else if (txt.contains("MEDIO")) {
                c.setBackground(PanelMapaPeru.COLOR_MEDIO);
                c.setForeground(Color.BLACK);
            } else if (txt.contains("BAJO")) {
                c.setBackground(PanelMapaPeru.COLOR_BAJO);
                c.setForeground(Color.WHITE);
            } else {
                c.setBackground(Color.LIGHT_GRAY);
                c.setForeground(Color.BLACK);
            }
            return c;
        }
    }

    /**
     * Barra visual de comparación 1: Lluvia estimada de hoy frente a lo normal del mes
     * (Media mensual, Muy lluvioso P90 y Extremo P95).
     */
    private static class BarraComparacionLluvia extends JPanel {
        private double lluviaHoy = 0.0;
        private double mediaMes = 5.0;
        private double p90Mes = 15.0;
        private double p95Mes = 25.0;

        BarraComparacionLluvia() {
            setPreferredSize(new Dimension(460, 54));
            setBackground(Color.WHITE);
        }

        void actualizarDatos(double lluviaHoy, double mediaMes, double p90Mes, double p95Mes) {
            this.lluviaHoy = Math.max(0.0, lluviaHoy);
            this.mediaMes = Math.max(0.0, mediaMes);
            this.p90Mes = Math.max(this.mediaMes + 0.1, p90Mes);
            this.p95Mes = Math.max(this.p90Mes + 0.1, p95Mes);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            int w = getWidth();
            int margenX = 10;
            int anchoBarra = Math.max(80, w - 2 * margenX);
            int yBarra = 20;
            int altoBarra = 14;

            double escalaMax = Math.max(10.0, Math.max(p95Mes * 1.25, lluviaHoy * 1.15));

            // Título superior de la barra
            g2.setFont(new Font("SansSerif", Font.BOLD, 11));
            g2.setColor(new Color(25, 45, 70));
            g2.drawString(String.format("Lluvia en 24 h: %.1f mm", lluviaHoy), margenX, 14);

            // Fondo de la pista
            g2.setColor(new Color(236, 240, 244));
            g2.fillRoundRect(margenX, yBarra, anchoBarra, altoBarra, 6, 6);

            // Relleno proporcional de la lluvia de hoy
            int anchoHoy = (int) Math.round(Math.min(1.0, lluviaHoy / escalaMax) * anchoBarra);
            Color colorBarra;
            if (lluviaHoy >= p95Mes) {
                colorBarra = PanelMapaPeru.COLOR_CRITICO;
            } else if (lluviaHoy >= p90Mes) {
                colorBarra = PanelMapaPeru.COLOR_ALTO;
            } else if (lluviaHoy > mediaMes * 1.2) {
                colorBarra = new Color(30, 136, 229);
            } else {
                colorBarra = PanelMapaPeru.COLOR_BAJO;
            }
            g2.setColor(colorBarra);
            if (anchoHoy > 0) {
                g2.fillRoundRect(margenX, yBarra, Math.max(4, anchoHoy), altoBarra, 6, 6);
            }

            g2.setColor(new Color(140, 155, 165));
            g2.drawRoundRect(margenX, yBarra, anchoBarra, altoBarra, 6, 6);

            // Marcas verticales de referencia: Normal (Media), Muy lluvioso (P90), Extremo (P95)
            dibujarMarcaReferencia(g2, margenX, anchoBarra, yBarra, altoBarra, mediaMes, escalaMax,
                    new Color(46, 125, 50), String.format("Normal %.1f", mediaMes), true);
            dibujarMarcaReferencia(g2, margenX, anchoBarra, yBarra, altoBarra, p90Mes, escalaMax,
                    new Color(230, 81, 0), String.format("Muy lluvioso %.1f", p90Mes), false);
            dibujarMarcaReferencia(g2, margenX, anchoBarra, yBarra, altoBarra, p95Mes, escalaMax,
                    new Color(183, 28, 28), String.format("Extremo %.1f mm", p95Mes), true);

            g2.dispose();
        }

        private void dibujarMarcaReferencia(Graphics2D g2, int margenX, int anchoBarra, int yBarra, int altoBarra,
                                            double valor, double escalaMax, Color color, String etiqueta, boolean textoAbajo) {
            int x = margenX + (int) Math.round(Math.min(1.0, valor / escalaMax) * anchoBarra);
            g2.setColor(color);
            g2.setStroke(new BasicStroke(1.8f));
            g2.drawLine(x, yBarra - 2, x, yBarra + altoBarra + 3);

            g2.setFont(new Font("SansSerif", Font.PLAIN, 10));
            FontMetrics fm = g2.getFontMetrics();
            int tw = fm.stringWidth(etiqueta);
            int tx = Math.max(margenX, Math.min(margenX + anchoBarra - tw, x - tw / 2));
            int ty = textoAbajo ? (yBarra + altoBarra + 13) : 14;
            g2.drawString(etiqueta, tx, ty);
        }
    }

    /**
     * Barra visual de comparación 2: Temperatura máxima del día frente a la temperatura media del mes.
     */
    private static class BarraComparacionTemperatura extends JPanel {
        private double tempHoy = 24.0;
        private double tempMediaMes = 23.0;

        BarraComparacionTemperatura() {
            setPreferredSize(new Dimension(460, 50));
            setBackground(Color.WHITE);
        }

        void actualizarDatos(double tempHoy, double tempMediaMes) {
            this.tempHoy = tempHoy;
            this.tempMediaMes = tempMediaMes;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

            int w = getWidth();
            int margenX = 10;
            int anchoBarra = Math.max(80, w - 2 * margenX);
            int yBarra = 19;
            int altoBarra = 13;

            double minEscala = Math.min(5.0, Math.min(tempHoy, tempMediaMes) - 4.0);
            double maxEscala = Math.max(40.0, Math.max(tempHoy, tempMediaMes) + 4.0);
            double rango = Math.max(1.0, maxEscala - minEscala);

            double diff = tempHoy - tempMediaMes;
            String signo = (diff >= 0) ? "+" : "";
            g2.setFont(new Font("SansSerif", Font.BOLD, 11));
            g2.setColor(new Color(25, 45, 70));
            g2.drawString(String.format("Temperatura máxima: %.1f °C (%s%.1f °C frente a lo normal)",
                    tempHoy, signo, diff), margenX, 14);

            g2.setColor(new Color(236, 240, 244));
            g2.fillRoundRect(margenX, yBarra, anchoBarra, altoBarra, 6, 6);

            int anchoHoy = (int) Math.round(Math.max(0.0, Math.min(1.0, (tempHoy - minEscala) / rango)) * anchoBarra);
            Color colorTemp = PanelMapaPeru.obtenerColorContinuoTemperatura(tempHoy);
            g2.setColor(colorTemp);
            if (anchoHoy > 0) {
                g2.fillRoundRect(margenX, yBarra, Math.max(4, anchoHoy), altoBarra, 6, 6);
            }

            g2.setColor(new Color(140, 155, 165));
            g2.drawRoundRect(margenX, yBarra, anchoBarra, altoBarra, 6, 6);

            // Marca de la media mensual
            int xMedia = margenX + (int) Math.round(Math.max(0.0, Math.min(1.0, (tempMediaMes - minEscala) / rango)) * anchoBarra);
            g2.setColor(new Color(20, 40, 90));
            g2.setStroke(new BasicStroke(2.0f));
            g2.drawLine(xMedia, yBarra - 2, xMedia, yBarra + altoBarra + 3);

            g2.setFont(new Font("SansSerif", Font.BOLD, 10));
            String etiqMedia = String.format("Normal del mes: %.1f °C", tempMediaMes);
            FontMetrics fm = g2.getFontMetrics();
            int tw = fm.stringWidth(etiqMedia);
            int tx = Math.max(margenX, Math.min(margenX + anchoBarra - tw, xMedia - tw / 2));
            g2.drawString(etiqMedia, tx, yBarra + altoBarra + 13);

            g2.dispose();
        }
    }

    private JPanel construirPestanaAlertas() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(new EmptyBorder(8, 8, 8, 8));

        JPanel panelCola = new JPanel(new BorderLayout(6, 6));
        panelCola.setBorder(BorderFactory.createTitledBorder(
                "Alertas Activas Priorizadas (Críticas primero — Filtradas por la Región seleccionada arriba)"
        ));

        JPanel barraAccionesCola = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 4));
        lblResumenColaAlertas = new JLabel("Alertas activas: 0");
        lblResumenColaAlertas.setFont(new Font("SansSerif", Font.BOLD, 12));

        JButton btnAtenderAlerta = new JButton("Atender alerta más urgente");
        btnAtenderAlerta.setBackground(new Color(211, 47, 47));
        btnAtenderAlerta.setForeground(Color.WHITE);
        btnAtenderAlerta.setFont(new Font("SansSerif", Font.BOLD, 12));
        btnAtenderAlerta.setToolTipText("Extrae y atiende el departamento con mayor prioridad de riesgo en este momento.");
        btnAtenderAlerta.addActionListener(e -> ejecutarAtenderAlertaCritica());

        JButton btnRestaurarCola = new JButton("Restaurar alertas de la fecha");
        btnRestaurarCola.setToolTipText("Vuelve a evaluar y poblar todas las alertas activas para la fecha seleccionada.");
        btnRestaurarCola.addActionListener(e -> {
            sistema.recalcularColaAlertas();
            refrescarVistas();
        });

        barraAccionesCola.add(lblResumenColaAlertas);
        barraAccionesCola.add(btnAtenderAlerta);
        barraAccionesCola.add(btnRestaurarCola);
        panelCola.add(barraAccionesCola, BorderLayout.NORTH);

        String[] columnasAlertas = {
                "Prioridad", "Nivel de riesgo", "Índice (0-100)", "Departamento", "Región",
                "Fecha", "Lluvia en 24 h", "Lluvia 3 días", "Temperatura máx.", "Qué hacer"
        };
        modeloTablaAlertas = new DefaultTableModel(columnasAlertas, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        JTable tablaAlertas = new JTable(modeloTablaAlertas);
        tablaAlertas.setRowHeight(24);
        tablaAlertas.setToolTipText("Lista de departamentos con alerta activa ordenados desde el más urgente hasta el menos urgente.");
        tablaAlertas.getColumnModel().getColumn(1).setCellRenderer(new RenderizadorCeldaRiesgo());
        panelCola.add(new JScrollPane(tablaAlertas), BorderLayout.CENTER);

        JPanel panelBst = new JPanel(new BorderLayout(6, 6));
        panelBst.setBorder(BorderFactory.createTitledBorder(
                "Buscador de días muy lluviosos (registros con lluvia mayor o igual a un valor en mm)"
        ));
        panelBst.setPreferredSize(new Dimension(1000, 230));

        JPanel barraBst = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        barraBst.add(new JLabel("Mostrar días con lluvia en 24 horas mayor o igual a (mm):"));
        campoUmbralMmBst = new JTextField("40.0", 7);
        campoUmbralMmBst.setToolTipText("Escribe una cantidad en milímetros (ej. 40.0) para buscar todos los días que superen esa lluvia.");
        JButton btnConsultarBst = new JButton("Buscar días lluviosos");
        btnConsultarBst.setToolTipText("Realiza una búsqueda de rango en el Árbol Binario de Búsqueda (ArbolBST) en O(log n + k).");
        btnConsultarBst.addActionListener(e -> ejecutarConsultaRangoBst());
        barraBst.add(campoUmbralMmBst);
        barraBst.add(btnConsultarBst);
        panelBst.add(barraBst, BorderLayout.NORTH);

        String[] colBst = {"Fecha", "Departamento", "Lluvia en 24 h (mm)", "Temperatura máx. (°C)", "Temperatura mín. (°C)", "Fuente"};
        modeloTablaBst = new DefaultTableModel(colBst, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        JTable tablaBst = new JTable(modeloTablaBst);
        tablaBst.setRowHeight(22);
        panelBst.add(new JScrollPane(tablaBst), BorderLayout.CENTER);

        JSplitPane splitAlertas = new JSplitPane(JSplitPane.VERTICAL_SPLIT, panelCola, panelBst);
        splitAlertas.setResizeWeight(0.65);
        splitAlertas.setDividerLocation(420);
        panel.add(splitAlertas, BorderLayout.CENTER);

        return panel;
    }

    private JPanel construirPestanaHistorial() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(new EmptyBorder(8, 8, 8, 8));

        JPanel barraSuperior = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 6));
        lblEstadoPilaHistorial = new JLabel("Consultas registradas: 0");
        lblEstadoPilaHistorial.setFont(new Font("SansSerif", Font.BOLD, 13));

        JButton btnDeshacer = new JButton("Deshacer última acción");
        btnDeshacer.setFont(new Font("SansSerif", Font.BOLD, 12));
        btnDeshacer.setToolTipText("Retira la última consulta realizada del historial (operación desapilar en O(1)).");
        btnDeshacer.addActionListener(e -> {
            ConsultaHistorial deshecha = sistema.deshacerUltimaConsulta();
            if (deshecha == null) {
                JOptionPane.showMessageDialog(this,
                        "El historial está vacío. No hay acciones recientes para deshacer.",
                        "Historial Vacío", JOptionPane.INFORMATION_MESSAGE);
            } else {
                JOptionPane.showMessageDialog(this,
                        "Se deshizo la última acción registrada:\n\n" + deshecha,
                        "Acción Deshecha", JOptionPane.INFORMATION_MESSAGE);
                refrescarVistas();
            }
        });

        barraSuperior.add(lblEstadoPilaHistorial);
        barraSuperior.add(btnDeshacer);
        panel.add(barraSuperior, BorderLayout.NORTH);

        String[] colHistorial = {"Orden (1 = más reciente)", "Fecha y hora", "Acción realizada", "Detalle buscado", "Resultado"};
        modeloTablaHistorial = new DefaultTableModel(colHistorial, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        JTable tablaHistorial = new JTable(modeloTablaHistorial);
        tablaHistorial.setRowHeight(24);
        tablaHistorial.setToolTipText("Historial cronológico inverso donde la acción más reciente aparece siempre primera.");
        JScrollPane scrollHistorial = new JScrollPane(tablaHistorial);
        scrollHistorial.setBorder(BorderFactory.createTitledBorder(
                "Historial de Consultas del Usuario (Última consulta primero)"
        ));
        panel.add(scrollHistorial, BorderLayout.CENTER);

        return panel;
    }

    /**
     * Construye la 4ta pestaña "Estructuras de Datos" pensada específicamente para la
     * sustentación académica: muestra en vivo el estado de cada estructura genérica propia
     * implementada en el paquete {@code estructuras} y explica su función y complejidad Big O.
     */
    private JPanel construirPestanaEstructurasDatos() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(new EmptyBorder(10, 10, 10, 10));

        JPanel barraSuperior = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 4));
        JLabel lblIntro = new JLabel(
                "Panel de Sustentación Académica — Estado en vivo de las estructuras de datos propias (sin java.util collections)"
        );
        lblIntro.setFont(new Font("SansSerif", Font.BOLD, 13));
        lblIntro.setForeground(new Color(13, 71, 161));

        JButton btnRefrescarEstructuras = new JButton("Actualizar métricas en vivo");
        btnRefrescarEstructuras.setToolTipText("Refresca los contadores, topes, mínimos, máximos y recorridos de todas las estructuras propias.");
        btnRefrescarEstructuras.addActionListener(e -> actualizarPestanaEstructurasDatos());

        barraSuperior.add(lblIntro);
        barraSuperior.add(btnRefrescarEstructuras);
        panel.add(barraSuperior, BorderLayout.NORTH);

        // Cuadrícula con las 4 primeras estructuras arriba y el ArbolGeneral abajo
        JPanel gridTarjetas = new JPanel(new GridLayout(2, 2, 10, 10));

        // 1. Tarjeta ColaPrioridad<Alerta> (Montículo Binario Max-Heap)
        JPanel cardCola = crearTarjetaEstructura(
                "1. ColaPrioridad<Alerta> (Montículo Binario Max-Heap con nodos)",
                "Qué hace: Ordena las alertas activas (niveles >= mínimo) para atender siempre la más crítica primero.",
                "Complejidad: insertar O(log n) · extraerMaximo O(log n) · verMaximo O(1)"
        );
        lblVivoColaTamano = new JLabel("Alertas en el montículo: -");
        lblVivoColaTamano.setFont(new Font("SansSerif", Font.BOLD, 12));
        lblVivoColaRaiz = new JLabel("Elemento en la raíz (saldría primero): -");
        lblVivoColaRaiz.setFont(new Font("SansSerif", Font.PLAIN, 12));
        cardCola.add(lblVivoColaTamano);
        cardCola.add(lblVivoColaRaiz);
        gridTarjetas.add(cardCola);

        // 2. Tarjeta Pila<ConsultaHistorial> (LIFO)
        JPanel cardPila = crearTarjetaEstructura(
                "2. Pila<ConsultaHistorial> (Estructura LIFO con nodos enlazados)",
                "Qué hace: Almacena el historial de acciones del usuario para poder deshacer (undo) la última consulta.",
                "Complejidad: apilar O(1) · desapilar O(1) · verCima O(1)"
        );
        lblVivoPilaTamano = new JLabel("Consultas apiladas en el historial: -");
        lblVivoPilaTamano.setFont(new Font("SansSerif", Font.BOLD, 12));
        lblVivoPilaTope = new JLabel("Elemento en el tope (última consulta): -");
        lblVivoPilaTope.setFont(new Font("SansSerif", Font.PLAIN, 12));
        cardPila.add(lblVivoPilaTamano);
        cardPila.add(lblVivoPilaTope);
        gridTarjetas.add(cardPila);

        // 3. Tarjeta ArbolBST<ClimaDiario>
        JPanel cardBst = crearTarjetaEstructura(
                "3. ArbolBST<ClimaDiario> (Árbol Binario de Búsqueda por lluvia mm)",
                "Qué hace: Indexa los pronósticos y registros diarios por precipitación para consultas de rango (>= X mm).",
                "Complejidad: insertar O(log n) prom. · buscarMayoresOIguales O(log n + k) prom."
        );
        lblVivoBstTamano = new JLabel("Pronósticos/registros indexados: -");
        lblVivoBstTamano.setFont(new Font("SansSerif", Font.BOLD, 12));
        lblVivoBstMinimo = new JLabel("Registro de menor precipitación (mínimo in-orden): -");
        lblVivoBstMinimo.setFont(new Font("SansSerif", Font.PLAIN, 12));
        lblVivoBstMaximo = new JLabel("Registro de mayor precipitación (máximo in-orden): -");
        lblVivoBstMaximo.setFont(new Font("SansSerif", Font.PLAIN, 12));
        cardBst.add(lblVivoBstTamano);
        cardBst.add(lblVivoBstMinimo);
        cardBst.add(lblVivoBstMaximo);
        gridTarjetas.add(cardBst);

        // 4. Tarjeta TablaHash<K, V> (Encadenamiento separado)
        JPanel cardHash = crearTarjetaEstructura(
                "4. TablaHash<K, V> (Encadenamiento Separado y Rehashing Dinámico)",
                "Qué hace: Permite buscar departamentos por nombre y climatologías por 'DEPTO#MES' instantáneamente.",
                "Complejidad: insertar O(1) prom. · obtener O(1) prom. · eliminar O(1) prom."
        );
        lblVivoHashZonas = new JLabel("TablaHash Zonas (Departamentos): -");
        lblVivoHashZonas.setFont(new Font("SansSerif", Font.BOLD, 12));
        lblVivoHashClimatologia = new JLabel("TablaHash Climatología (25 deptos × 12 meses): -");
        lblVivoHashClimatologia.setFont(new Font("SansSerif", Font.PLAIN, 12));
        lblVivoHashAlertas = new JLabel("TablaHash Alertas Activas (sin duplicados): -");
        lblVivoHashAlertas.setFont(new Font("SansSerif", Font.PLAIN, 12));
        cardHash.add(lblVivoHashZonas);
        cardHash.add(lblVivoHashClimatologia);
        cardHash.add(lblVivoHashAlertas);
        gridTarjetas.add(cardHash);

        // 5. Panel inferior para ArbolGeneral<String> (Jerarquía Territorial)
        JPanel panelArbolGeneral = new JPanel(new BorderLayout(6, 6));
        panelArbolGeneral.setBorder(BorderFactory.createTitledBorder(
                BorderFactory.createLineBorder(new Color(140, 160, 180)),
                "5. ArbolGeneral<String> (Primer Hijo / Siguiente Hermano) — Jerarquía Territorial Nacional",
                TitledBorder.LEFT, TitledBorder.TOP,
                new Font("SansSerif", Font.BOLD, 12), new Color(20, 45, 76)
        ));

        lblVivoArbolResumen = new JLabel(
                "Qué hace: Organiza la jerarquía Perú -> Región Natural (Costa, Sierra, Selva) -> Departamentos y Capitales | "
                        + "Complejidad: recorridoPreOrden O(n) · recorridoPorNiveles (con Cola propia) O(n)"
        );
        lblVivoArbolResumen.setFont(new Font("SansSerif", Font.BOLD, 11));
        lblVivoArbolResumen.setBorder(new EmptyBorder(4, 6, 4, 6));

        txtVivoArbolJerarquia = new JTextArea(8, 80);
        txtVivoArbolJerarquia.setEditable(false);
        txtVivoArbolJerarquia.setFont(new Font("Monospaced", Font.PLAIN, 12));
        txtVivoArbolJerarquia.setBackground(new Color(250, 252, 255));

        panelArbolGeneral.add(lblVivoArbolResumen, BorderLayout.NORTH);
        panelArbolGeneral.add(new JScrollPane(txtVivoArbolJerarquia), BorderLayout.CENTER);

        JSplitPane splitEstructuras = new JSplitPane(JSplitPane.VERTICAL_SPLIT, gridTarjetas, panelArbolGeneral);
        splitEstructuras.setResizeWeight(0.58);
        splitEstructuras.setDividerLocation(380);
        panel.add(splitEstructuras, BorderLayout.CENTER);

        return panel;
    }

    private JPanel crearTarjetaEstructura(String titulo, String explicacionUso, String complejidadBigO) {
        JPanel card = new JPanel(new GridLayout(0, 1, 4, 4));
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(
                        BorderFactory.createLineBorder(new Color(140, 160, 180)),
                        titulo,
                        TitledBorder.LEFT, TitledBorder.TOP,
                        new Font("SansSerif", Font.BOLD, 12), new Color(13, 71, 161)
                ),
                new EmptyBorder(6, 10, 6, 10)
        ));

        JLabel lblUso = new JLabel(explicacionUso);
        lblUso.setFont(new Font("SansSerif", Font.PLAIN, 11));
        lblUso.setForeground(new Color(55, 65, 75));

        JLabel lblBigO = new JLabel(complejidadBigO);
        lblBigO.setFont(new Font("Monospaced", Font.BOLD, 11));
        lblBigO.setForeground(new Color(27, 94, 32));

        card.add(lblUso);
        card.add(lblBigO);
        return card;
    }

    /**
     * Actualiza en vivo todos los indicadores de la pestaña "Estructuras de Datos".
     */
    private void actualizarPestanaEstructurasDatos() {
        if (lblVivoColaTamano == null) {
            return;
        }

        // 1. ColaPrioridad
        ColaPrioridad<Alerta> cola = sistema.getColaAlertasPrioritarias();
        lblVivoColaTamano.setText(String.format(
                "Alertas activas en el montículo: %d (Umbral mínimo configurado: %s)",
                cola.getTamano(), sistema.getConfiguracionRiesgo().getNivelMinimoAlerta().getEtiqueta()
        ));
        if (cola.estaVacia()) {
            lblVivoColaRaiz.setText("Raíz actual (verMaximo): [Cola vacía — ningún departamento supera el umbral]");
        } else {
            Alerta raiz = cola.verMaximo();
            lblVivoColaRaiz.setText(String.format(
                    "Raíz actual (verMaximo -> saldría 1.°): %s | Nivel %s (Índice %.1f/100, %.1f mm)",
                    raiz.getDepartamento(), raiz.getNivelRiesgo().getEtiqueta(),
                    raiz.getIndiceRiesgo(), raiz.getPrecip24Mm()
            ));
        }

        // 2. Pila
        Pila<ConsultaHistorial> pila = sistema.getPilaHistorialConsultas();
        lblVivoPilaTamano.setText("Consultas almacenadas en la Pila LIFO: " + pila.getTamano());
        if (pila.estaVacia()) {
            lblVivoPilaTope.setText("Tope actual (verCima): [Pila vacía]");
        } else {
            ConsultaHistorial cima = pila.verCima();
            lblVivoPilaTope.setText(String.format(
                    "Tope actual (verCima -> lista para deshacer): %s — %s (%s)",
                    cima.getTipoOperacion(), cima.getParametro(), cima.getResumenResultado()
            ));
        }

        // 3. ArbolBST
        ArbolBST<ClimaDiario> bst = sistema.getArbolPronosticosLluvia();
        lblVivoBstTamano.setText("Total de pronósticos/registros diarios indexados en el ArbolBST: " + bst.getTamano());
        ListaSimple<ClimaDiario> inOrden = bst.recorridoInOrden();
        if (inOrden.estaVacia()) {
            lblVivoBstMinimo.setText("Menor precipitación: -");
            lblVivoBstMaximo.setText("Mayor precipitación: -");
        } else {
            ClimaDiario minReg = inOrden.getCabeza().getDato();
            ClimaDiario maxReg = minReg;
            Nodo<ClimaDiario> nodo = inOrden.getCabeza();
            while (nodo != null) {
                maxReg = nodo.getDato();
                nodo = nodo.getSiguiente();
            }
            lblVivoBstMinimo.setText(String.format(
                    "Menor precipitación: %.1f mm (%s, %s)",
                    minReg.getPrecipMm(), minReg.getDepartamento(), minReg.getFecha()
            ));
            lblVivoBstMaximo.setText(String.format(
                    "Mayor precipitación: %.1f mm (%s, %s)",
                    maxReg.getPrecipMm(), maxReg.getDepartamento(), maxReg.getFecha()
            ));
        }

        // 4. TablaHash (calculando capacidad activa y factor de carga)
        TablaHash<String, Zona> hashZonas = sistema.getTablaZonasPorNombre();
        int nZonas = hashZonas.getTamano();
        int capZonas = 53; // Capacidad inicial configurada en SistemaAlertaNino para 25 departamentos
        double fcZonas = (double) nZonas / capZonas;
        lblVivoHashZonas.setText(String.format(
                "TablaHash Departamentos: %d indexados | Capacidad: %d cubetas | Factor de carga: %.2f (umbral máx. 0.75)",
                nZonas, capZonas, fcZonas
        ));

        TablaHash<String, Climatologia> hashClim = sistema.getTablaClimatologia();
        int nClim = hashClim.getTamano();
        int capClim = 607;
        double fcClim = (double) nClim / capClim;
        lblVivoHashClimatologia.setText(String.format(
                "TablaHash Climatología: %d entradas ('DEPTO#MES') | Capacidad: %d cubetas | Factor de carga: %.2f",
                nClim, capClim, fcClim
        ));

        TablaHash<String, Alerta> hashAlertas = sistema.getTablaAlertasActivasPorDepartamento();
        int nAlertas = hashAlertas.getTamano();
        lblVivoHashAlertas.setText(String.format(
                "TablaHash Alertas Activas: %d departamentos con alerta vigente | Capacidad: 53 | Factor de carga: %.2f",
                nAlertas, (double) nAlertas / 53.0
        ));

        // 5. ArbolGeneral
        ArbolGeneral<String> arbol = sistema.getArbolJerarquiaTerritorial();
        StringBuilder sb = new StringBuilder();
        sb.append("Total de nodos en el ArbolGeneral: ").append(arbol.getTamano()).append("\n\n");
        ArbolGeneral.NodoGeneral<String> raizArbol = arbol.getRaiz();
        if (raizArbol != null) {
            sb.append("└── ").append(raizArbol.getDato()).append("\n");
            ListaSimple<ArbolGeneral.NodoGeneral<String>> regiones = raizArbol.obtenerHijos();
            Nodo<ArbolGeneral.NodoGeneral<String>> nodoReg = regiones.getCabeza();
            while (nodoReg != null) {
                ArbolGeneral.NodoGeneral<String> reg = nodoReg.getDato();
                ListaSimple<ArbolGeneral.NodoGeneral<String>> deptos = reg.obtenerHijos();
                sb.append("    ├── ").append(reg.getDato())
                        .append(" (").append(deptos.getTamano()).append(" departamentos): ");
                Nodo<ArbolGeneral.NodoGeneral<String>> nodoDep = deptos.getCabeza();
                while (nodoDep != null) {
                    sb.append(nodoDep.getDato().getDato());
                    if (nodoDep.getSiguiente() != null) {
                        sb.append(", ");
                    }
                    nodoDep = nodoDep.getSiguiente();
                }
                sb.append("\n");
                nodoReg = nodoReg.getSiguiente();
            }
        }
        txtVivoArbolJerarquia.setText(sb.toString());
        txtVivoArbolJerarquia.setCaretPosition(0);
    }

    private void ejecutarBusquedaDesdeCombo() {
        Object item = comboBuscarDepto.getEditor().getItem();
        if (item == null) {
            item = comboBuscarDepto.getSelectedItem();
        }
        if (item == null) {
            return;
        }
        String texto = item.toString().trim();
        if (texto.isEmpty()) {
            return;
        }
        // Búsqueda en la TablaHash propia (O(1) promedio)
        Zona z = sistema.buscarDepartamentoPorNombre(texto);
        if (z == null) {
            JOptionPane.showMessageDialog(this,
                    "No se encontró el departamento '" + texto + "'. Elija uno de los 25 departamentos de la lista.",
                    "Departamento no encontrado", JOptionPane.WARNING_MESSAGE);
        } else {
            seleccionarEnComboDepartamentoSinDisparar(z.getDepartamento());
            panelMapa.setDepartamentoSeleccionado(z.getDepartamento());
            mostrarDetalleDepartamento(z.getDepartamento(), false);
        }
        refrescarVistas();
    }

    /**
     * Genera la frase en lenguaje natural a partir de los datos evaluados y de la climatología del mes,
     * usando siempre "se estiman" (porque son datos de modelo, no de estación meteorológica).
     */
    public static String generarFraseLenguajeNatural(Alerta eval, Climatologia clim) {
        if (eval == null) {
            return "No hay datos disponibles para este departamento en la fecha seleccionada.";
        }
        NivelRiesgo nivel = eval.getNivelRiesgo();
        double p24 = eval.getPrecip24Mm();
        double tmax = eval.getTmaxC();
        int mes = eval.getFecha().getMonthValue();
        String nombreMes = NOMBRES_MESES_LARGOS[mes - 1];

        double mediaLluvia = (clim != null) ? clim.getPrecipMedia() : 5.0;
        double p90 = (clim != null) ? clim.getP90() : 15.0;
        double p95 = (clim != null) ? clim.getP95() : 25.0;
        double tmaxMedia = (clim != null) ? clim.getTmaxMedia() : 24.0;

        String clasificacionLluvia;
        if (p24 >= p95) {
            clasificacionLluvia = "un valor extremo para esta época del año";
        } else if (p24 >= p90) {
            clasificacionLluvia = "un nivel muy lluvioso para esta zona";
        } else if (p24 > mediaLluvia * 1.25 && p24 >= 2.0) {
            clasificacionLluvia = "más lluvioso de lo normal";
        } else if (p24 < mediaLluvia * 0.65) {
            clasificacionLluvia = "por debajo de lo normal";
        } else {
            clasificacionLluvia = "dentro de lo normal";
        }

        boolean predominaCalor = eval.getAnomTNormalizado() > eval.getP24Normalizado()
                && eval.getAnomTNormalizado() >= 55.0
                && p24 < p90;

        String encabezadoCausa;
        if (nivel == NivelRiesgo.BAJO) {
            encabezadoCausa = "Riesgo BAJO (condiciones tranquilas).";
        } else if (predominaCalor) {
            encabezadoCausa = String.format("Riesgo %s principalmente por calor inusual (se estiman %.1f °C frente a %.1f °C normales en %s).",
                    nivel.getEtiqueta(), tmax, tmaxMedia, nombreMes);
        } else {
            encabezadoCausa = String.format("Riesgo %s por lluvia (%s).",
                    nivel.getEtiqueta(), clasificacionLluvia);
        }

        return String.format(
                "%s Se estiman %.1f mm de lluvia en 24 horas (y %.1f mm en 3 días); en %s lo normal en esta zona es %.1f mm, "
                        + "se considera muy lluvioso desde %.1f mm y extremo desde %.1f mm.",
                encabezadoCausa, p24, eval.getPrecip72Mm(), nombreMes, mediaLluvia, p90, p95
        );
    }

    /**
     * Convierte la recomendación en una lista clara con viñetas sencillas para la sección "Qué hacer".
     */
    private String formatearRecomendacionesConVinetas(Alerta eval) {
        if (eval == null) {
            return "• Seleccione un departamento en el mapa para ver las medidas preventivas.";
        }
        StringBuilder sb = new StringBuilder();
        NivelRiesgo nivel = eval.getNivelRiesgo();
        switch (nivel) {
            case CRITICO -> {
                sb.append("• Actuar de inmediato: aléjese de cauces de ríos, quebradas secas y laderas inestables.\n");
                sb.append("• Tenga lista su mochila de emergencia y siga las rutas de evacuación de Defensa Civil (INDECI).\n");
                sb.append("• Detalle regional: ").append(eval.getRecomendacion());
            }
            case ALTO -> {
                sb.append("• Activar prevención familiar y comunitaria: limpie techos, canaletas y desagües.\n");
                sb.append("• Evite cruzar ríos o badenes crecidos a pie o en vehículo.\n");
                sb.append("• Detalle regional: ").append(eval.getRecomendacion());
            }
            case MEDIO -> {
                sb.append("• Mantenerse informado sobre los avisos oficiales de lluvias y el caudal de los ríos cercanos.\n");
                sb.append("• Revise el estado de los techos y proteja bienes vulnerables a la humedad.\n");
                sb.append("• Detalle regional: ").append(eval.getRecomendacion());
            }
            case BAJO -> {
                sb.append("• Condiciones habituales para la época: no se requieren medidas extraordinarias de emergencia.\n");
                sb.append("• Aproveche para mantener limpios los canales y revisar su plan familiar de prevención.\n");
                sb.append("• Detalle regional: ").append(eval.getRecomendacion());
            }
        }
        return sb.toString();
    }

    /**
     * Calcula la etiqueta de la columna "Confianza" según la fuente activa y la distancia en días respecto a hoy.
     */
    private String determinarEtiquetaConfianza(LocalDate fechaDato) {
        if (sistema.getFuenteDatosActual() == FuenteDatos.EJEMPLO) {
            return "Ejemplo académico";
        }
        if (fechaDato == null) {
            return "Media";
        }
        long diasDesdeHoy = ChronoUnit.DAYS.between(LocalDate.now(), fechaDato);
        if (diasDesdeHoy <= 0) {
            return "Alta (observado / hoy)";
        } else if (diasDesdeHoy <= 3) {
            return "Alta (1 a 3 días)";
        } else if (diasDesdeHoy <= 7) {
            return "Media (4 a 7 días)";
        } else {
            return "Referencial (8 a 16 días)";
        }
    }

    private void mostrarDetalleDepartamento(String nombreDepartamento, boolean registrarEnHistorial) {
        Zona zona = registrarEnHistorial
                ? sistema.buscarDepartamentoPorNombre(nombreDepartamento)
                : sistema.obtenerZonaSinHistorial(nombreDepartamento);

        if (zona == null) {
            return;
        }

        Alerta eval = sistema.obtenerEvaluacionActualDepartamento(zona.getDepartamento());
        Alerta alertaActiva = sistema.obtenerAlertaActivaDepartamento(zona.getDepartamento());
        Macrozona macrozona = sistema.getConfiguracionRiesgo().obtenerMacrozonaDepartamento(zona.getDepartamento());
        double factorMacrozona = sistema.getConfiguracionRiesgo().obtenerFactorDepartamento(zona.getDepartamento());

        lblDetalleNombre.setText(zona.getDepartamento());
        lblDetalleSubtituloZona.setText(String.format(
                "Punto de referencia (capital): %s | Región natural: %s | Macrozona: %s",
                zona.getCapital(), zona.getRegionNatural(), macrozona.getEtiqueta()
        ));

        if (eval != null) {
            NivelRiesgo nivel = eval.getNivelRiesgo();
            String icono = PanelMapaPeru.obtenerIconoTextoNivel(nivel);
            lblDetalleNivelGrande.setText(String.format(
                    "%s  NIVEL DE RIESGO: %s", icono, nivel.getEtiqueta()
            ));
            Color colorNivel = PanelMapaPeru.obtenerColorPorNivel(nivel);
            lblDetalleNivelGrande.setBackground(colorNivel);
            lblDetalleNivelGrande.setForeground(nivel == NivelRiesgo.MEDIO ? Color.BLACK : Color.WHITE);

            // Aviso oficial de SENAMHI (vigente o vencido) y nivel calculado aparte
            if (eval.isEstablecidoPorAvisoSenamhi()) {
                lblDetalleAvisoSenamhi.setText(eval.getMensajeAvisoSenamhi());
                lblDetalleAvisoSenamhi.setForeground(new Color(140, 45, 0));
                lblDetalleAvisoSenamhi.setVisible(true);

                lblDetalleNivelCalculadoSistema.setText(String.format(
                        "Nivel calculado por el sistema: %s (Índice R = %.1f de 100)",
                        eval.getNivelCalculadoSistema().getEtiqueta(), eval.getIndiceRiesgo()
                ));
                lblDetalleNivelCalculadoSistema.setVisible(true);
            } else if (eval.tieneAvisoSenamhiVencido()) {
                lblDetalleAvisoSenamhi.setText(eval.getMensajeAvisoSenamhiVencido());
                lblDetalleAvisoSenamhi.setForeground(new Color(110, 115, 120));
                lblDetalleAvisoSenamhi.setVisible(true);

                lblDetalleNivelCalculadoSistema.setText("");
                lblDetalleNivelCalculadoSistema.setVisible(false);
            } else {
                lblDetalleAvisoSenamhi.setText("");
                lblDetalleAvisoSenamhi.setVisible(false);
                lblDetalleNivelCalculadoSistema.setText("");
                lblDetalleNivelCalculadoSistema.setVisible(false);
            }

            // Advertencia visible cuando el nivel calculado es BAJO y hay un aviso oficial naranja o rojo
            if (eval.tieneAdvertenciaDiscrepanciaSenamhi()) {
                lblAdvertenciaDiscrepanciaSenamhi.setText(eval.getMensajeAdvertenciaSenamhi());
                lblAdvertenciaDiscrepanciaSenamhi.setVisible(true);
            } else {
                lblAdvertenciaDiscrepanciaSenamhi.setText("");
                lblAdvertenciaDiscrepanciaSenamhi.setVisible(false);
            }

            if (eval.isLimitadoPorCategoriaLluvia()) {
                lblDetalleLimitacionPiso.setText(eval.getMensajeLimitacionCategoria());
                lblDetalleLimitacionPiso.setVisible(true);
            } else if (eval.isLimitadoPorPisoAbsoluto()) {
                lblDetalleLimitacionPiso.setText(eval.getMensajeLimitacionPiso());
                lblDetalleLimitacionPiso.setVisible(true);
            } else {
                lblDetalleLimitacionPiso.setText("");
                lblDetalleLimitacionPiso.setVisible(false);
            }

            Climatologia clim = sistema.buscarClimatologia(zona.getDepartamento(), eval.getFecha().getMonthValue());
            UmbralLluvia umbralDepto = sistema.buscarUmbralLluvia(zona.getDepartamento());
            txtExplicacionNatural.setText(generarFraseLenguajeNatural(eval, clim));
            txtRecomendacionQueHacer.setText(formatearRecomendacionesConVinetas(eval));

            if (clim != null) {
                barraComparacionLluvia.actualizarDatos(
                        eval.getPrecip24Mm(), clim.getPrecipMedia(), clim.getP90(), clim.getP95()
                );
                barraComparacionTemperatura.actualizarDatos(eval.getTmaxC(), clim.getTmaxMedia());
            } else {
                barraComparacionLluvia.actualizarDatos(eval.getPrecip24Mm(), 5.0, 15.0, 25.0);
                barraComparacionTemperatura.actualizarDatos(eval.getTmaxC(), 24.0);
            }

            // Etiquetas renovadas sin tecnicismos + Categoría SENAMHI y umbrales del departamento en mm
            CategoriaLluvia catLluvia = eval.getCategoriaLluvia();
            lblLluvia24hClaro.setText(String.format("Lluvia en 24 horas: %.1f mm (se estiman para el %s)",
                    eval.getPrecip24Mm(), formatearFechaLegible(eval.getFecha())));
            lblCategoriaSenamhiClaro.setText("Categoría (SENAMHI): " + catLluvia.getFraseSenamhi()
                    + " [" + catLluvia.getEtiqueta() + "]");
            if (umbralDepto != null) {
                lblUmbralesDeptoClaro.setText(String.format(
                        "Umbrales del departamento (mm): Ligera <= %.1f (P50) · Moderada a %.1f (P90) · Fuerte a %.1f (P95) · Extraordinaria >= %.1f (P99)",
                        umbralDepto.getP50(), umbralDepto.getP90(), umbralDepto.getP95(), umbralDepto.getP99()
                ));
            } else {
                lblUmbralesDeptoClaro.setText("Umbrales del departamento (mm): -");
            }
            lblPisosRegionalesClaro.setText(String.format(
                    "Pisos regionales [%s] (provisionales): 24h Alto >= %.1f mm · 24h Crítico >= %.1f mm · 72h Crítico >= %.1f mm",
                    macrozona.getEtiqueta(),
                    sistema.getConfiguracionRiesgo().getLluvia24hMinimaAlto(macrozona),
                    sistema.getConfiguracionRiesgo().getLluvia24hMinimaCritico(macrozona),
                    sistema.getConfiguracionRiesgo().getLluvia72hMinimaCritico(macrozona)
            ));
            lblLluvia3DiasClaro.setText(String.format("Lluvia acumulada en 3 días: %.1f mm", eval.getPrecip72Mm()));
            lblTempMaxClaro.setText(String.format("Temperatura máxima: %.1f °C", eval.getTmaxC()));
            lblIndiceRiesgoClaro.setText(String.format("Índice de riesgo (0 a 100): %.1f de 100", eval.getIndiceRiesgo()));

            if (alertaActiva != null) {
                lblEstadoAlertaClaro.setText("Alerta activa: pendiente de atención");
                lblEstadoAlertaClaro.setForeground(new Color(183, 28, 28));
            } else {
                lblEstadoAlertaClaro.setText("Sin alerta activa: condición de bajo riesgo");
                lblEstadoAlertaClaro.setForeground(new Color(46, 125, 50));
            }

            // Bloque colapsable "Ver detalles técnicos"
            lblTecnicoFormula.setText(String.format(
                    "R = [0.50*P24(%.1f) + 0.30*P72(%.1f) + 0.20*AnomT(%.1f)] * FactorMacrozona(%.2f) = %.1f",
                    eval.getP24Normalizado(), eval.getP72Normalizado(),
                    eval.getAnomTNormalizado(), factorMacrozona, eval.getIndiceRiesgo()
            ));
            lblTecnicoPuntajes.setText(String.format(
                    "Puntajes (0-100): P24 = %.1f | P72 = %.1f | AnomT = %.1f | Macrozona %s (Factor ENFEN = %.2f)",
                    eval.getP24Normalizado(), eval.getP72Normalizado(),
                    eval.getAnomTNormalizado(), macrozona.getEtiqueta(), factorMacrozona
            ));
            if (clim != null) {
                lblTecnicoClimatologia.setText(String.format(
                        "Climatología mes %d: Media=%.1f mm, P90=%.1f mm, P95=%.1f mm | Tmáx media=%.1f °C (DE=%.1f)",
                        clim.getMes(), clim.getPrecipMedia(), clim.getP90(), clim.getP95(),
                        clim.getTmaxMedia(), clim.getTmaxDesv()
                ));
            }
            lblTecnicoCoordenadas.setText(String.format(
                    "Coordenadas capital (%s): Lat %.4f°, Lon %.4f° | ENFEN: %s",
                    zona.getCapital(), zona.getLatitud(), zona.getLongitud(), eval.getEstadoEnfen().getEtiqueta()
            ));
        }

        // Poblar la tabla de evolución diaria con las 6 columnas nuevas
        modeloTablaSerieDepto.setRowCount(0);
        ListaSimple<Alerta> historialDepto = sistema.evaluarHistorialDepartamento(zona.getDepartamento());
        Nodo<Alerta> actual = historialDepto.getCabeza();
        while (actual != null) {
            Alerta a = actual.getDato();
            NivelRiesgo nv = a.getNivelRiesgo();
            String textoRiesgo = PanelMapaPeru.obtenerIconoTextoNivel(nv) + " " + nv.getEtiqueta();
            modeloTablaSerieDepto.addRow(new Object[]{
                    formatearFechaLegible(a.getFecha()),
                    String.format("%.1f mm", a.getPrecip24Mm()),
                    String.format("%.1f mm", a.getPrecip72Mm()),
                    String.format("%.1f °C", a.getTmaxC()),
                    textoRiesgo,
                    determinarEtiquetaConfianza(a.getFecha())
            });
            actual = actual.getSiguiente();
        }
    }

    private void ejecutarAtenderAlertaCritica() {
        Alerta atendida = sistema.atenderSiguienteAlertaCritica();
        if (atendida == null) {
            JOptionPane.showMessageDialog(this,
                    "No quedan alertas activas pendientes de atención.",
                    "Sin Alertas Pendientes", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        seleccionarEnComboDepartamentoSinDisparar(atendida.getDepartamento());
        panelMapa.setDepartamentoSeleccionado(atendida.getDepartamento());
        mostrarDetalleDepartamento(atendida.getDepartamento(), false);
        refrescarVistas();

        JOptionPane.showMessageDialog(this,
                String.format("ALERTA ATENDIDA (Extraída por prioridad):\n\n"
                                + "Departamento           : %s (%s)\n"
                                + "Fecha                  : %s\n"
                                + "Nivel / Índice (0-100) : %s (%.1f de 100)\n"
                                + "Lluvia en 24 horas     : %.1f mm (Acumulada en 3 días: %.1f mm)\n"
                                + "Qué hacer              : %s\n\n"
                                + "Fuente de datos        : %s",
                        atendida.getDepartamento(), atendida.getRegionNatural(),
                        formatearFechaLegible(atendida.getFecha()),
                        atendida.getNivelRiesgo().getEtiqueta(), atendida.getIndiceRiesgo(),
                        atendida.getPrecip24Mm(), atendida.getPrecip72Mm(), atendida.getRecomendacion(),
                        sistema.getFuenteDatosActual().getEtiqueta()),
                "Atención de Alerta Prioritaria", JOptionPane.WARNING_MESSAGE);
    }

    private void ejecutarConsultaRangoBst() {
        try {
            double umbral = Double.parseDouble(campoUmbralMmBst.getText().trim());
            ListaSimple<ClimaDiario> resultados = sistema.consultarDiasConMasDeXmm(umbral);
            modeloTablaBst.setRowCount(0);
            Nodo<ClimaDiario> actual = resultados.getCabeza();
            while (actual != null) {
                ClimaDiario c = actual.getDato();
                modeloTablaBst.addRow(new Object[]{
                        formatearFechaLegible(c.getFecha()),
                        c.getDepartamento(),
                        String.format("%.1f mm", c.getPrecipMm()),
                        String.format("%.1f °C", c.getTmaxC()),
                        String.format("%.1f °C", c.getTminC()),
                        c.getFuente()
                });
                actual = actual.getSiguiente();
            }
            refrescarVistas();
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this,
                    "Ingrese un valor numérico válido en milímetros (por ejemplo: 40.0).",
                    "Valor inválido", JOptionPane.ERROR_MESSAGE);
        }
    }

    /**
     * Muestra el cuadro de diálogo "¿Cómo leer este mapa?" en español claro y directo.
     */
    private void mostrarDialogoComoLeerMapa() {
        String explicacion = """
                ¿CÓMO LEER ESTE MAPA? — GUÍA RÁPIDA EN LENGUAJE CLARO

                1. ¿Qué significa cada color en el mapa de Riesgo?
                   • 🟢 BAJO (Verde): Condiciones dentro de lo normal para la época. Sin alerta activa.
                   • 🟡 MEDIO (Amarillo): Lluvia o temperatura superior a lo normal; mantenerse informado.
                   • 🟠 ALTO (Naranja): Lluvia muy fuerte o calor importante; activar medidas de prevención.
                   • 🔴 CRÍTICO (Rojo): Lluvias o calor extremos; actuar de inmediato y proteger la vida.

                2. El riesgo se compara contra lo normal de cada zona y las categorías de intensidad de SENAMHI:
                   • No es igual 15 mm de lluvia en la costa desértica de Ica o Piura que 15 mm en la selva de Loreto.
                   • Por eso, el sistema calcula por departamento los percentiles anuales P50, P90, P95 y P99 en días lluviosos
                     (siguiendo la metodología de SENAMHI Cajamarca, cuenca del río Chicama, sección 5.4) y clasifica la lluvia
                     en: Ligera (hasta P50), Moderada (P50 a P90), Fuerte (P90 a P95), Muy fuerte (P95 a P99) y Extraordinaria (desde P99).
                   • Si la lluvia del día es Ligera o Moderada, el nivel de riesgo se limita como máximo a MEDIO; si es Fuerte, a ALTO;
                     solo las lluvias Muy fuertes o Extraordinarias permiten alcanzar el nivel CRÍTICO.

                3. Un punto de referencia por departamento (su capital):
                   • Cada departamento se evalúa tomando las coordenadas de su ciudad capital (por ejemplo, Piura,
                     Trujillo, Huaraz o Iquitos). Dentro de un mismo departamento puede haber microclimas distintos
                     entre costa, sierra y selva.
                   • La Provincia Constitucional del Callao cuenta con un recuadro aparte en el lado izquierdo del mapa
                     para que puedas seleccionarla cómodamente sin que quede oculta por Lima.

                4. Datos estimados de modelo y carácter académico:
                   • Los valores diarios son estimaciones de modelos meteorológicos (Open-Meteo / ERA5), no mediciones
                     directas de estaciones en tierra; por eso siempre leemos "se estiman X mm".
                   • IMPORTANTE: Este software es un proyecto académico universitario de Estructura de Datos y
                     NO reemplaza los avisos ni alertas oficiales de SENAMHI, INDECI ni la Comisión ENFEN.
                """;

        JTextArea area = new JTextArea(explicacion, 22, 68);
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setFont(new Font("SansSerif", Font.PLAIN, 12));
        area.setBackground(new Color(250, 252, 255));
        area.setBorder(new EmptyBorder(10, 12, 10, 12));
        area.setCaretPosition(0);

        JScrollPane scroll = new JScrollPane(area);
        scroll.setPreferredSize(new Dimension(700, 440));

        JOptionPane.showMessageDialog(
                this,
                scroll,
                "¿Cómo leer este mapa? — Guía para el ciudadano",
                JOptionPane.INFORMATION_MESSAGE
        );
    }

    /**
     * Actualiza el banner superior, los selectores, el mapa, la tabla de alertas (aplicando
     * el filtro de Región), el historial y la pestaña "Estructuras de Datos".
     */
    public final void refrescarVistas() {
        actualizandoControlesProgramaticamente = true;
        try {
            comboFuenteDatos.setSelectedItem(sistema.getFuenteDatosActual());
            comboEstadoEnfen.setSelectedItem(sistema.getConfiguracionRiesgo().getEstadoEnfenActual());
            campoComunicadoEnfen.setText(sistema.getConfiguracionRiesgo().getNumeroComunicadoEnfen());
            campoFechaComunicadoEnfen.setText(sistema.getConfiguracionRiesgo().getFechaComunicadoEnfen());
            comboFechas.setSelectedItem(sistema.getFechaSeleccionada());
            actualizarEstadoBotonesFecha();
        } finally {
            actualizandoControlesProgramaticamente = false;
        }

        if (btnReintentarFaltantes != null) {
            if (sistema.tieneClimatologiaIncompleta()) {
                int faltan = sistema.getUltimoResultadoClimatologia().getDepartamentosFaltantes().size();
                btnReintentarFaltantes.setText("Reintentar faltantes (" + faltan + ")");
                btnReintentarFaltantes.setVisible(true);
            } else {
                btnReintentarFaltantes.setVisible(false);
            }
        }

        if (sistema.getFuenteDatosActual() == FuenteDatos.REALES) {
            if (sistema.tieneClimatologiaIncompleta()) {
                panelBannerSuperior.setBackground(new Color(255, 224, 178));
                labelBannerTexto.setForeground(new Color(183, 28, 28));
                DescargadorDatos.ResultadoDescargaClimatologia res = sistema.getUltimoResultadoClimatologia();
                labelBannerTexto.setText(
                        String.format("AVISO: Climatología real INCOMPLETA (%d de 25 completados; faltan %d). Use 'Reintentar faltantes' o 'Recalcular climatología' |",
                                res.getDepartamentosCompletados().size(),
                                res.getDepartamentosFaltantes().size())
                );
            } else {
                panelBannerSuperior.setBackground(new Color(212, 237, 218));
                labelBannerTexto.setForeground(new Color(21, 87, 36));
                labelBannerTexto.setText(
                        "Datos reales: Open-Meteo (reanálisis ERA5 + pronóstico). Última actualización: "
                                + sistema.getConfiguracionRiesgo().getUltimaActualizacionReales() + " |"
                );
            }
            labelCreditoOpenMeteo.setVisible(true);
        } else {
            panelBannerSuperior.setBackground(new Color(255, 243, 205));
            labelBannerTexto.setForeground(new Color(133, 100, 4));
            labelBannerTexto.setText(
                    "AVISO ACADÉMICO: Todos los registros mostrados son DATOS DE EJEMPLO, no reales. ("
                            + sistema.getUltimoMensajeEstadoDatos() + ")"
            );
            labelCreditoOpenMeteo.setVisible(false);
        }

        panelMapa.repaint();

        // Actualizar resumen de avisos oficiales de SENAMHI en la barra superior
        if (lblResumenAvisoSenamhiBarra != null) {
            ArrayList<AvisoSenamhi> avisos = sistema.getConfiguracionRiesgo().getAvisosSenamhi();
            if (avisos.isEmpty()) {
                lblResumenAvisoSenamhiBarra.setText("Sin avisos oficiales registrados");
                lblResumenAvisoSenamhiBarra.setForeground(new Color(90, 60, 20));
            } else {
                LocalDate fechaEval = sistema.getFechaSeleccionada();
                int vigentes = 0;
                int vencidos = 0;
                StringBuilder sbAvisos = new StringBuilder();
                for (AvisoSenamhi av : avisos) {
                    if (av.estaVigente(fechaEval)) {
                        vigentes++;
                    } else if (av.estaVencido(fechaEval)) {
                        vencidos++;
                    }
                    if (sbAvisos.length() > 0) {
                        sbAvisos.append(" · ");
                    }
                    sbAvisos.append("N° ").append(av.getNumeroAviso())
                            .append(" (").append(av.getColorSenamhi()).append(", ")
                            .append(av.getAmbitoTexto()).append(": ")
                            .append(av.estaVencido(fechaEval) ? "VENCIDO" : (av.estaVigente(fechaEval) ? "VIGENTE" : "PROGRAMADO"))
                            .append(")");
                }
                lblResumenAvisoSenamhiBarra.setText(sbAvisos.toString());
                lblResumenAvisoSenamhiBarra.setForeground(vigentes > 0
                        ? new Color(183, 28, 28)
                        : (vencidos > 0 ? new Color(110, 115, 120) : new Color(90, 60, 20)));
            }
        }

        int criticos = sistema.contarAlertasActivasPorNivel(NivelRiesgo.CRITICO);
        int altos = sistema.contarAlertasActivasPorNivel(NivelRiesgo.ALTO);
        int medios = sistema.contarAlertasActivasPorNivel(NivelRiesgo.MEDIO);
        int totalActivas = sistema.getColaAlertasPrioritarias().getTamano();

        FiltroRegion filtroReg = (comboFiltroRegion != null)
                ? (FiltroRegion) comboFiltroRegion.getSelectedItem()
                : FiltroRegion.TODAS;
        Macrozona macroFiltro = (filtroReg != null) ? filtroReg.getMacrozona() : null;

        String textoResumen = String.format(
                "Alertas Activas en el país: %d (Crítico: %d · Alto: %d · Medio: %d)",
                totalActivas, criticos, altos, medios
        );
        etiquetaResumenAlertas.setText(textoResumen);

        // Poblar tabla de alertas aplicando el filtro de Región seleccionado
        modeloTablaAlertas.setRowCount(0);
        ListaSimple<Alerta> alertasOrdenadas = sistema.obtenerAlertasPorPrioridadSinHistorial();
        Nodo<Alerta> nodoAlerta = alertasOrdenadas.getCabeza();
        int prioridad = 1;
        int mostradasEnFiltro = 0;
        while (nodoAlerta != null) {
            Alerta a = nodoAlerta.getDato();
            Macrozona macroDepto = sistema.getConfiguracionRiesgo().obtenerMacrozonaDepartamento(a.getDepartamento());
            if (macroFiltro == null || macroDepto == macroFiltro) {
                mostradasEnFiltro++;
                NivelRiesgo nv = a.getNivelRiesgo();
                modeloTablaAlertas.addRow(new Object[]{
                        prioridad++,
                        PanelMapaPeru.obtenerIconoTextoNivel(nv) + " " + nv.getEtiqueta(),
                        String.format("%.1f", a.getIndiceRiesgo()),
                        a.getDepartamento(),
                        a.getRegionNatural() + " (" + macroDepto.getEtiqueta() + ")",
                        formatearFechaLegible(a.getFecha()),
                        String.format("%.1f mm", a.getPrecip24Mm()),
                        String.format("%.1f mm", a.getPrecip72Mm()),
                        String.format("%.1f °C", a.getTmaxC()),
                        a.getRecomendacion()
                });
            }
            nodoAlerta = nodoAlerta.getSiguiente();
        }

        String sufijoFiltro = (macroFiltro == null)
                ? "Mostrando todas las regiones"
                : String.format("Filtrado por región %s: %d alertas", macroFiltro.getEtiqueta(), mostradasEnFiltro);
        lblResumenColaAlertas.setText(textoResumen + " | " + sufijoFiltro);

        // Poblar tabla de historial
        modeloTablaHistorial.setRowCount(0);
        ListaSimple<ConsultaHistorial> historial = sistema.obtenerHistorialConsultas();
        lblEstadoPilaHistorial.setText("Consultas registradas en el historial: " + historial.getTamano());
        Nodo<ConsultaHistorial> nodoHist = historial.getCabeza();
        int posLifo = 1;
        while (nodoHist != null) {
            ConsultaHistorial ch = nodoHist.getDato();
            modeloTablaHistorial.addRow(new Object[]{
                    posLifo++,
                    ch.getFechaHora().toString().replace('T', ' '),
                    ch.getTipoOperacion(),
                    ch.getParametro(),
                    ch.getResumenResultado()
            });
            nodoHist = nodoHist.getSiguiente();
        }

        // Actualizar la 4ta pestaña "Estructuras de Datos" en vivo
        actualizarPestanaEstructurasDatos();
    }

    private void abrirEnlaceExterno(String url) {
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().browse(URI.create(url));
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Enlace: " + url, "Información", JOptionPane.INFORMATION_MESSAGE);
        }
    }

    private void mostrarVentanaAcercaDe() {
        String mensaje = """
                SISTEMA NACIONAL DE ALERTA Y PREVENCIÓN ANTE EL NIÑO (PERÚ)
                Proyecto Académico de Estructura de Datos - Java 17 y Maven

                • METODOLOGÍA DE UMBRALES Y CATEGORÍAS DE LLUVIA (SENAMHI SECCIÓN 5.4):
                  - Las categorías de intensidad de precipitación diaria (Ligera <= P50, Moderada P50-P90,
                    Fuerte P90-P95, Muy fuerte P95-P99 y Extraordinaria >= P99) siguen la metodología de:
                    SENAMHI Dirección Regional de Cajamarca, "Determinación de umbrales de temperatura y
                    precipitación de la cuenca del río Chicama", sección 5.4.
                  - Nuestros percentiles (datos/umbrales_lluvia.csv) se calculan sobre reanálisis ERA5
                    en el punto de la capital departamental considerando días lluviosos >= %.1f mm
                    (SENAMHI usa 0.1 mm en estaciones meteorológicas de superficie), por lo que no coinciden
                    numéricamente con los umbrales puntuales de estaciones de la cuenca del río Chicama.
                  - Topes configurables: Ligera=%s, Moderada=%s, Fuerte=%s, Muy fuerte=%s, Extraordinaria=%s.
                  - Este sistema es académico y no reemplaza a SENAMHI, INDECI ni ENFEN.

                • Fuente de datos meteorológicos reales (Fase 3):
                  - Weather data by Open-Meteo.com (https://open-meteo.com/)
                  - Licencia: Creative Commons Attribution 4.0 International (CC BY 4.0)
                  - Historial 1995-2025: Reanálisis ERA5 descargado en 7 tramos de 5 años por departamento
                  - Pausa entre peticiones normales: 2 s | Pausa entre departamentos (historial): 5 s
                  - Reintentos ante HTTP 429: espera inicial 60 s (o Retry-After) y hasta 4 reintentos crecientes

                • Fuente de la cartografía GeoJSON departamental (Fase 2):
                  - Archivo: /datos/peru_departamental_simple.geojson (25 departamentos)
                  - Repositorio original: https://github.com/juaneladio/peru-geojson
                  - Licencia: Mozilla Public License 2.0 (MPL 2.0)

                • Estado ENFEN configurado:
                  - %s | %s (%s)

                • Modo de Datos de Ejemplo:
                  - Los archivos %s, %s y %s
                    contienen DATOS DE EJEMPLO, no reales, y nunca se mezclan con los reales.
                """.formatted(
                sistema.getConfiguracionRiesgo().getUmbralDiaLluvioso(),
                sistema.getConfiguracionRiesgo().getTopeCategoria(CategoriaLluvia.LIGERA).getEtiqueta(),
                sistema.getConfiguracionRiesgo().getTopeCategoria(CategoriaLluvia.MODERADA).getEtiqueta(),
                sistema.getConfiguracionRiesgo().getTopeCategoria(CategoriaLluvia.FUERTE).getEtiqueta(),
                sistema.getConfiguracionRiesgo().getTopeCategoria(CategoriaLluvia.MUY_FUERTE).getEtiqueta(),
                sistema.getConfiguracionRiesgo().getTopeCategoria(CategoriaLluvia.EXTRAORDINARIA).getEtiqueta(),
                sistema.getConfiguracionRiesgo().getEstadoEnfenActual().getEtiqueta(),
                sistema.getConfiguracionRiesgo().getNumeroComunicadoEnfen(),
                sistema.getConfiguracionRiesgo().getFechaComunicadoEnfen(),
                GeneradorDatosEjemplo.RUTA_ZONAS_EJEMPLO,
                GeneradorDatosEjemplo.RUTA_CLIMA_DIARIO_EJEMPLO,
                GeneradorDatosEjemplo.RUTA_CLIMATOLOGIA_EJEMPLO
        );

        JOptionPane.showMessageDialog(
                this,
                mensaje,
                "Acerca del Sistema y Créditos (Open-Meteo CC BY 4.0 / GeoJSON MPL 2.0)",
                JOptionPane.INFORMATION_MESSAGE
        );
    }

    public static void main(String[] args) {
        System.setOut(new PrintStream(System.out, true, StandardCharsets.UTF_8));
        System.setErr(new PrintStream(System.err, true, StandardCharsets.UTF_8));
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
        }
        SwingUtilities.invokeLater(() -> {
            VentanaPrincipal ventana = new VentanaPrincipal();
            ventana.setVisible(true);
        });
    }
}
