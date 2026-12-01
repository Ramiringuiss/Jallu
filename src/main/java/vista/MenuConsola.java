package vista;

import datos.GeneradorDatosEjemplo;
import estructuras.ArbolGeneral;
import estructuras.ListaSimple;
import estructuras.Nodo;
import logica.SistemaAlertaNino;
import modelo.Alerta;
import modelo.ClimaDiario;
import modelo.Climatologia;
import modelo.ConsultaHistorial;
import modelo.EstadoEnfen;
import modelo.NivelRiesgo;
import modelo.Zona;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

/**
 * Interfaz de usuario por consola para la Fase 1 del
 * "Sistema de Alerta y Prevención ante El Niño" (Perú).
 * Permite demostrar de forma interactiva o automática el funcionamiento de todas las
 * estructuras de datos propias (ColaPrioridad, ArbolBST, Pila, TablaHash, ArbolGeneral y Cola)
 * y del motor matemático {@link logica.CalculadorRiesgo}.
 */
public class MenuConsola {

    private final SistemaAlertaNino sistema;
    private final Scanner scanner;

    public MenuConsola() {
        this.sistema = new SistemaAlertaNino();
        this.scanner = new Scanner(System.in, StandardCharsets.UTF_8);
    }

    public static void main(String[] args) {
        System.setOut(new PrintStream(System.out, true, StandardCharsets.UTF_8));
        MenuConsola menu = new MenuConsola();
        if (args.length > 0 && "--demo".equalsIgnoreCase(args[0])) {
            menu.ejecutarDemostracionCompleta();
            return;
        }
        menu.iniciar();
    }

    /**
     * Bucle principal del menú interactivo en consola.
     */
    public void iniciar() {
        boolean continuar = true;
        while (continuar) {
            mostrarEncabezado();
            System.out.println("  1. Ver alertas activas por prioridad y conteo por nivel (ColaPrioridad - Críticas primero)");
            System.out.println("  2. Atender/extraer la alerta más crítica del momento (ColaPrioridad.extraerMaximo)");
            System.out.println("  3. Consultar días con más de X mm de lluvia (ArbolBST - Consulta de rango)");
            System.out.println("  4. Consultar días con lluvia en un rango [min, max] mm (ArbolBST)");
            System.out.println("  5. Buscar departamento por nombre y ver detalle de riesgo (TablaHash O(1))");
            System.out.println("  6. Ver jerarquía territorial nacional por regiones (ArbolGeneral + Cola BFS)");
            System.out.println("  7. Cambiar estado oficial del ENFEN (No Activo / Vigilancia / Alerta) y recalcular");
            System.out.println("  8. Ver historial de consultas y deshacer última consulta (Pila LIFO - Undo)");
            System.out.println("  9. Ejecutar demostración automática de todas las funciones");
            System.out.println("  0. Salir");
            System.out.println("==========================================================================================");
            System.out.print("Seleccione una opción: ");

            if (!scanner.hasNextLine()) {
                break;
            }
            String opcion = scanner.nextLine().trim();
            System.out.println();

            switch (opcion) {
                case "1" -> opcionListarAlertasPrioritarias();
                case "2" -> opcionAtenderAlertaCritica();
                case "3" -> opcionConsultarMasDeXmm();
                case "4" -> opcionConsultarRangoMm();
                case "5" -> opcionBuscarDepartamento();
                case "6" -> opcionMostrarJerarquiaTerritorial();
                case "7" -> opcionCambiarEstadoEnfen();
                case "8" -> opcionHistorialYDeshacer();
                case "9" -> ejecutarDemostracionCompleta();
                case "0" -> {
                    System.out.println("Cerrando el Sistema de Alerta y Prevención ante El Niño. ¡Hasta pronto!");
                    continuar = false;
                }
                default -> System.out.println("[!] Opción no válida. Intente nuevamente.");
            }
        }
    }

    private void mostrarEncabezado() {
        System.out.println("\n==========================================================================================");
        System.out.println("        SISTEMA NACIONAL DE ALERTA Y PREVENCIÓN ANTE EL NIÑO - PERÚ (FASE 1)              ");
        System.out.println("  [!] AVISO IMPORTANTE: Todos los datos cargados son DATOS DE EJEMPLO, NO REALES.         ");
        System.out.println("      Archivos: " + GeneradorDatosEjemplo.RUTA_ZONAS_EJEMPLO);
        System.out.println("                " + GeneradorDatosEjemplo.RUTA_CLIMA_DIARIO_EJEMPLO);
        System.out.println("                " + GeneradorDatosEjemplo.RUTA_CLIMATOLOGIA_EJEMPLO);
        System.out.println("------------------------------------------------------------------------------------------");
        System.out.println("  Configuración activa -> " + sistema.getConfiguracionRiesgo());
        System.out.printf("  Departamentos en TablaHash: %d | Pronósticos en BST: %d | Alertas activas en ColaPrioridad: %d%n",
                sistema.getTablaZonasPorNombre().getTamano(),
                sistema.getArbolPronosticosLluvia().getTamano(),
                sistema.getColaAlertasPrioritarias().getTamano());
        System.out.println("==========================================================================================");
    }

