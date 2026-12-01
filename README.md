# Sistema de Alerta y Prevención ante El Niño (Perú)

Proyecto académico del curso de **Estructura de Datos** desarrollado en **Java 17** con **Maven** (listo para abrir y ejecutar en **Apache NetBeans**).

> [!IMPORTANT]
> **Separación Estricta entre Datos de Ejemplo y Datos Reales:**
> - **Modo Ejemplo (`FuenteDatos.EJEMPLO`):** Usa exclusivamente los archivos `zonas_DATOS_DE_EJEMPLO_NO_REALES.csv`, `clima_diario_DATOS_DE_EJEMPLO_NO_REALES.csv`, `climatologia_DATOS_DE_EJEMPLO_NO_REALES.csv` y `umbrales_lluvia_DATOS_DE_EJEMPLO_NO_REALES.csv`, mostrando un banner amarillo de advertencia.
> - **Modo Reales (`FuenteDatos.REALES`):** Usa exclusivamente los archivos `zonas.csv`, `clima_diario.csv`, `climatologia.csv` y `umbrales_lluvia.csv` generados a partir de **Open-Meteo**, mostrando la fecha/hora de última actualización y el crédito oficial. **Nunca se mezclan datos de ejemplo con datos reales en el mismo mapa.**

> [!WARNING]
> **Metodología de Categorías de Intensidad por Percentiles (SENAMHI Cajamarca, sección 5.4) y Carácter Académico:**
> - Las categorías de intensidad de precipitación diaria (`Ligera`, `Moderada`, `Fuerte`, `Muy fuerte` y `Extraordinaria`) siguen la metodología de percentiles sobre días lluviosos de **SENAMHI Dirección Regional de Cajamarca, *"Determinación de umbrales de temperatura y precipitación de la cuenca del río Chicama"*, sección 5.4**.
> - **Aclaración importante:** **NO se usan los valores numéricos en milímetros del documento de SENAMHI** (ya que corresponden únicamente a estaciones meteorológicas puntuales de la cuenca del río Chicama). En nuestro sistema, los percentiles anuales $P_{50}$, $P_{90}$, $P_{95}$ y $P_{99}$ de cada departamento (`datos/umbrales_lluvia.csv`) están calculados sobre el **reanálisis ERA5** en el punto de la capital departamental considerando días lluviosos $\ge 1.0\text{ mm}$ (**SENAMHI usa $0.1\text{ mm}$** en estaciones de superficie), por lo que **no coinciden numéricamente con los umbrales de estaciones del SENAMHI**.

---

## 1. Arquitectura de Paquetes

| Paquete | Responsabilidad Principal | Restricción de Colecciones |
| :--- | :--- | :--- |
| `estructuras` | Implementación desde cero con nodos propios de `Pila<T>`, `Cola<T>`, `ColaPrioridad<T>` (montículo binario Max-Heap), `ArbolBST<T>`, `ArbolGeneral<T>`, `TablaHash<K, V>` y `ListaSimple<T>`. | **0% `java.util`** (sin `Stack`, `Queue`, `PriorityQueue`, `TreeMap`, `HashMap`, `LinkedList` ni `ArrayList`). |
| `modelo` | Entidades del dominio (`Zona`, `ClimaDiario`, `Climatologia`, `UmbralLluvia`, `CategoriaLluvia`, `Alerta`, `ConfiguracionRiesgo`, `ConsultaHistorial`, `DepartamentoMapa`, `NivelRiesgo`, `EstadoEnfen`, `FuenteDatos`, `Macrozona`). | Sin colecciones de `java.util`. |
| `logica` | Motor matemático (`CalculadorRiesgo`) y orquestador de estructuras y fuentes de datos (`SistemaAlertaNino`). | Solo usa las estructuras genéricas propias del paquete `estructuras`. |
| `datos` | Lector CSV (`LectorCSV`), lector GeoJSON (`LectorGeoJson`), cliente HTTP (`ClienteHttp`, `ClienteHttpJava`), descargador de Open-Meteo (`DescargadorDatos`), configuración externa (`CargadorConfiguracion`) y generador sintético (`GeneradorDatosEjemplo`). | Uso de `ArrayList` permitido únicamente en las capas de `datos` y `vista`. |
| `vista` | Interfaz gráfica Swing con `SwingWorker` (`VentanaPrincipal` y `PanelMapaPeru`) y menú de consola (`MenuConsola`). | Uso de `ArrayList` permitido únicamente en `vista` y `datos`. |

