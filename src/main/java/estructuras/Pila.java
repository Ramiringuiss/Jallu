package estructuras;

/**
 * Estructura de datos Pila (LIFO: Last In, First Out) implementada con nodos propios.
 * Se utiliza en el sistema para el historial de consultas con funcionalidad de deshacer (undo).
 *
 * @param <T> Tipo de dato almacenado en la pila.
 */
public class Pila<T> {

    private Nodo<T> cima;
    private int tamano;

    /**
     * Crea una pila vacía.
     * Complejidad: O(1)
     */
    public Pila() {
        this.cima = null;
        this.tamano = 0;
    }

    /**
     * Inserta un elemento en la cima de la pila (push).
     * Complejidad: O(1) tiempo y espacio.
     *
     * @param elemento Dato a apilar.
     */
    public void apilar(T elemento) {
        Nodo<T> nuevo = new Nodo<>(elemento);
        nuevo.setSiguiente(cima);
        cima = nuevo;
        tamano++;
    }

    /**
     * Extrae y devuelve el elemento en la cima de la pila (pop).
     * Complejidad: O(1) tiempo y espacio.
     *
     * @return Elemento extraído de la cima.
     * @throws IllegalStateException Si la pila está vacía.
     */
    public T desapilar() {
        if (estaVacia()) {
            throw new IllegalStateException("No se puede desapilar de una pila vacía.");
        }
        T dato = cima.getDato();
        cima = cima.getSiguiente();
        tamano--;
        return dato;
    }

    /**
     * Consulta el elemento en la cima de la pila sin extraerlo (peek).
     * Complejidad: O(1)
     *
     * @return Elemento en la cima.
     * @throws IllegalStateException Si la pila está vacía.
     */
    public T verCima() {
        if (estaVacia()) {
            throw new IllegalStateException("La pila está vacía.");
        }
        return cima.getDato();
    }

    /**
     * Verifica si la pila no contiene elementos.
     * Complejidad: O(1)
     *
     * @return true si está vacía, false en caso contrario.
     */
    public boolean estaVacia() {
        return cima == null;
    }

    /**
     * Devuelve el número de elementos en la pila.
     * Complejidad: O(1)
     *
     * @return Cantidad de elementos apilados.
     */
    public int getTamano() {
        return tamano;
    }

    /**
     * Elimina todos los elementos de la pila.
     * Complejidad: O(1)
     */
    public void limpiar() {
        cima = null;
        tamano = 0;
    }

    /**
     * Devuelve una lista simple con los elementos desde la cima hacia la base
     * para inspección sin destruir la pila.
     * Complejidad: O(n)
     *
     * @return ListaSimple con los elementos en orden LIFO.
     */
    public ListaSimple<T> obtenerElementos() {
        ListaSimple<T> lista = new ListaSimple<>();
        Nodo<T> actual = cima;
        while (actual != null) {
            lista.agregarAlFinal(actual.getDato());
            actual = actual.getSiguiente();
        }
        return lista;
    }
}