    private void opcionListarAlertasPrioritarias() {
        NivelRiesgo nivelMinimo = sistema.getConfiguracionRiesgo().getNivelMinimoAlerta();
        System.out.println("--- ALERTAS ACTIVAS NACIONALES (ColaPrioridad / Montículo Binario Max-Heap) ---");
        System.out.println("    * Nota: Solo ingresan departamentos con nivel >= " + nivelMinimo.getEtiqueta()
                + " (los de nivel BAJO no entran a la ColaPrioridad). DATOS DE EJEMPLO, no reales.");

        ListaSimple<Alerta> alertas = sistema.obtenerAlertasPorPrioridad();
        Nodo<Alerta> actual = alertas.getCabeza();
        int pos = 1;
        int criticos = 0, altos = 0, medios = 0, bajos = 0;

        while (actual != null) {
            Alerta a = actual.getDato();
            System.out.printf(" %2d. %s%n", pos++, a);
            switch (a.getNivelRiesgo()) {
                case CRITICO -> criticos++;
                case ALTO -> altos++;
                case MEDIO -> medios++;
                case BAJO -> bajos++;
            }
            actual = actual.getSiguiente();
        }

        int totalActivas = alertas.getTamano();
        int totalDepartamentos = sistema.getTablaZonasPorNombre().getTamano();
        int sinAlertaEnBajo = totalDepartamentos - totalActivas;

        System.out.println("------------------------------------------------------------------------------------------");
        System.out.printf("  TOTAL DE ALERTAS ACTIVAS EN COLA DE PRIORIDAD: %d (de %d departamentos monitoreados)%n",
                totalActivas, totalDepartamentos);
        System.out.printf("  Desglose de alertas activas por nivel -> CRÍTICO: %d | ALTO: %d | MEDIO: %d | BAJO: %d%n",
                criticos, altos, medios, bajos);
        System.out.printf("  Departamentos en condición normal (fuera de la ColaPrioridad): %d%n", sinAlertaEnBajo);
        System.out.println("------------------------------------------------------------------------------------------");
    }

    private void opcionAtenderAlertaCritica() {
        System.out.println("--- ATENDER ALERTA DE MÁXIMA PRIORIDAD (ColaPrioridad.extraerMaximo O(log n)) ---");
        Alerta atendida = sistema.atenderSiguienteAlertaCritica();
        if (atendida == null) {
            System.out.println("No quedan alertas activas pendientes en la ColaPrioridad. Recalculando cola...");
            sistema.recalcularColaAlertas();
            return;
        }
        System.out.println("Alerta extraída de la raíz del Montículo Binario:");
        System.out.println("  " + atendida);
        System.out.println("  Acción recomendada: " + atendida.getRecomendacion());
        System.out.println("  Alertas activas restantes en la ColaPrioridad: " + sistema.getColaAlertasPrioritarias().getTamano());
    }

    private void opcionConsultarMasDeXmm() {
        System.out.print("Ingrese el umbral mínimo de precipitación X en mm (ej. 40.0): ");
        try {
            double umbral = Double.parseDouble(scanner.nextLine().trim());
            mostrarDiasConMasDeXmm(umbral);
        } catch (NumberFormatException e) {
            System.out.println("[!] Valor numérico inválido.");
        }
    }

    private void mostrarDiasConMasDeXmm(double umbral) {
        System.out.printf("--- CONSULTA EN ArbolBST: DÍAS CON MÁS DE %.1f mm DE LLUVIA (DATOS DE EJEMPLO, no reales) ---%n", umbral);
        ListaSimple<ClimaDiario> dias = sistema.consultarDiasConMasDeXmm(umbral);
        if (dias.estaVacia()) {
            System.out.println("No se encontraron registros diarios que superen el umbral indicado.");
            return;
        }
        Nodo<ClimaDiario> actual = dias.getCabeza();
        int cont = 1;
        while (actual != null) {
            System.out.printf(" %3d. %s%n", cont++, actual.getDato());
            actual = actual.getSiguiente();
        }
        System.out.println("Total de días/departamentos encontrados en el ArbolBST: " + dias.getTamano());
    }

