package estructuras;

/**
 * Implementación propia de una Lista Enlazada Simple genérica basada en nodos.
 * Reemplaza el uso de colecciones de java.util dentro de las capas de estructuras
 * y lógica del sistema.
 *
 * @param <T> Tipo de elementos almacenados en la lista.
 */
public class ListaSimple<T> {

    private Nodo<T> cabeza;
    private Nodo<T> cola;
    private int tamano;

    /**
     * Crea una lista vacía.
     * Complejidad: O(1)
     */
    public ListaSimple() {
        this.cabeza = null;
        this.cola = null;
        this.tamano = 0;
    }

    /**
     * Agrega un elemento al final de la lista manteniendo un puntero a la cola.
     * Complejidad: O(1)
     *
     * @param elemento Elemento a insertar.
     */
    public void agregarAlFinal(T elemento) {
        Nodo<T> nuevo = new Nodo<>(elemento);
        if (estaVacia()) {
            cabeza = nuevo;
            cola = nuevo;
        } else {
            cola.setSiguiente(nuevo);
            cola = nuevo;
        }
        tamano++;
    }

    /**
     * Agrega un elemento al inicio de la lista.
     * Complejidad: O(1)
     *
     * @param elemento Elemento a insertar.
     */
    public void agregarAlInicio(T elemento) {
        Nodo<T> nuevo = new Nodo<>(elemento);
        if (estaVacia()) {
            cabeza = nuevo;
            cola = nuevo;
        } else {
            nuevo.setSiguiente(cabeza);
            cabeza = nuevo;
        }
        tamano++;
    }

    /**
     * Obtiene el elemento en la posición indicada (índice basado en 0).
     * Complejidad: O(n) en el peor caso al recorrer los nodos.
     *
     * @param indice Posición solicitada (0 <= indice < tamano).
     * @return El elemento en la posición dada.
     * @throws IndexOutOfBoundsException Si el índice está fuera de rango.
     */
    public T obtener(int indice) {
        if (indice < 0 || indice >= tamano) {
            throw new IndexOutOfBoundsException("Índice fuera de rango: " + indice);
        }
        Nodo<T> actual = cabeza;
        for (int i = 0; i < indice; i++) {
            actual = actual.getSiguiente();
        }
        return actual.getDato();
    }

    /**
     * Elimina la primera aparición del elemento indicado usando equals().
     * Complejidad: O(n)
     *
     * @param elemento Elemento a eliminar.
     * @return true si se encontró y eliminó, false en caso contrario.
     */
    public boolean eliminar(T elemento) {
        if (estaVacia()) {
            return false;
        }
        if ((cabeza.getDato() == null && elemento == null)
                || (cabeza.getDato() != null && cabeza.getDato().equals(elemento))) {
            cabeza = cabeza.getSiguiente();
            if (cabeza == null) {
                cola = null;
            }
            tamano--;
            return true;
        }
        Nodo<T> actual = cabeza;
        while (actual.getSiguiente() != null) {
            T datoSig = actual.getSiguiente().getDato();
            if ((datoSig == null && elemento == null)
                    || (datoSig != null && datoSig.equals(elemento))) {
                if (actual.getSiguiente() == cola) {
                    cola = actual;
                }
                actual.setSiguiente(actual.getSiguiente().getSiguiente());
                tamano--;
                return true;
            }
            actual = actual.getSiguiente();
        }
        return false;
    }

    /**
     * Verifica si un elemento existe en la lista.
     * Complejidad: O(n)
     *
     * @param elemento Elemento a buscar.
     * @return true si está presente, false en caso contrario.
     */
    public boolean contiene(T elemento) {
        Nodo<T> actual = cabeza;
        while (actual != null) {
            if ((actual.getDato() == null && elemento == null)
                    || (actual.getDato() != null && actual.getDato().equals(elemento))) {
                return true;
            }
            actual = actual.getSiguiente();
        }
        return false;
    }

    /**
     * Devuelve el nodo cabeza para iteración directa en O(1) por paso.
     * Complejidad: O(1)
     *
     * @return Nodo cabeza de la lista.
     */
    public Nodo<T> getCabeza() {
        return cabeza;
    }

    /**
     * Devuelve la cantidad de elementos en la lista.
     * Complejidad: O(1)
     *
     * @return Tamaño de la lista.
     */
    public int getTamano() {
        return tamano;
    }

    /**
     * Indica si la lista está vacía.
     * Complejidad: O(1)
     *
     * @return true si no tiene elementos.
     */
    public boolean estaVacia() {
        return tamano == 0;
    }

    /**
     * Vacía todos los elementos de la lista.
     * Complejidad: O(1)
     */
    public void limpiar() {
        cabeza = null;
        cola = null;
        tamano = 0;
    }
}
