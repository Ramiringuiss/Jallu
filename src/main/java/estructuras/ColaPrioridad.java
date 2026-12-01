package estructuras;

/**
 * Cola de Prioridad genérica implementada mediante un Montículo Binario de Máximos (Max-Heap)
 * con nodos propios doblemente enlazados (padre, hijoIzquierdo, hijoDerecho).
 * Los elementos con mayor prioridad según {@link Comparable#compareTo(Object)} se ubican en la raíz
 * y se extraen primero (por ejemplo, alertas críticas antes que altas, medias o bajas).
 *
 * @param <T> Tipo de elemento comparable.
 */
public class ColaPrioridad<T extends Comparable<? super T>> {

    /**
     * Nodo interno para el montículo binario explícito.
     */
    private static class NodoMonticulo<E> {
        E dato;
        NodoMonticulo<E> padre;
        NodoMonticulo<E> izquierdo;
        NodoMonticulo<E> derecho;

        NodoMonticulo(E dato) {
            this.dato = dato;
        }
    }

    private NodoMonticulo<T> raiz;
    private int tamano;

    /**
     * Crea una cola de prioridad vacía.
     * Complejidad: O(1)
     */
    public ColaPrioridad() {
        this.raiz = null;
        this.tamano = 0;
    }

    /**
     * Inserta un elemento en el montículo binario y restaura la propiedad de Max-Heap
     * flotando el nodo hacia arriba (sift-up).
     * Complejidad: O(log n) donde n es el número de elementos en el montículo.
     *
     * @param elemento Elemento a insertar (no nulo).
     */
    public void insertar(T elemento) {
        if (elemento == null) {
            throw new IllegalArgumentException("No se permiten elementos nulos en la ColaPrioridad.");
        }
        NodoMonticulo<T> nuevo = new NodoMonticulo<>(elemento);
        tamano++;
        if (raiz == null) {
            raiz = nuevo;
            return;
        }
        // Localizar el padre de la nueva posición (tamano) usando los bits del índice en O(log n)
        NodoMonticulo<T> padre = obtenerPadreDePosicion(tamano);
        nuevo.padre = padre;
        if ((tamano & 1) == 0) {
            padre.izquierdo = nuevo;
        } else {
            padre.derecho = nuevo;
        }
        flotar(nuevo);
    }

    /**
     * Extrae y devuelve el elemento de mayor prioridad (la raíz del Max-Heap).
     * Reemplaza la raíz con el último nodo del nivel inferior y lo hunde (sift-down).
     * Complejidad: O(log n)
     *
     * @return Elemento de mayor prioridad.
     * @throws IllegalStateException Si la cola de prioridad está vacía.
     */
    public T extraerMaximo() {
        if (estaVacia()) {
            throw new IllegalStateException("La cola de prioridad está vacía.");
        }
        T maximo = raiz.dato;
        if (tamano == 1) {
            raiz = null;
            tamano = 0;
            return maximo;
        }
        NodoMonticulo<T> ultimo = obtenerNodoEnPosicion(tamano);
        raiz.dato = ultimo.dato;
        if (ultimo.padre.izquierdo == ultimo) {
            ultimo.padre.izquierdo = null;
        } else {
            ultimo.padre.derecho = null;
        }
        ultimo.padre = null;
        tamano--;
        hundir(raiz);
        return maximo;
    }

    /**
     * Consulta el elemento de mayor prioridad sin extraerlo.
     * Complejidad: O(1)
     *
     * @return Elemento en la raíz del montículo.
     * @throws IllegalStateException Si la cola de prioridad está vacía.
     */
    public T verMaximo() {
        if (estaVacia()) {
            throw new IllegalStateException("La cola de prioridad está vacía.");
        }
        return raiz.dato;
    }

    /**
     * Verifica si la cola de prioridad está vacía.
     * Complejidad: O(1)
     *
     * @return true si no hay elementos.
     */
    public boolean estaVacia() {
        return tamano == 0;
    }