    private void opcionConsultarRangoMm() {
        try {
            System.out.print("Ingrese precipitación mínima en mm (ej. 20.0): ");
            double min = Double.parseDouble(scanner.nextLine().trim());
            System.out.print("Ingrese precipitación máxima en mm (ej. 60.0): ");
            double max = Double.parseDouble(scanner.nextLine().trim());
            if (min > max) {
                System.out.println("[!] El valor mínimo no puede ser mayor que el máximo.");
                return;
            }
            ListaSimple<ClimaDiario> dias = sistema.consultarDiasEnRangoMm(min, max);
            System.out.printf("--- RESULTADOS EN RANGO [%.1f mm, %.1f mm] (%d encontrados) ---%n",
                    min, max, dias.getTamano());
            Nodo<ClimaDiario> actual = dias.getCabeza();
            while (actual != null) {
                System.out.println("  " + actual.getDato());
                actual = actual.getSiguiente();
            }
        } catch (NumberFormatException e) {
            System.out.println("[!] Entrada numérica inválida.");
        }
    }

    private void opcionBuscarDepartamento() {
        System.out.print("Ingrese el nombre del departamento a buscar (ej. Piura, Lima, Tacna, Puno): ");
        String nombre = scanner.nextLine().trim();
        mostrarDetalleDepartamento(nombre);
    }

    private void mostrarDetalleDepartamento(String nombre) {
        System.out.println("--- BÚSQUEDA DE DEPARTAMENTO EN TablaHash O(1) (DATOS DE EJEMPLO, no reales) ---");
        Zona zona = sistema.buscarDepartamentoPorNombre(nombre);
        if (zona == null) {
            System.out.println("[!] No se encontró el departamento '" + nombre + "' en la TablaHash.");
            return;
        }
        System.out.println("Datos Geográficos : " + zona);
        Alerta alertaActiva = sistema.obtenerAlertaActivaDepartamento(zona.getDepartamento());
        if (alertaActiva != null) {
            System.out.println("Estado en ColaPrioridad: CON ALERTA ACTIVA (" + alertaActiva.getNivelRiesgo().getEtiqueta() + ")");
        } else {
            System.out.println("Estado en ColaPrioridad: SIN ALERTA ACTIVA (Nivel BAJO - No ingresa a la ColaPrioridad)");
        }

        Climatologia climMarzo = sistema.buscarClimatologia(zona.getDepartamento(), 3);
        if (climMarzo != null) {
            System.out.println("Climatología Mes 3: " + climMarzo);
        }
        System.out.println("Serie diaria y evaluación del Índice de Riesgo R = 0.5*P24 + 0.3*P72 + 0.2*AnomT:");
        ListaSimple<Alerta> evaluaciones = sistema.evaluarHistorialDepartamento(zona.getDepartamento());
        Nodo<Alerta> actual = evaluaciones.getCabeza();
        while (actual != null) {
            Alerta a = actual.getDato();
            System.out.println("  -> " + a);
            System.out.println("     Recomendación: " + a.getRecomendacion());
            actual = actual.getSiguiente();
        }
    }

    private void opcionMostrarJerarquiaTerritorial() {
        System.out.println("--- JERARQUÍA TERRITORIAL NACIONAL (ArbolGeneral - Primer Hijo / Siguiente Hermano) ---");
        ArbolGeneral<String> arbol = sistema.getArbolJerarquiaTerritorial();
        ArbolGeneral.NodoGeneral<String> raiz = arbol.getRaiz();
        if (raiz != null) {
            System.out.println("* " + raiz.getDato());
            ListaSimple<ArbolGeneral.NodoGeneral<String>> regiones = raiz.obtenerHijos();
            Nodo<ArbolGeneral.NodoGeneral<String>> nodoReg = regiones.getCabeza();
            while (nodoReg != null) {
                ArbolGeneral.NodoGeneral<String> reg = nodoReg.getDato();
                ListaSimple<ArbolGeneral.NodoGeneral<String>> deptos = reg.obtenerHijos();
                System.out.printf("  +-- %s (%d departamentos)%n", reg.getDato(), deptos.getTamano());
                Nodo<ArbolGeneral.NodoGeneral<String>> nodoDep = deptos.getCabeza();
                while (nodoDep != null) {
                    System.out.println("       |-- " + nodoDep.getDato().getDato());
                    nodoDep = nodoDep.getSiguiente();
                }
                nodoReg = nodoReg.getSiguiente();
            }
        }
        sistema.registrarEnHistorial("Recorrido ArbolGeneral", "Perú -> Regiones -> 25 Deptos",
                arbol.getTamano() + " nodos jerárquicos");
    }

