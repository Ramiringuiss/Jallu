package estructuras;

/**
 * Estructura de datos Cola (FIFO: First In, First Out) implementada con nodos propios.
 * Permite procesar elementos en orden de llegada y sirve de soporte para recorridos
 * en anchura (BFS) en árboles.
 *
 * @param <T> Tipo de dato almacenado en la cola.
 */
public class Cola<T> {

    private Nodo<T> frente;
    private Nodo<T> fin;
    private int tamano;

    /**
     * Crea una cola vacía.
     * Complejidad: O(1)
     */
    public Cola() {
        this.frente = null;
        this.fin = null;
        this.tamano = 0;
    }

    /**
     * Inserta un elemento al final de la cola (enqueue).
     * Complejidad: O(1) gracias al puntero de fin.
     *
     * @param elemento Dato a encolar.
     */
    public void encolar(T elemento) {
        Nodo<T> nuevo = new Nodo<>(elemento);
        if (estaVacia()) {
            frente = nuevo;
            fin = nuevo;
        } else {
            fin.setSiguiente(nuevo);
            fin = nuevo;
        }
        tamano++;
    }

    /**
     * Extrae y devuelve el elemento al frente de la cola (dequeue).
     * Complejidad: O(1)
     *
     * @return Elemento extraído del frente.
     * @throws IllegalStateException Si la cola está vacía.
     */
    public T desencolar() {
        if (estaVacia()) {
            throw new IllegalStateException("No se puede desencolar de una cola vacía.");
        }
        T dato = frente.getDato();
        frente = frente.getSiguiente();
        if (frente == null) {
            fin = null;
        }
        tamano--;
        return dato;
    }

    /**
     * Consulta el elemento al frente sin extraerlo (peek).
     * Complejidad: O(1)
     *
     * @return Elemento en el frente de la cola.
     * @throws IllegalStateException Si la cola está vacía.
     */
    public T verFrente() {
        if (estaVacia()) {
            throw new IllegalStateException("La cola está vacía.");
        }
        return frente.getDato();
    }

    /**
     * Verifica si la cola está vacía.
     * Complejidad: O(1)
     *
     * @return true si no contiene elementos.
     */
    public boolean estaVacia() {
        return frente == null;
    }

    /**
     * Devuelve la cantidad de elementos en la cola.
     * Complejidad: O(1)
     *
     * @return Número de elementos.
     */
    public int getTamano() {
        return tamano;
    }

    /**
     * Vacía la cola por completo.
     * Complejidad: O(1)
     */
    public void limpiar() {
        frente = null;
        fin = null;
        tamano = 0;
    }
}
