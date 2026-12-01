package estructuras;

/**
 * Nodo simple genérico para estructuras enlazadas lineales (Pila y Cola).
 *
 * @param <T> Tipo de dato almacenado en el nodo.
 */
public class Nodo<T> {

    private T dato;
    private Nodo<T> siguiente;

    /**
     * Constructor del nodo.
     * Complejidad: O(1)
     *
     * @param dato Elemento a almacenar.
     */
    public Nodo(T dato) {
        this.dato = dato;
        this.siguiente = null;
    }

    /**
     * Obtiene el dato almacenado.
     * Complejidad: O(1)
     *
     * @return El dato del nodo.
     */
    public T getDato() {
        return dato;
    }

    /**
     * Modifica el dato almacenado.
     * Complejidad: O(1)
     *
     * @param dato Nuevo dato.
     */
    public void setDato(T dato) {
        this.dato = dato;
    }

    /**
     * Obtiene la referencia al siguiente nodo.
     * Complejidad: O(1)
     *
     * @return Siguiente nodo o null si es el último.
     */
    public Nodo<T> getSiguiente() {
        return siguiente;
    }

    /**
     * Establece la referencia al siguiente nodo.
     * Complejidad: O(1)
     *
     * @param siguiente Nodo siguiente.
     */
    public void setSiguiente(Nodo<T> siguiente) {
        this.siguiente = siguiente;
    }
}
