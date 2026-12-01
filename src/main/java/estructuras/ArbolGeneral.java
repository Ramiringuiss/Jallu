package estructuras;

/**
 * Árbol General (N-ario) genérico implementado mediante la representación
 * "primer hijo / siguiente hermano" con nodos propios.
 * Se utiliza para representar la jerarquía territorial y operativa del Perú:
 * País (Perú) -> Macro-Región Natural (Costa, Sierra, Selva) -> Departamentos -> Capitales.
 *
 * @param <T> Tipo de dato almacenado en cada nodo jerárquico.
 */
public class ArbolGeneral<T> {

    /**
     * Nodo interno de un Árbol General con punteros a primerHijo y siguienteHermano.
     */
    public static class NodoGeneral<E> {
        private E dato;
        private NodoGeneral<E> primerHijo;
        private NodoGeneral<E> siguienteHermano;

        public NodoGeneral(E dato) {
            this.dato = dato;
        }

        public E getDato() {
            return dato;
        }

        public void setDato(E dato) {
            this.dato = dato;
        }

        public NodoGeneral<E> getPrimerHijo() {
            return primerHijo;
        }

        public NodoGeneral<E> getSiguienteHermano() {
            return siguienteHermano;
        }

        /**
         * Agrega un nodo hijo al final de la lista de hijos de este nodo.
         * Complejidad: O(k) donde k es el número de hijos directos de este nodo.
         *
         * @param datoHijo Valor del nuevo hijo.
         * @return El NodoGeneral creado para el hijo.
         */
        public NodoGeneral<E> agregarHijo(E datoHijo) {
            NodoGeneral<E> nuevo = new NodoGeneral<>(datoHijo);
            if (primerHijo == null) {
                primerHijo = nuevo;
            } else {
                NodoGeneral<E> actual = primerHijo;
                while (actual.siguienteHermano != null) {
                    actual = actual.siguienteHermano;
                }
                actual.siguienteHermano = nuevo;
            }
            return nuevo;
        }

        /**
         * Devuelve una lista simple con los hijos directos de este nodo.
         * Complejidad: O(k) donde k es la cantidad de hijos directos.
         *
         * @return ListaSimple de nodos hijos.
         */
        public ListaSimple<NodoGeneral<E>> obtenerHijos() {
            ListaSimple<NodoGeneral<E>> hijos = new ListaSimple<>();
            NodoGeneral<E> actual = primerHijo;
            while (actual != null) {
                hijos.agregarAlFinal(actual);
                actual = actual.siguienteHermano;
            }
            return hijos;
        }
    }

    private NodoGeneral<T> raiz;
    private int tamano;

    /**
     * Crea un árbol general vacío.
     * Complejidad: O(1)
     */
    public ArbolGeneral() {
        this.raiz = null;
        this.tamano = 0;
    }

    /**
     * Crea un árbol general con un dato raíz inicial.
     * Complejidad: O(1)
     *
     * @param datoRaiz Elemento raíz.
     */
    public ArbolGeneral(T datoRaiz) {
        this.raiz = new NodoGeneral<>(datoRaiz);
        this.tamano = 1;
    }

    /**
     * Establece o reemplaza la raíz del árbol.
     * Complejidad: O(1)
     *
     * @param datoRaiz Dato para la raíz.
     * @return Nodo raíz creado.
     */
    public NodoGeneral<T> establecerRaiz(T datoRaiz) {
        this.raiz = new NodoGeneral<>(datoRaiz);
        this.tamano = 1;
        return this.raiz;
    }

    /**
     * Inserta un nuevo hijo bajo el nodo que contiene {@code datoPadre}.
     * Complejidad: O(n) donde n es el total de nodos del árbol.
     *
     * @param datoPadre Dato del nodo padre existente.
     * @param datoHijo  Dato del nuevo nodo hijo.
     * @return true si encontró al padre e insertó el hijo, false en caso contrario.
     */
    public boolean insertarHijo(T datoPadre, T datoHijo) {
        NodoGeneral<T> nodoPadre = buscarNodo(datoPadre);
        if (nodoPadre == null) {
            return false;
        }
        nodoPadre.agregarHijo(datoHijo);
        tamano++;
        return true;
    }

    /**
     * Busca el primer nodo cuyo dato sea igual al valor buscado (recorrido DFS preorden).
     * Complejidad: O(n) en el peor caso.
     *
     * @param dato Valor a buscar.
     * @return El NodoGeneral correspondiente o null si no existe.
     */
    public NodoGeneral<T> buscarNodo(T dato) {
        return buscarRecursivo(raiz, dato);
    }

    private NodoGeneral<T> buscarRecursivo(NodoGeneral<T> actual, T dato) {
        if (actual == null) {
            return null;
        }
        if ((actual.dato == null && dato == null)
                || (actual.dato != null && actual.dato.equals(dato))) {
            return actual;
        }
        NodoGeneral<T> encontradoEnHijos = buscarRecursivo(actual.primerHijo, dato);
        if (encontradoEnHijos != null) {
            return encontradoEnHijos;
        }
        return buscarRecursivo(actual.siguienteHermano, dato);
    }

    /**
     * Verifica si un dato existe en algún nodo del árbol.
     * Complejidad: O(n)
     *
     * @param dato Elemento a buscar.
     * @return true si está presente.
     */
    public boolean contiene(T dato) {
        return buscarNodo(dato) != null;
    }

    /**
     * Recorrido en Pre-Orden (profundidad: raíz antes que subárboles).
     * Complejidad: O(n)
     *
     * @return ListaSimple con todos los datos en pre-orden.
     */
    public ListaSimple<T> recorridoPreOrden() {
        ListaSimple<T> resultado = new ListaSimple<>();
        preOrdenRecursivo(raiz, resultado);
        return resultado;
    }

    private void preOrdenRecursivo(NodoGeneral<T> actual, ListaSimple<T> resultado) {
        if (actual == null) {
            return;
        }
        resultado.agregarAlFinal(actual.dato);
        NodoGeneral<T> hijo = actual.primerHijo;
        while (hijo != null) {
            preOrdenRecursivo(hijo, resultado);
            hijo = hijo.siguienteHermano;
        }
    }

    /**
     * Recorrido por Niveles (anchura / BFS) apoyándose en la estructura propia {@link Cola}.
     * Complejidad: O(n)
     *
     * @return ListaSimple con los datos visitados nivel por nivel.
     */
    public ListaSimple<T> recorridoPorNiveles() {
        ListaSimple<T> resultado = new ListaSimple<>();
        if (raiz == null) {
            return resultado;
        }
        Cola<NodoGeneral<T>> cola = new Cola<>();
        cola.encolar(raiz);
        while (!cola.estaVacia()) {
            NodoGeneral<T> actual = cola.desencolar();
            resultado.agregarAlFinal(actual.dato);
            NodoGeneral<T> hijo = actual.primerHijo;
            while (hijo != null) {
                cola.encolar(hijo);
                hijo = hijo.siguienteHermano;
            }
        }
        return resultado;
    }

    /**
     * Obtiene el nodo raíz del árbol.
     * Complejidad: O(1)
     *
     * @return Nodo raíz.
     */
    public NodoGeneral<T> getRaiz() {
        return raiz;
    }

    /**
     * Obtiene el número total de nodos registrados.
     * Complejidad: O(1)
     *
     * @return Cantidad de nodos.
     */
    public int getTamano() {
        return tamano;
    }

    /**
     * Indica si el árbol está vacío.
     * Complejidad: O(1)
     *
     * @return true si no tiene raíz.
     */
    public boolean estaVacio() {
        return raiz == null;
    }
}
