package estructuras;

/**
 * Árbol Binario de Búsqueda (BST) genérico implementado con nodos propios.
 * Se utiliza en el sistema para indexar los registros/pronósticos meteorológicos
 * ordenados por milímetros de precipitación y ejecutar consultas de rango eficientes
 * (por ejemplo: "días con más de X mm de lluvia" o entre [min, max]).
 *
 * @param <T> Tipo de elemento comparable almacenado en el árbol.
 */
public class ArbolBST<T extends Comparable<? super T>> {

    /**
     * Nodo interno del Árbol Binario de Búsqueda.
     */
    public static class NodoBST<E> {
        private E dato;
        private NodoBST<E> izquierdo;
        private NodoBST<E> derecho;

        public NodoBST(E dato) {
            this.dato = dato;
        }

        public E getDato() {
            return dato;
        }

        public NodoBST<E> getIzquierdo() {
            return izquierdo;
        }

        public NodoBST<E> getDerecho() {
            return derecho;
        }
    }

    private NodoBST<T> raiz;
    private int tamano;

    /**
     * Crea un Árbol Binario de Búsqueda vacío.
     * Complejidad: O(1)
     */
    public ArbolBST() {
        this.raiz = null;
        this.tamano = 0;
    }

    /**
     * Inserta un nuevo elemento en el árbol respetando el orden natural.
     * Si el elemento es igual según compareTo, se ubica en el subárbol derecho para
     * permitir múltiples días con igual precipitación sin pérdida de registros.
     * Complejidad: O(log n) caso promedio, O(n) peor caso (árbol degenerado).
     *
     * @param elemento Elemento a insertar (no nulo).
     */
    public void insertar(T elemento) {
        if (elemento == null) {
            throw new IllegalArgumentException("No se puede insertar un elemento nulo en el ArbolBST.");
        }
        raiz = insertarRecursivo(raiz, elemento);
        tamano++;
    }

    private NodoBST<T> insertarRecursivo(NodoBST<T> actual, T elemento) {
        if (actual == null) {
            return new NodoBST<>(elemento);
        }
        int cmp = elemento.compareTo(actual.dato);
        if (cmp < 0) {
            actual.izquierdo = insertarRecursivo(actual.izquierdo, elemento);
        } else {
            actual.derecho = insertarRecursivo(actual.derecho, elemento);
        }
        return actual;
    }

    /**
     * Busca un elemento en el árbol que coincida con el criterio dado (compareTo == 0).
     * Complejidad: O(log n) caso promedio, O(n) peor caso.
     *
     * @param criterio Elemento buscado.
     * @return El elemento encontrado en el árbol, o null si no existe.
     */
    public T buscar(T criterio) {
        if (criterio == null) {
            return null;
        }
        NodoBST<T> actual = raiz;
        while (actual != null) {
            int cmp = criterio.compareTo(actual.dato);
            if (cmp == 0) {
                return actual.dato;
            } else if (cmp < 0) {
                actual = actual.izquierdo;
            } else {
                actual = actual.derecho;
            }
        }
        return null;
    }

    /**
     * Verifica si un elemento existe dentro del árbol.
     * Complejidad: O(log n) promedio, O(n) peor caso.
     *
     * @param criterio Elemento a verificar.
     * @return true si se encuentra en el árbol.
     */
    public boolean contiene(T criterio) {
        return buscar(criterio) != null;
    }

    /**
     * Elimina la primera coincidencia del elemento indicado en el árbol.
     * Complejidad: O(log n) promedio, O(n) peor caso.
     *
     * @param elemento Elemento a eliminar.
     * @return true si fue eliminado, false si no se encontró.
     */
    public boolean eliminar(T elemento) {
        if (elemento == null || !contiene(elemento)) {
            return false;
        }
        raiz = eliminarRecursivo(raiz, elemento);
        tamano--;
        return true;
    }

    private NodoBST<T> eliminarRecursivo(NodoBST<T> actual, T elemento) {
        if (actual == null) {
            return null;
        }
        int cmp = elemento.compareTo(actual.dato);
        if (cmp < 0) {
            actual.izquierdo = eliminarRecursivo(actual.izquierdo, elemento);
        } else if (cmp > 0) {
            actual.derecho = eliminarRecursivo(actual.derecho, elemento);
        } else {
            // Nodo encontrado: caso 0 o 1 hijo
            if (actual.izquierdo == null) {
                return actual.derecho;
            }
            if (actual.derecho == null) {
                return actual.izquierdo;
            }
            // Caso 2 hijos: reemplazar por el sucesor inorden (mínimo del subárbol derecho)
            NodoBST<T> sucesor = encontrarMinimo(actual.derecho);
            actual.dato = sucesor.dato;
            actual.derecho = eliminarRecursivo(actual.derecho, sucesor.dato);
        }
        return actual;
    }