    /**
     * Obtiene la cantidad de elementos almacenados.
     * Complejidad: O(1)
     *
     * @return Tamaño actual del montículo.
     */
    public int getTamano() {
        return tamano;
    }

    /**
     * Alias de {@link #getTamano()} que devuelve la cantidad de elementos almacenados.
     * Complejidad: O(1)
     *
     * @return Tamaño actual del montículo.
     */
    public int tamanio() {
        return tamano;
    }

    /**
     * Vacía todos los elementos de la cola de prioridad.
     * Complejidad: O(1)
     */
    public void limpiar() {
        raiz = null;
        tamano = 0;
    }

    /**
     * Devuelve una lista con todos los elementos ordenados de mayor a menor prioridad
     * sin alterar el montículo original (clona los elementos en un montículo auxiliar).
     * Complejidad: O(n log n)
     *
     * @return ListaSimple ordenada por prioridad descendente.
     */
    public ListaSimple<T> obtenerElementosOrdenados() {
        ColaPrioridad<T> copia = new ColaPrioridad<>();
        clonarRecursivo(raiz, copia);
        ListaSimple<T> resultado = new ListaSimple<>();
        while (!copia.estaVacia()) {
            resultado.agregarAlFinal(copia.extraerMaximo());
        }
        return resultado;
    }

    /**
     * Auxiliar para copiar nodos a un montículo temporal.
     * Complejidad: O(n log n)
     */
    private void clonarRecursivo(NodoMonticulo<T> actual, ColaPrioridad<T> destino) {
        if (actual == null) {
            return;
        }
        destino.insertar(actual.dato);
        clonarRecursivo(actual.izquierdo, destino);
        clonarRecursivo(actual.derecho, destino);
    }

    /**
     * Restaura la propiedad de Max-Heap subiendo el nodo mientras sea mayor que su padre.
     * Complejidad: O(log n)
     */
    private void flotar(NodoMonticulo<T> nodo) {
        NodoMonticulo<T> actual = nodo;
        while (actual.padre != null && actual.dato.compareTo(actual.padre.dato) > 0) {
            T temp = actual.dato;
            actual.dato = actual.padre.dato;
            actual.padre.dato = temp;
            actual = actual.padre;
        }
    }

    /**
     * Restaura la propiedad de Max-Heap bajando el nodo hacia el mayor de sus hijos.
     * Complejidad: O(log n)
     */
    private void hundir(NodoMonticulo<T> nodo) {
        NodoMonticulo<T> actual = nodo;
        while (actual.izquierdo != null) {
            NodoMonticulo<T> hijoMayor = actual.izquierdo;
            if (actual.derecho != null && actual.derecho.dato.compareTo(hijoMayor.dato) > 0) {
                hijoMayor = actual.derecho;
            }
            if (actual.dato.compareTo(hijoMayor.dato) >= 0) {
                break;
            }
            T temp = actual.dato;
            actual.dato = hijoMayor.dato;
            hijoMayor.dato = temp;
            actual = hijoMayor;
        }
    }

    /**
     * Localiza el padre de una posición 1-indexada en el árbol binario completo
     * leyendo la representación binaria de la posición.
     * Complejidad: O(log n)
     */
    private NodoMonticulo<T> obtenerPadreDePosicion(int posicion) {
        return obtenerNodoEnPosicion(posicion >> 1);
    }

    /**
     * Localiza el nodo en una posición 1-indexada navegando desde la raíz según los bits
     * del índice (después del bit más significativo: 0 = izquierda, 1 = derecha).
     * Complejidad: O(log n)
     */
    private NodoMonticulo<T> obtenerNodoEnPosicion(int posicion) {
        NodoMonticulo<T> actual = raiz;
        int bitMasSignificativo = Integer.highestOneBit(posicion);
        int mascara = bitMasSignificativo >> 1;
        while (mascara > 0) {
            if ((posicion & mascara) == 0) {
                actual = actual.izquierdo;
            } else {
                actual = actual.derecho;
            }
            mascara >>= 1;
        }
        return actual;
    }
}