---

## 2. Sustentación para el Profesor: ¿Qué Estructura de Datos se usa dónde y por qué?

### 2.1. `TablaHash<K, V>` (con Encadenamiento Separado y Rehashing Dinámico)
- **¿Dónde se usa?**
  - `tablaZonasPorNombre`: indexa los 25 departamentos del Perú usando su nombre normalizado (sin tildes y en mayúsculas) como clave (`String -> Zona`).
  - `tablaPoligonosPorDepartamento`: vincula cada departamento normalizado con su geometría `Path2D.Double` del GeoJSON (`String -> DepartamentoMapa`).
  - `tablaClimatologia`: indexa los 300 registros históricos mensuales (25 departamentos $\times$ 12 meses) mediante la clave compuesta `"DEPARTAMENTO#MES"` (`String -> Climatologia`).
  - `tablaUmbralesLluviaPorDepartamento`: indexa los umbrales anuales de precipitación por percentiles ($P_{50}, P_{90}, P_{95}, P_{99}$) de cada departamento (`String -> UmbralLluvia`).
  - `tablaClimaPorDepartamento`: agrupa la serie diaria de cada departamento (`String -> ListaSimple<ClimaDiario>`).
  - `tablaAlertasActivasPorDepartamento` y `tablaEvaluacionActualPorDepartamento`: mantiene en $\mathcal{O}(1)$ la evaluación actual del mapa y garantiza que exista a lo sumo **una alerta activa por departamento** (sin duplicados).
- **Complejidad (Big O):**
  - Inserción (`insertar`), búsqueda (`obtener`) y eliminación (`eliminar`): $\mathcal{O}(1)$ tiempo promedio amortizado; $\mathcal{O}(n)$ en el peor caso.
  - Redimensionamiento (`redimensionar` cuando el factor de carga supera $0.75$): $\mathcal{O}(n + m)$.

### 2.2. `ColaPrioridad<T>` (Montículo Binario de Máximos / Max-Heap con Nodos Propios)
- **¿Dónde se usa?**
  - En `SistemaAlertaNino.colaAlertasPrioritarias` y en la pestaña **"Alertas Activas"**: almacena exclusivamente las **alertas activas** (`Alerta`) cuyo nivel de riesgo alcanza o supera `nivel_minimo_alerta` (por defecto `MEDIO`, es decir, niveles **MEDIO**, **ALTO** y **CRÍTICO**). Los departamentos en nivel **BAJO** aparecen coloreados en verde en el mapa y en las búsquedas por nombre, pero no entran en la `ColaPrioridad`.
- **Complejidad (Big O):**
  - Consultar alerta más crítica (`verMaximo`): $\mathcal{O}(1)$.
  - Insertar nueva alerta (`insertar` con `flotar` / *sift-up*): $\mathcal{O}(\log n)$.
  - Atender/extraer alerta más crítica (`extraerMaximo` con `hundir` / *sift-down*): $\mathcal{O}(\log n)$.

### 2.3. `ArbolBST<T>` (Árbol Binario de Búsqueda)
- **¿Dónde se usa?**
  - En `SistemaAlertaNino.arbolPronosticosLluvia`: indexa los registros diarios (`ClimaDiario`) ordenados por milímetros de precipitación (`precip_mm`) para responder consultas de rango (*"días con más de $X$ mm"* o en $[min, max]$). También ordena cronológicamente las fechas disponibles del selector de mapa en `obtenerFechasDisponibles()`.
- **Complejidad (Big O):**
  - Inserción, búsqueda y eliminación: $\mathcal{O}(\log n)$ promedio; $\mathcal{O}(n)$ peor caso.
  - Consulta de rango (`buscarMayoresOIguales`, `buscarEnRango`): $\mathcal{O}(\log n + k)$ promedio.