    private NodoBST<T> encontrarMinimo(NodoBST<T> nodo) {
        NodoBST<T> actual = nodo;
        while (actual.izquierdo != null) {
            actual = actual.izquierdo;
        }
        return actual;
    }

    /**
     * Realiza una consulta de rango devolviendo todos los elementos en [minimo, maximo]
     * ordenados ascendentemente, podando subárboles que están fuera del rango.
     * Complejidad: O(log n + k) en promedio, donde k es el número de elementos en el rango;
     * O(n) en el peor caso.
     *
     * @param minimo Cota inferior inclusiva.
     * @param maximo Cota superior inclusiva.
     * @return ListaSimple con los elementos dentro del rango.
     */
    public ListaSimple<T> buscarEnRango(T minimo, T maximo) {
        ListaSimple<T> resultado = new ListaSimple<>();
        buscarEnRangoRecursivo(raiz, minimo, maximo, resultado);
        return resultado;
    }

    private void buscarEnRangoRecursivo(NodoBST<T> actual, T minimo, T maximo, ListaSimple<T> resultado) {
        if (actual == null) {
            return;
        }
        // Si el nodo actual es mayor o igual al mínimo, puede haber candidatos en el subárbol izquierdo
        if (actual.dato.compareTo(minimo) >= 0) {
            buscarEnRangoRecursivo(actual.izquierdo, minimo, maximo, resultado);
        }
        // Si está dentro del rango [minimo, maximo], lo agregamos
        if (actual.dato.compareTo(minimo) >= 0 && actual.dato.compareTo(maximo) <= 0) {
            resultado.agregarAlFinal(actual.dato);
        }
        // Si el nodo actual es menor o igual al máximo, puede haber candidatos en el subárbol derecho
        if (actual.dato.compareTo(maximo) <= 0) {
            buscarEnRangoRecursivo(actual.derecho, minimo, maximo, resultado);
        }
    }

    /**
     * Consulta especializada: devuelve todos los elementos mayores o iguales a un umbral dado,
     * podando los subárboles izquierdos cuyos valores sean menores al umbral.
     * Ideal para responder "días con más de X mm de lluvia".
     * Complejidad: O(log n + k) promedio, O(n) peor caso.
     *
     * @param umbral Valor mínimo (inclusivo).
     * @return ListaSimple ordenada ascendentemente con los elementos >= umbral.
     */
    public ListaSimple<T> buscarMayoresOIguales(T umbral) {
        ListaSimple<T> resultado = new ListaSimple<>();
        buscarMayoresRecursivo(raiz, umbral, resultado);
        return resultado;
    }

    private void buscarMayoresRecursivo(NodoBST<T> actual, T umbral, ListaSimple<T> resultado) {
        if (actual == null) {
            return;
        }
        if (actual.dato.compareTo(umbral) >= 0) {
            buscarMayoresRecursivo(actual.izquierdo, umbral, resultado);
            resultado.agregarAlFinal(actual.dato);
            buscarMayoresRecursivo(actual.derecho, umbral, resultado);
        } else {
            // Si el nodo actual es menor al umbral, solo buscamos a la derecha
            buscarMayoresRecursivo(actual.derecho, umbral, resultado);
        }
    }

    /**
     * Devuelve el recorrido In-Orden (ascendente) de todo el árbol.
     * Complejidad: O(n)
     *
     * @return ListaSimple con los elementos ordenados de menor a mayor.
     */
    public ListaSimple<T> recorridoInOrden() {
        ListaSimple<T> lista = new ListaSimple<>();
        inOrdenRecursivo(raiz, lista);
        return lista;
    }

    private void inOrdenRecursivo(NodoBST<T> actual, ListaSimple<T> lista) {
        if (actual == null) {
            return;
        }
        inOrdenRecursivo(actual.izquierdo, lista);
        lista.agregarAlFinal(actual.dato);
        inOrdenRecursivo(actual.derecho, lista);
    }

    /**
     * Devuelve la cantidad de elementos en el árbol.
     * Complejidad: O(1)
     *
     * @return Tamaño del árbol.
     */
    public int getTamano() {
        return tamano;
    }

    /**
     * Verifica si el árbol está vacío.
     * Complejidad: O(1)
     *
     * @return true si no contiene nodos.
     */
    public boolean estaVacio() {
        return raiz == null;
    }

    /**
     * Vacía el árbol por completo.
     * Complejidad: O(1)
     */
    public void limpiar() {
        raiz = null;
        tamano = 0;
    }
}
