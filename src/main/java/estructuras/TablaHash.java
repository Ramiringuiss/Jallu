package estructuras;

/**
 * Tabla Hash genérica implementada desde cero con manejo de colisiones mediante
 * Encadenamiento Separado (Separate Chaining) usando nodos propios y redimensionamiento
 * dinámico (rehashing) cuando el factor de carga supera 0.75.
 * Se utiliza para buscar departamentos por nombre y climatologías por clave compuesta en O(1) promedio.
 *
 * @param <K> Tipo de la clave.
 * @param <V> Tipo del valor asociado.
 */
public class TablaHash<K, V> {

    /**
     * Nodo interno para las listas de colisión en cada cubeta (bucket).
     */
    private static class NodoHash<K, V> {
        K clave;
        V valor;
        NodoHash<K, V> siguiente;

        NodoHash(K clave, V valor) {
            this.clave = clave;
            this.valor = valor;
        }
    }

    private static final int CAPACIDAD_INICIAL = 31;
    private static final double FACTOR_CARGA_MAXIMO = 0.75;

    private NodoHash<K, V>[] tabla;
    private int capacidad;
    private int tamano;

    /**
     * Crea una tabla hash con capacidad inicial por defecto (31 cubetas).
     * Complejidad: O(1)
     */
    @SuppressWarnings("unchecked")
    public TablaHash() {
        this.capacidad = CAPACIDAD_INICIAL;
        this.tabla = (NodoHash<K, V>[]) new NodoHash[capacidad];
        this.tamano = 0;
    }

    /**
     * Crea una tabla hash con una capacidad inicial personalizada.
     * Complejidad: O(m) donde m es la capacidad inicial.
     *
     * @param capacidadInicial Número inicial de cubetas.
     */
    @SuppressWarnings("unchecked")
    public TablaHash(int capacidadInicial) {
        this.capacidad = Math.max(7, capacidadInicial);
        this.tabla = (NodoHash<K, V>[]) new NodoHash[this.capacidad];
        this.tamano = 0;
    }

    /**
     * Calcula el índice de la cubeta para una clave dada asegurando un valor no negativo.
     * Complejidad: O(1)
     */
    private int calcularIndice(K clave, int cap) {
        int hash = clave.hashCode() & 0x7fffffff;
        return hash % cap;
    }

    /**
     * Inserta un par clave-valor o actualiza el valor si la clave ya existe.
     * Si el factor de carga supera el umbral (0.75), redimensiona la tabla automáticamente.
     * Complejidad: O(1) tiempo amortizado/promedio; O(n) en el peor caso si todas las claves colisionan.
     *
     * @param clave Clave de búsqueda (no nula).
     * @param valor Valor a asociar.
     */
    public void insertar(K clave, V valor) {
        if (clave == null) {
            throw new IllegalArgumentException("La clave no puede ser nula en TablaHash.");
        }
        if ((double) (tamano + 1) / capacidad > FACTOR_CARGA_MAXIMO) {
            redimensionar(capacidad * 2 + 1);
        }
        int indice = calcularIndice(clave, capacidad);
        NodoHash<K, V> actual = tabla[indice];
        while (actual != null) {
            if (actual.clave.equals(clave)) {
                actual.valor = valor;
                return;
            }
            actual = actual.siguiente;
        }
        NodoHash<K, V> nuevo = new NodoHash<>(clave, valor);
        nuevo.siguiente = tabla[indice];
        tabla[indice] = nuevo;
        tamano++;
    }

    /**
     * Busca y devuelve el valor asociado a la clave indicada.
     * Complejidad: O(1) caso promedio; O(n) peor caso.
     *
     * @param clave Clave a buscar.
     * @return Valor asociado, o null si la clave no existe.
     */
    public V obtener(K clave) {
        if (clave == null) {
            return null;
        }
        int indice = calcularIndice(clave, capacidad);
        NodoHash<K, V> actual = tabla[indice];
        while (actual != null) {
            if (actual.clave.equals(clave)) {
                return actual.valor;
            }
            actual = actual.siguiente;
        }
        return null;
    }