### 2.4. `Pila<T>` (Estructura LIFO con Nodos Propios)
- **¿Dónde se usa?**
  - En `SistemaAlertaNino.pilaHistorialConsultas` y en la pestaña **"Historial de Consultas"**: almacena cada operación o consulta realizada y permite **deshacer (undo)** la última acción con `desapilar()`.
- **Complejidad (Big O):**
  - `apilar`, `desapilar` y `verCima`: $\mathcal{O}(1)$.

### 2.5. `ArbolGeneral<T>` y `Cola<T>` (Jerarquía Territorial N-aria y Recorrido BFS)
- **¿Dónde se usa?**
  - En `SistemaAlertaNino.arbolJerarquiaTerritorial`: modela la jerarquía `PERÚ -> Región Natural (Costa, Sierra, Selva) -> 25 Departamentos -> Capitales` usando punteros "primer hijo / siguiente hermano" y recorrido por niveles (BFS) con `Cola<T>`.
- **Complejidad (Big O):**
  - `Cola.encolar` y `Cola.desencolar`: $\mathcal{O}(1)$.
  - `ArbolGeneral.recorridoPreOrden` y `ArbolGeneral.recorridoPorNiveles`: $\mathcal{O}(n)$.

---

## 3. Integración de Datos Reales con Open-Meteo y Categorías de Intensidad de Lluvia (SENAMHI Sección 5.4)