    private void opcionCambiarEstadoEnfen() {
        System.out.println("--- CAMBIAR ESTADO DEL ENFEN Y RECALCULAR ALERTAS ACTIVAS ---");
        System.out.println("  1. NO ACTIVO  (Factor = " + sistema.getConfiguracionRiesgo().getFactorEnfenNoActivo() + ")");
        System.out.println("  2. VIGILANCIA (Factor = " + sistema.getConfiguracionRiesgo().getFactorEnfenVigilancia() + ")");
        System.out.println("  3. ALERTA     (Factor = " + sistema.getConfiguracionRiesgo().getFactorEnfenAlerta() + ")");
        System.out.print("Elija el nuevo estado (1-3): ");
        String op = scanner.nextLine().trim();
        EstadoEnfen nuevo = switch (op) {
            case "1" -> EstadoEnfen.NO_ACTIVO;
            case "2" -> EstadoEnfen.VIGILANCIA;
            case "3" -> EstadoEnfen.ALERTA;
            default -> null;
        };
        if (nuevo == null) {
            System.out.println("[!] Opción inválida.");
            return;
        }
        sistema.cambiarEstadoEnfen(nuevo);
        System.out.println("Estado ENFEN actualizado a: " + nuevo.getEtiqueta()
                + " (Factor=" + sistema.getConfiguracionRiesgo().obtenerFactorActual() + ").");
        System.out.println("ColaPrioridad recalculada sin duplicados -> Total de alertas activas ahora: "
                + sistema.getColaAlertasPrioritarias().getTamano());
    }

    private void opcionHistorialYDeshacer() {
        System.out.println("--- HISTORIAL DE CONSULTAS (Pila LIFO) ---");
        ListaSimple<ConsultaHistorial> historial = sistema.obtenerHistorialConsultas();
        if (historial.estaVacia()) {
            System.out.println("El historial de consultas está vacío.");
            return;
        }
        Nodo<ConsultaHistorial> actual = historial.getCabeza();
        int idx = 1;
        while (actual != null) {
            System.out.printf(" %2d. %s%n", idx++, actual.getDato());
            actual = actual.getSiguiente();
        }
        System.out.print("\n¿Desea DESHACER (desapilar) la última consulta registrada? (S/N): ");
        String resp = scanner.nextLine().trim();
        if ("S".equalsIgnoreCase(resp) || "SI".equalsIgnoreCase(resp)) {
            ConsultaHistorial deshecha = sistema.deshacerUltimaConsulta();
            System.out.println("Operación deshecha con Pila.desapilar(): " + deshecha);
            System.out.println("Consultas restantes en la Pila: " + sistema.getPilaHistorialConsultas().getTamano());
        }
    }

    /**
     * Ejecuta un recorrido demostrativo completo por consola verificando todas las funciones
     * requeridas en la Fase 1.
     */
    public void ejecutarDemostracionCompleta() {
        mostrarEncabezado();
        System.out.println("\n>>> [DEMO 1/5] Búsqueda de departamentos en TablaHash O(1) (incluyendo nivel BAJO como Tacna):");
        mostrarDetalleDepartamento("Piura");
        mostrarDetalleDepartamento("Tacna");

        System.out.println("\n>>> [DEMO 2/5] Consulta de rango en ArbolBST (días con más de 60.0 mm de lluvia):");
        mostrarDiasConMasDeXmm(60.0);

        System.out.println("\n>>> [DEMO 3/5] Alertas activas en ColaPrioridad (solo MEDIO, ALTO y CRÍTICO; sin nivel BAJO):");
        opcionListarAlertasPrioritarias();

        System.out.println("\n>>> [DEMO 4/5] Extracción de la alerta más crítica y recálculo al cambiar estado ENFEN:");
        opcionAtenderAlertaCritica();
        sistema.cambiarEstadoEnfen(EstadoEnfen.ALERTA);
        System.out.println("Nuevo tope de la ColaPrioridad tras pasar a estado ENFEN ALERTA:");
        System.out.println("  " + sistema.getColaAlertasPrioritarias().verMaximo());

        System.out.println("\n>>> [DEMO 5/5] Historial en Pila LIFO y operación Deshacer (Undo):");
        ListaSimple<ConsultaHistorial> hist = sistema.obtenerHistorialConsultas();
        Nodo<ConsultaHistorial> n = hist.getCabeza();
        while (n != null) {
            System.out.println("  " + n.getDato());
            n = n.getSiguiente();
        }
        ConsultaHistorial deshecha = sistema.deshacerUltimaConsulta();
        System.out.println("  [Undo ejecutado -> Desapilado]: " + deshecha);
    }
}