    /**
     * Verifica si una clave está registrada en la tabla hash.
     * Complejidad: O(1) caso promedio; O(n) peor caso.
     *
     * @param clave Clave a consultar.
     * @return true si la clave existe.
     */
    public boolean contieneClave(K clave) {
        return obtener(clave) != null;
    }

    /**
     * Elimina una clave y su valor asociado de la tabla hash.
     * Complejidad: O(1) caso promedio; O(n) peor caso.
     *
     * @param clave Clave a eliminar.
     * @return El valor eliminado, o null si la clave no existía.
     */
    public V eliminar(K clave) {
        if (clave == null) {
            return null;
        }
        int indice = calcularIndice(clave, capacidad);
        NodoHash<K, V> actual = tabla[indice];
        NodoHash<K, V> anterior = null;
        while (actual != null) {
            if (actual.clave.equals(clave)) {
                if (anterior == null) {
                    tabla[indice] = actual.siguiente;
                } else {
                    anterior.siguiente = actual.siguiente;
                }
                tamano--;
                return actual.valor;
            }
            anterior = actual;
            actual = actual.siguiente;
        }
        return null;
    }

    /**
     * Duplica la capacidad de la tabla y reubica todas las entradas existentes (rehashing).
     * Complejidad: O(n + m) donde n es el número de elementos y m la nueva capacidad.
     */
    @SuppressWarnings("unchecked")
    private void redimensionar(int nuevaCapacidad) {
        NodoHash<K, V>[] nuevaTabla = (NodoHash<K, V>[]) new NodoHash[nuevaCapacidad];
        for (int i = 0; i < capacidad; i++) {
            NodoHash<K, V> actual = tabla[i];
            while (actual != null) {
                NodoHash<K, V> siguiente = actual.siguiente;
                int nuevoIndice = calcularIndice(actual.clave, nuevaCapacidad);
                actual.siguiente = nuevaTabla[nuevoIndice];
                nuevaTabla[nuevoIndice] = actual;
                actual = siguiente;
            }
        }
        this.tabla = nuevaTabla;
        this.capacidad = nuevaCapacidad;
    }

    /**
     * Devuelve todas las claves almacenadas en la tabla hash.
     * Complejidad: O(n + m) donde n es el número de elementos y m la capacidad.
     *
     * @return ListaSimple con todas las claves.
     */
    public ListaSimple<K> obtenerClaves() {
        ListaSimple<K> claves = new ListaSimple<>();
        for (int i = 0; i < capacidad; i++) {
            NodoHash<K, V> actual = tabla[i];
            while (actual != null) {
                claves.agregarAlFinal(actual.clave);
                actual = actual.siguiente;
            }
        }
        return claves;
    }

    /**
     * Devuelve todos los valores almacenados en la tabla hash.
     * Complejidad: O(n + m)
     *
     * @return ListaSimple con todos los valores.
     */
    public ListaSimple<V> obtenerValores() {
        ListaSimple<V> valores = new ListaSimple<>();
        for (int i = 0; i < capacidad; i++) {
            NodoHash<K, V> actual = tabla[i];
            while (actual != null) {
                valores.agregarAlFinal(actual.valor);
                actual = actual.siguiente;
            }
        }
        return valores;
    }

    /**
     * Obtiene la cantidad de pares clave-valor almacenados.
     * Complejidad: O(1)
     *
     * @return Número de elementos.
     */
    public int getTamano() {
        return tamano;
    }

    /**
     * Verifica si la tabla hash está vacía.
     * Complejidad: O(1)
     *
     * @return true si no hay elementos.
     */
    public boolean estaVacia() {
        return tamano == 0;
    }

    /**
     * Vacía todas las entradas de la tabla hash.
     * Complejidad: O(m) donde m es la capacidad actual.
     */
    @SuppressWarnings("unchecked")
    public void limpiar() {
        this.tabla = (NodoHash<K, V>[]) new NodoHash[capacidad];
        this.tamano = 0;
    }
}