### 3.1. Fuente, Licencia y Límites de Uso
- **Proveedor:** [Weather data by Open-Meteo.com](https://open-meteo.com/) (API gratuita sin clave para uso académico / no comercial).
- **Licencia de los datos meteorológicos:** **Creative Commons Attribution 4.0 International (CC BY 4.0)**.
- **Endpoints utilizados en `DescargadorDatos`:**
  - **Historial (1995–2025 dividido en 7 tramos de 5 años: `1995-1999`, `2000-2004`, `2005-2009`, `2010-2014`, `2015-2019`, `2020-2024` y `2025`):**
    `https://archive-api.open-meteo.com/v1/archive?latitude=LAT&longitude=LON&start_date=INICIO&end_date=FIN&daily=precipitation_sum,temperature_2m_max,temperature_2m_min&timezone=America/Lima`
  - **Pronóstico (16 días + 7 días pasados para calcular $P_{72}$):**
    `https://api.open-meteo.com/v1/forecast?latitude=LAT&longitude=LON&daily=precipitation_sum,temperature_2m_max,temperature_2m_min&timezone=America/Lima&forecast_days=16&past_days=7`
- **Respeto de límites de tasa, manejo de HTTP 429 y reanudación en disco:**
  - **Timeout:** 20 s para pronósticos y **60 s** para peticiones históricas por tramos (`java.net.http.HttpClient`).
  - **Pausas preventivas:** **2 segundos** entre peticiones normales (tramos) y **5 segundos entre departamentos** en la descarga histórica.
  - **Manejo de HTTP 429 (límite de uso) y errores:** registra en consola el código HTTP y el cuerpo de la respuesta (extrayendo el campo JSON `"reason"` de Open-Meteo y el encabezado `Retry-After`), diferenciando claramente entre `"límite de uso del servidor (429)"`, `"tiempo de espera agotado"` y `"sin conexión a internet"`. Ante un 429 o error de red, espera **60 segundos** (o el valor de `Retry-After` si es mayor) y reintenta **hasta 4 veces con espera creciente** ($60\text{ s}, 120\text{ s}, 180\text{ s}, 240\text{ s}$).
  - **Guardado inmediato por departamento y reanudación (`datos/cache_historial`):** apenas termina cada departamento, guarda su avance en `datos/cache_historial` y actualiza `datos/climatologia.csv` y `datos/umbrales_lluvia.csv`.

### 3.2. Metodología de Categorías de Intensidad Basadas en Percentiles (SENAMHI Cajamarca, sección 5.4)
- **Referencia metodológica:**
  **SENAMHI Dirección Regional de Cajamarca, *"Determinación de umbrales de temperatura y precipitación de la cuenca del río Chicama"*, sección 5.4**.
- **Cálculo de percentiles anuales sobre días lluviosos (`datos/umbrales_lluvia.csv`):**
  - Para cada departamento, y **sin necesidad de volver a descargar** (utilizando `datos/cache_historial`), se calculan los percentiles anuales **$P_{50}$, $P_{90}$, $P_{95}$ y $P_{99}$** de la precipitación diaria considerando únicamente los **días lluviosos** (`precip_mm >= umbral_dia_lluvioso`, configurable en `datos/configuracion_riesgo.properties` con **`1.0 mm` por defecto**; cabe anotar que **SENAMHI utiliza `0.1 mm`** como umbral de día con precipitación en estaciones convencionales de superficie).
  - Los umbrales calculados se guardan en el archivo independiente `datos/umbrales_lluvia.csv` (`departamento,p50,p90,p95,p99`) sin modificar `datos/climatologia.csv`.
  - **Aclaración metodológica fundamental:**
    1. **NO se utilizan los valores numéricos publicados en el documento del SENAMHI**, dado que dichos valores fueron determinados para estaciones meteorológicas específicas de la cuenca del río Chicama.
    2. **Nuestros percentiles ($P_{50}, P_{90}, P_{95}, P_{99}$) están calculados sobre series de reanálisis ERA5** (en grilla de $\sim 9\text{–}25\text{ km}$) en la coordenada del punto de la capital departamental, y no sobre pluviómetros puntuales en tierra, **por lo que no coinciden numéricamente con los umbrales de estaciones del SENAMHI**.
- **Categorías de la lluvia de 24 horas y frase de SENAMHI en el panel de detalle (`CategoriaLluvia`):**
  1. **Ligera** (hasta $P_{50}$): `"Lluvia ligera para esta zona"`
  2. **Moderada** ($P_{50}$ a $P_{90}$): `"Lluvia moderada para esta zona"`
  3. **Fuerte** ($P_{90}$ a $P_{95}$): `"Lluvia fuerte para esta zona"`
  4. **Muy fuerte** ($P_{95}$ a $P_{99}$): `"Lluvia muy fuerte para esta zona"`
  5. **Extraordinaria** (desde $P_{99}$): `"Lluvia extraordinaria para esta zona"`
- **Tope configurable por categoría (`datos/configuracion_riesgo.properties`):**
  - Por defecto:
    - **Ligera** (`tope.categoria.ligera=MEDIO`) y **Moderada** (`tope.categoria.moderada=MEDIO`) limitan el nivel de riesgo como máximo a **MEDIO**.
    - **Fuerte** (`tope.categoria.fuerte=ALTO`) limita el nivel de riesgo como máximo a **ALTO**.
    - **Muy fuerte** (`tope.categoria.muy_fuerte=CRITICO`) y **Extraordinaria** (`tope.categoria.extraordinaria=CRITICO`) permiten alcanzar **CRÍTICO**.
  - El valor original del índice $R$ **no cambia**. Si el nivel calculado por $R$ se ve reducido por el tope de la categoría, el panel de detalle muestra:
    **`"Nivel limitado: la lluvia es de categoría X para este departamento"`**.

### 3.3. Factor ENFEN y Pisos Absolutos de Lluvia por Macrozona
- En lugar de aplicar un factor o piso único nacional, los 25 departamentos se agrupan en 4 macrozonas editables en `datos/configuracion_riesgo.properties`:
  - **NORTE:** Tumbes, Piura, Lambayeque, La Libertad, Cajamarca (recibe el factor del estado ENFEN actual: `1.00` No Activo, `1.10` Vigilancia, `1.25` Alerta).
  - **CENTRO:** Áncash, Lima, Callao, Ica, Huánuco, Pasco, Junín, Huancavelica (`1.00` por defecto, editable).
  - **SUR:** Arequipa, Moquegua, Tacna, Puno, Cusco, Apurímac, Ayacucho, Madre de Dios (`1.00` por defecto, editable).
  - **AMAZONÍA:** Loreto, Ucayali, San Martín, Amazonas (`1.00` por defecto, editable).
- **Pisos absolutos de lluvia por macrozona (`lluvia_24h_minima_alto.<macrozona>`, `lluvia_24h_minima_critico.<macrozona>`, `lluvia_72h_minima_critico.<macrozona>`):**
  - Configurables independientemente para **Norte, Centro, Sur y Amazonía** en `datos/configuracion_riesgo.properties`.
  - **Nota técnica:** Los valores iniciales son **provisionales** y están comentados en el archivo de configuración indicando que deben tomarse de las tablas de umbrales del documento técnico de SENAMHI y estudios regionales homólogos.

### 3.4. Avisos Meteorológicos Oficiales de SENAMHI (`AvisoSenamhi`)
- El panel **"Aviso meteorológico oficial vigente (Senamhi)"** permite registrar avisos oficiales manualmente **por departamento** o **por macrozona** indicando: número de aviso, nivel cromático (`Verde` = BAJO, `Amarillo` = MEDIO, `Naranja` = ALTO, `Rojo` = CRÍTICO), fecha de inicio y fecha de fin. Los avisos se guardan en `datos/configuracion_riesgo.properties`.
- **Regla del máximo:** El nivel mostrado en el mapa y en la `ColaPrioridad` de alertas es el **MÁXIMO** entre el nivel calculado por el sistema y el nivel del aviso oficial vigente en esa fecha. Si lo define el aviso oficial, el panel de detalle indica: **`"Nivel establecido por Aviso Senamhi N° X (vigente hasta FECHA)"`** y muestra aparte el nivel calculado por el sistema.
- **Avisos vencidos:** Si la fecha de fin del aviso es anterior a la fecha evaluada, el aviso **no se aplica** y se muestra explícitamente como **VENCIDO**.
- **Advertencia de discrepancia:** Si el nivel calculado por el modelo es `BAJO` y existe un aviso oficial vigente `Naranja` o `Rojo`, el panel muestra de forma destacada:
  **`"El pronóstico del modelo no refleja el aviso oficial. Siga las indicaciones de Senamhi e INDECI."`**

---

## 4. Cartografía GeoJSON y Usabilidad de la Interfaz Swing (Fase 2 Mejorada)

- **Archivo:** `/datos/peru_departamental_simple.geojson` (25 *features*, propiedades `NOMBDEP` y `FIRST_IDDP`).
- **Fuente y Licencia:** [github.com/juaneladio/peru-geojson](https://github.com/juaneladio/peru-geojson), bajo licencia **Mozilla Public License 2.0 (MPL 2.0)**.
- **Mejoras de usabilidad en `VentanaPrincipal` y `PanelMapaPeru`:**
  - **Selectores intuitivos con tooltips:** Selector de los 25 departamentos con **autocompletado al escribir** (manteniendo internamente la búsqueda en `TablaHash`), filtro por **Región** (`Todas`, `Norte`, `Centro`, `Sur`, `Amazonía`), selector de **Fecha del mapa** en formato legible (`"Mar 10 nov 2026 · hoy"`) con botones `"◀ día anterior"`, `"día siguiente ▶"` y `"Hoy"`, y selector **"Ver en el mapa"** (`Riesgo`, `Lluvia en 24 h (mm)` y `Temperatura máxima (°C)`).
  - **Panel de detalle en español claro:** Cartel superior con ícono y nivel (`🟢 BAJO`, `🟡 MEDIO`, `🟠 ALTO`, `🔴 CRÍTICO`), categoría de lluvia con redacción de SENAMHI (*"Lluvia fuerte para esta zona"*) y umbrales del departamento en mm ($P_{50}, P_{90}, P_{95}, P_{99}$), aviso `"Nivel limitado: la lluvia es de categoría X para este departamento"` cuando aplica, frase en lenguaje natural (*"Se estiman..."*), sección **"Qué hacer"** con viñetas, dos barras visuales de comparación, bloque desplegable **"Ver detalles técnicos"** cerrado por defecto y botón **"¿Cómo leer este mapa?"**.
  - **Pestaña "Estructuras de Datos":** Muestra en vivo el estado, elementos clave y complejidad Big O de `ColaPrioridad`, `Pila`, `ArbolBST`, `TablaHash` y `ArbolGeneral` para la sustentación académica.

---

## 5. Ejecución del Proyecto

- **Compilar y ejecutar las pruebas JUnit 5 (con límite de 5 segundos por prueba, sin red):**
  ```bash
  mvn test
  ```
- **Iniciar la Interfaz Gráfica Swing (Fases 2 y 3):**
  ```bash
  mvn exec:java -Dexec.mainClass="vista.VentanaPrincipal"
  ```
