(() => {
    "use strict";

    const COLORES_NIVEL = {
        CRITICO: "#dc2626",
        ALTO: "#ea580c",
        MEDIO: "#eab308",
        BAJO: "#2e7d32"
    };

    const NOMBRES_MESES = [
        "", "enero", "febrero", "marzo", "abril", "mayo", "junio",
        "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"
    ];

    const estado = {
        mapa: null,
        geoJsonActual: null,
        capaGeoJson: null,
        capasPorDepto: new Map(),
        evaluacionesPorDepto: new Map(),
        capaSeleccionada: null,
        departamentoSeleccionado: null,
        contextoUbicacionActual: null,
        marcadorUsuario: null,
        circuloUsuario: null
    };

    const el = {
        badgeFuente: document.getElementById("badge-fuente"),
        subtituloEstado: document.getElementById("subtitulo-estado"),
        countCritico: document.getElementById("count-critico"),
        countAlto: document.getElementById("count-alto"),
        countMedio: document.getElementById("count-medio"),
        btnActualizar: document.getElementById("btn-actualizar"),
        btnUbicacion: document.getElementById("btn-ubicacion"),
        bannerAviso: document.getElementById("banner-aviso"),
        panelDetalle: document.getElementById("panel-detalle"),
        detalleVacio: document.getElementById("detalle-vacio"),
        detalleContenido: document.getElementById("detalle-contenido"),
        listaAlertasActivas: document.getElementById("lista-alertas-activas")
    };

    document.addEventListener("DOMContentLoaded", inicializar);

    async function inicializar() {
        inicializarMapa();
        el.btnActualizar.addEventListener("click", manejarActualizarDatosReales);
        el.btnUbicacion.addEventListener("click", manejarMiUbicacion);

        try {
            const [datosAlertas, datosGeoJson] = await Promise.all([
                obtenerJson("/api/alertas"),
                obtenerJson("/api/geojson")
            ]);

            estado.geoJsonActual = datosGeoJson;
            cargarResumenAlertas(datosAlertas);
            pintarMapaGeoJson(datosGeoJson, true);
            renderizarListaAlertasInicial(datosAlertas.alertasActivas || []);
        } catch (err) {
            mostrarAviso(
                "No se pudieron cargar los datos iniciales del sistema: " + err.message,
                "error"
            );
        }
    }

    function inicializarMapa() {
        estado.mapa = L.map("mapa-peru", {
            center: [-9.19, -75.015],
            zoom: 5,
            minZoom: 4,
            maxZoom: 14
        });

        L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
            attribution: "&copy; OpenStreetMap contributors"
        }).addTo(estado.mapa);
    }

    function cargarResumenAlertas(datos) {
        const evaluaciones = datos.evaluaciones || [];
        estado.evaluacionesPorDepto.clear();
        for (const ev of evaluaciones) {
            estado.evaluacionesPorDepto.set(normalizarClave(ev.departamento), ev);
        }

        const resumen = datos.resumen || {};
        el.countCritico.textContent = resumen.critico ?? 0;
        el.countAlto.textContent = resumen.alto ?? 0;
        el.countMedio.textContent = resumen.medio ?? 0;

        const esEjemplo = datos.fuenteDatos === "EJEMPLO";
        el.badgeFuente.textContent = datos.fuenteDatosEtiqueta || datos.fuenteDatos || "Sistema";
        el.badgeFuente.className = "pill " + (esEjemplo ? "pill-ejemplo" : "pill-reales");

        const fecha = datos.fechaEvaluada ? `Fecha evaluada: ${datos.fechaEvaluada}` : "";
        const enfen = datos.estadoEnfenEtiqueta ? `ENFEN: ${datos.estadoEnfenEtiqueta}` : "";
        el.subtituloEstado.textContent = [fecha, enfen, datos.comunicadoEnfen]
            .filter(Boolean)
            .join(" · ");

        if (esEjemplo && datos.mensajeEstadoDatos) {
            mostrarAviso(datos.mensajeEstadoDatos, "warning");
        }
    }

    function pintarMapaGeoJson(geojson, ajustarVista = false) {
        if (estado.capaGeoJson) {
            estado.mapa.removeLayer(estado.capaGeoJson);
        }
        estado.capasPorDepto.clear();
        const clavePrevia = estado.departamentoSeleccionado
            ? normalizarClave(estado.departamentoSeleccionado)
            : null;
        estado.capaSeleccionada = null;

        estado.capaGeoJson = L.geoJSON(geojson, {
            style: (feature) => {
                const clave = normalizarClave(feature?.properties?.NOMBDEP || "");
                return estiloDepartamento(feature, clavePrevia !== null && clave === clavePrevia);
            },
            onEachFeature: (feature, layer) => {
                const nombreGeo = feature?.properties?.NOMBDEP || "Desconocido";
                const clave = normalizarClave(nombreGeo);
                estado.capasPorDepto.set(clave, layer);
                if (clavePrevia !== null && clave === clavePrevia) {
                    estado.capaSeleccionada = layer;
                }

                const evalDepto = estado.evaluacionesPorDepto.get(clave);
                const nombreMostrar = evalDepto ? evalDepto.departamento : formatearTitulo(nombreGeo);
                const nivelTexto = evalDepto ? evalDepto.nivelRiesgoEtiqueta : "Sin datos";
                const indiceTexto = evalDepto ? `R = ${formatearNumero(evalDepto.indiceRiesgo)}/100` : "";

                layer.bindTooltip(
                    `<strong>${escaparHtml(nombreMostrar)}</strong><br>${escaparHtml(nivelTexto)} ${escaparHtml(indiceTexto)}`,
                    { sticky: true }
                );

                layer.on({
                    mouseover: () => {
                        if (layer !== estado.capaSeleccionada) {
                            layer.setStyle({ weight: 2.5, color: "#0f172a", fillOpacity: 0.85 });
                        }
                    },
                    mouseout: () => {
                        if (layer !== estado.capaSeleccionada) {
                            estado.capaGeoJson.resetStyle(layer);
                        }
                    },
                    click: () => {
                        seleccionarCapaDepartamento(clave);
                        cargarPronosticoDepartamento(nombreMostrar);
                    }
                });
            }
        }).addTo(estado.mapa);

        if (ajustarVista) {
            const limites = estado.capaGeoJson.getBounds();
            if (limites.isValid()) {
                estado.mapa.fitBounds(limites, { padding: [16, 16] });
            }
        }
    }

    function estiloDepartamento(feature, seleccionado) {
        const nombreGeo = feature?.properties?.NOMBDEP || "";
        const evalDepto = estado.evaluacionesPorDepto.get(normalizarClave(nombreGeo));
        const nivel = evalDepto?.nivelRiesgo || "BAJO";
        const color = COLORES_NIVEL[nivel] || COLORES_NIVEL.BAJO;

        return {
            fillColor: color,
            fillOpacity: seleccionado ? 0.86 : 0.68,
            color: seleccionado ? "#0f172a" : "#ffffff",
            weight: seleccionado ? 3 : 1.2,
            opacity: 1
        };
    }

    function seleccionarCapaDepartamento(claveNormalizada) {
        if (estado.capaSeleccionada && estado.capaGeoJson) {
            estado.capaGeoJson.resetStyle(estado.capaSeleccionada);
        }
        const nuevaCapa = estado.capasPorDepto.get(claveNormalizada) || null;
        estado.capaSeleccionada = nuevaCapa;
        if (nuevaCapa) {
            nuevaCapa.setStyle(estiloDepartamento(nuevaCapa.feature, true));
            if (!L.Browser.ie && !L.Browser.opera && !L.Browser.edge) {
                nuevaCapa.bringToFront();
            }
        }
    }

    function renderizarListaAlertasInicial(alertasActivas) {
        if (!alertasActivas.length) {
            el.listaAlertasActivas.innerHTML = "<p>No hay alertas activas por encima del umbral mínimo.</p>";
            return;
        }

        const top = alertasActivas.slice(0, 8);
        const itemsHtml = top.map((a) => `
            <button type="button" class="alerta-item-btn" data-depto="${escaparHtml(a.departamento)}">
                <div>
                    <div class="alerta-item-nombre">${escaparHtml(a.departamento)}</div>
                    <div class="alerta-item-meta">
                        ${escaparHtml(a.macrozona || a.regionNatural || "")} · Lluvia 24h: ${formatearNumero(a.precip24Mm)} mm
                    </div>
                </div>
                <span class="pill ${clasePillNivel(a.nivelRiesgo)}">${escaparHtml(a.nivelRiesgoEtiqueta)}</span>
            </button>
        `).join("");

        el.listaAlertasActivas.innerHTML = `
            <h3>Alertas prioritarias (${alertasActivas.length})</h3>
            ${itemsHtml}
        `;

        el.listaAlertasActivas.querySelectorAll(".alerta-item-btn").forEach((btn) => {
            btn.addEventListener("click", () => {
                const depto = btn.getAttribute("data-depto");
                const clave = normalizarClave(depto);
                seleccionarCapaDepartamento(clave);
                enfocarDepartamentoEnMapa(clave);
                cargarPronosticoDepartamento(depto);
            });
        });
    }

    async function cargarPronosticoDepartamento(departamento, contextoUbicacion = null) {
        estado.departamentoSeleccionado = departamento;
        estado.contextoUbicacionActual = contextoUbicacion;
        el.detalleVacio.classList.add("oculto");
        el.detalleContenido.classList.remove("oculto");
        el.detalleContenido.innerHTML = `<p class="cargando-detalle">Cargando pronóstico de ${escaparHtml(departamento)}...</p>`;

        try {
            const detalle = await obtenerJson(`/api/pronostico/${encodeURIComponent(departamento)}`);
            renderizarDetalleDepartamento(detalle, contextoUbicacion);
            if (window.innerWidth <= 960) {
                el.panelDetalle.scrollIntoView({ behavior: "smooth", block: "start" });
            }
        } catch (err) {
            el.detalleContenido.innerHTML = `
                <div class="bloque-info">
                    <h3>No se pudo cargar el pronóstico</h3>
                    <p>${escaparHtml(err.message)}</p>
                </div>
            `;
        }
    }

    function renderizarDetalleDepartamento(detalle, contextoUbicacion) {
        const alerta = detalle.alertaActual;
        const clim = detalle.climatologiaMesActual;
        const umbrales = detalle.umbralesLluvia;
        const serie = detalle.pronosticoDiario || [];

        const nivel = alerta?.nivelRiesgo || "BAJO";
        const nivelEtiqueta = alerta?.nivelRiesgoEtiqueta || "BAJO";
        const colorSenamhi = alerta?.colorSenamhi || "Verde";

        const badgeDistanciaHtml = contextoUbicacion
            ? `<div class="badge-distancia">A ${formatearNumero(contextoUbicacion.distanciaKm)} km de tu posición GPS</div>`
            : "";

        const avisoSenamhiHtml = alerta?.establecidoPorAvisoSenamhi && alerta?.mensajeAvisoSenamhi
            ? `<div class="aviso-senamhi-box">${escaparHtml(alerta.mensajeAvisoSenamhi)}</div>`
            : "";

        const subtitulo = [
            detalle.capital ? `Capital: ${detalle.capital}` : "",
            detalle.regionNatural ? `Región: ${detalle.regionNatural}` : "",
            detalle.macrozona ? `Macrozona: ${detalle.macrozona}` : ""
        ].filter(Boolean).join(" · ");

        const climHtml = clim ? `
            <div class="bloque-info">
                <h3>Climatología histórica (${escaparHtml(NOMBRES_MESES[clim.mes] || "mes " + clim.mes)})</h3>
                <div class="clim-grid">
                    <div>Lluvia media diaria: <strong>${formatearNumero(clim.precipMediaMm)} mm</strong></div>
                    <div>Tmáx media: <strong>${formatearNumero(clim.tmaxMediaC)} °C</strong></div>
                    <div>Percentil 90: <strong>${formatearNumero(clim.p90Mm)} mm</strong></div>
                    <div>Percentil 95: <strong>${formatearNumero(clim.p95Mm)} mm</strong></div>
                </div>
            </div>
        ` : "";

        const umbralesHtml = umbrales ? `
            <div class="bloque-info">
                <h3>Umbrales anuales de lluvia (SENAMHI)</h3>
                <div class="clim-grid">
                    <div>P50 (Ligera): <strong>&le; ${formatearNumero(umbrales.p50Mm)} mm</strong></div>
                    <div>P90 (Fuerte): <strong>${formatearNumero(umbrales.p90Mm)} mm</strong></div>
                    <div>P95 (Muy fuerte): <strong>${formatearNumero(umbrales.p95Mm)} mm</strong></div>
                    <div>P99 (Extraord.): <strong>&ge; ${formatearNumero(umbrales.p99Mm)} mm</strong></div>
                </div>
            </div>
        ` : "";

        const filasSerieHtml = serie.map((dia) => `
            <tr>
                <td>${escaparHtml(dia.fecha)}</td>
                <td>${formatearNumero(dia.precip24Mm)}</td>
                <td>${formatearNumero(dia.precip72Mm)}</td>
                <td>${formatearNumero(dia.tmaxC)}</td>
                <td><span class="pill pill-compacto ${clasePillNivel(dia.nivelRiesgo)}">${escaparHtml(dia.nivelRiesgoEtiqueta)}</span></td>
            </tr>
        `).join("");

        const serieHtml = serie.length ? `
            <div class="bloque-info">
                <h3>Evolución diaria (${serie.length} días)</h3>
                <div class="tabla-scroll">
                    <table class="tabla-pronostico">
                        <thead>
                            <tr>
                                <th>Fecha</th>
                                <th>24h (mm)</th>
                                <th>72h (mm)</th>
                                <th>Tmáx (°C)</th>
                                <th>Nivel</th>
                            </tr>
                        </thead>
                        <tbody>${filasSerieHtml}</tbody>
                    </table>
                </div>
            </div>
        ` : "";

        el.detalleContenido.innerHTML = `
            <div class="detalle-header">
                ${badgeDistanciaHtml}
                <div class="detalle-titulo-fila">
                    <h2>${escaparHtml(detalle.departamento)}</h2>
                    <span class="pill ${detalle.alertaActiva ? "pill-critico" : "pill-bajo"}">
                        ${detalle.alertaActiva ? "Alerta activa" : "Sin alerta activa"}
                    </span>
                </div>
                <p class="detalle-subtitulo">${escaparHtml(subtitulo)}</p>
            </div>

            <div class="nivel-banner ${claseBannerNivel(nivel)}">
                <span>Riesgo ${escaparHtml(nivelEtiqueta)} (${escaparHtml(colorSenamhi)})</span>
                <span class="nivel-indice">Índice R: ${alerta ? formatearNumero(alerta.indiceRiesgo) : "-"}/100</span>
            </div>

            ${avisoSenamhiHtml}

            <div class="metricas-grid">
                <div class="metrica-card">
                    <div class="metrica-label">Lluvia 24h</div>
                    <div class="metrica-valor">${alerta ? formatearNumero(alerta.precip24Mm) + " mm" : "-"}</div>
                    <div class="metrica-extra">${escaparHtml(alerta?.categoriaLluvia || "")}</div>
                </div>
                <div class="metrica-card">
                    <div class="metrica-label">Acumulado 72h</div>
                    <div class="metrica-valor">${alerta ? formatearNumero(alerta.precip72Mm) + " mm" : "-"}</div>
                    <div class="metrica-extra">${escaparHtml(alerta?.fecha || "")}</div>
                </div>
                <div class="metrica-card">
                    <div class="metrica-label">Temp. Máxima</div>
                    <div class="metrica-valor">${alerta ? formatearNumero(alerta.tmaxC) + " °C" : "-"}</div>
                    <div class="metrica-extra">ENFEN: ${escaparHtml(alerta?.estadoEnfen || "-")}</div>
                </div>
                <div class="metrica-card">
                    <div class="metrica-label">Intensidad</div>
                    <div class="metrica-valor">${escaparHtml(alerta?.categoriaLluvia || "-")}</div>
                    <div class="metrica-extra">${escaparHtml(alerta?.fraseSenamhiLluvia || "")}</div>
                </div>
            </div>

            <div class="bloque-info">
                <h3>Recomendación</h3>
                <p>${escaparHtml(alerta?.recomendacion || "Mantener seguimiento del pronóstico local.")}</p>
            </div>

            ${climHtml}
            ${umbralesHtml}
            ${serieHtml}
        `;
    }

    async function manejarActualizarDatosReales() {
        establecerEstadoBoton(el.btnActualizar, true, "Actualizando...");
        mostrarAviso(
            "Actualizando datos reales (puede tardar unos segundos)...",
            "info",
            true
        );

        try {
            const resp = await fetch("/api/actualizar", { method: "POST" });
            const resultado = await resp.json().catch(() => ({}));
            if (!resp.ok || resultado.exito === false) {
                throw new Error(resultado.error || resultado.mensaje || `HTTP ${resp.status}`);
            }

            const datosAlertas = await obtenerJson("/api/alertas");
            cargarResumenAlertas(datosAlertas);
            if (estado.geoJsonActual) {
                pintarMapaGeoJson(estado.geoJsonActual, false);
            }

            if (estado.departamentoSeleccionado) {
                await cargarPronosticoDepartamento(
                    estado.departamentoSeleccionado,
                    estado.contextoUbicacionActual
                );
            } else {
                renderizarListaAlertasInicial(datosAlertas.alertasActivas || []);
            }

            mostrarAviso(
                resultado.mensaje || "Datos reales descargados y mapa actualizado correctamente.",
                "info"
            );
        } catch (err) {
            mostrarAviso(
                "No se pudieron actualizar los datos reales: " + err.message,
                "error"
            );
        } finally {
            establecerEstadoBoton(el.btnActualizar, false, "Actualizar datos reales");
        }
    }

    function manejarMiUbicacion() {
        if (!("geolocation" in navigator)) {
            mostrarAviso(
                "Tu navegador no soporta geolocalización GPS. Selecciona un departamento directamente en el mapa.",
                "error"
            );
            return;
        }

        establecerEstadoBoton(el.btnUbicacion, true, "Ubicando...");

        navigator.geolocation.getCurrentPosition(
            async (posicion) => {
                const { latitude: lat, longitude: lon } = posicion.coords;
                try {
                    const datosUbicacion = await obtenerJson(
                        `/api/ubicacion?lat=${encodeURIComponent(lat)}&lon=${encodeURIComponent(lon)}`
                    );
                    mostrarUbicacionEnMapa(lat, lon, datosUbicacion);
                } catch (err) {
                    mostrarAviso(
                        "No se pudo consultar tu ubicación en el servidor: " + err.message,
                        "error"
                    );
                } finally {
                    restaurarBotonUbicacion();
                }
            },
            (error) => {
                restaurarBotonUbicacion();
                mostrarAviso(traducirErrorGeolocalizacion(error), "error");
            },
            {
                enableHighAccuracy: true,
                timeout: 10000,
                maximumAge: 60000
            }
        );
    }

    function mostrarUbicacionEnMapa(lat, lon, datosUbicacion) {
        if (estado.marcadorUsuario) {
            estado.mapa.removeLayer(estado.marcadorUsuario);
        }
        if (estado.circuloUsuario) {
            estado.mapa.removeLayer(estado.circuloUsuario);
        }

        estado.circuloUsuario = L.circleMarker([lat, lon], {
            radius: 11,
            color: "#0284c7",
            weight: 2,
            fillColor: "#38bdf8",
            fillOpacity: 0.35
        }).addTo(estado.mapa);

        const depto = datosUbicacion.departamento;
        const nivel = datosUbicacion.alertaActual?.nivelRiesgoEtiqueta || "BAJO";
        const distancia = formatearNumero(datosUbicacion.distanciaKm);

        estado.marcadorUsuario = L.marker([lat, lon])
            .addTo(estado.mapa)
            .bindPopup(
                `<strong>Tu ubicación</strong><br>` +
                `Departamento más cercano: <strong>${escaparHtml(depto)}</strong><br>` +
                `Distancia a capital: ${distancia} km<br>` +
                `Nivel actual: <strong>${escaparHtml(nivel)}</strong>`
            )
            .openPopup();

        const clave = normalizarClave(depto);
        seleccionarCapaDepartamento(clave);

        const capaDepto = estado.capasPorDepto.get(clave);
        if (capaDepto) {
            const bounds = capaDepto.getBounds().extend([lat, lon]);
            estado.mapa.fitBounds(bounds, { padding: [36, 36], maxZoom: 8 });
        } else {
            estado.mapa.setView([lat, lon], 7);
        }

        mostrarAviso(
            `Ubicación detectada: ${depto} (a ${distancia} km de la capital departamental).`,
            "info"
        );

        cargarPronosticoDepartamento(depto, { distanciaKm: datosUbicacion.distanciaKm });
    }

    function enfocarDepartamentoEnMapa(claveNormalizada) {
        const capa = estado.capasPorDepto.get(claveNormalizada);
        if (capa) {
            estado.mapa.fitBounds(capa.getBounds(), { padding: [32, 32], maxZoom: 8 });
        }
    }

    function restaurarBotonUbicacion() {
        establecerEstadoBoton(el.btnUbicacion, false, "Mi ubicación");
    }

    function establecerEstadoBoton(boton, cargando, texto) {
        boton.disabled = cargando;
        const icono = boton.querySelector(".btn-icono");
        const spinner = boton.querySelector(".btn-spinner");
        const etiqueta = boton.querySelector(".btn-texto");
        if (icono) {
            icono.classList.toggle("oculto", cargando);
        }
        if (spinner) {
            spinner.classList.toggle("oculto", !cargando);
        }
        if (etiqueta) {
            etiqueta.textContent = texto;
        }
    }

    function traducirErrorGeolocalizacion(error) {
        if (!error) {
            return "No se pudo obtener tu ubicación.";
        }
        switch (error.code) {
            case 1:
                return "Permiso de ubicación denegado. Habilita el acceso al GPS en tu navegador para detectar tu departamento.";
            case 2:
                return "Ubicación no disponible en este momento (sin señal GPS o de red).";
            case 3:
                return "Se agotó el tiempo de espera al intentar obtener tu ubicación GPS.";
            default:
                return "No se pudo obtener tu ubicación: " + (error.message || "error desconocido.");
        }
    }

    function mostrarAviso(mensaje, tipo = "info", cargando = false) {
        el.bannerAviso.className = `banner-aviso banner-${tipo}`;
        const spinnerHtml = cargando ? `<span class="spinner" aria-hidden="true"></span>` : "";
        el.bannerAviso.innerHTML = `
            <span class="banner-contenido">${spinnerHtml}<span>${escaparHtml(mensaje)}</span></span>
            <button type="button" class="banner-cerrar" aria-label="Cerrar aviso">&times;</button>
        `;
        el.bannerAviso.querySelector(".banner-cerrar").addEventListener("click", () => {
            el.bannerAviso.classList.add("oculto");
        });
    }

    async function obtenerJson(url) {
        const resp = await fetch(url);
        if (!resp.ok) {
            let detalle = `HTTP ${resp.status}`;
            try {
                const errJson = await resp.json();
                if (errJson && errJson.error) {
                    detalle = errJson.error;
                }
            } catch (_) {
                // ignorar si no es JSON
            }
            throw new Error(detalle);
        }
        return resp.json();
    }

    function normalizarClave(texto) {
        return String(texto || "")
            .normalize("NFD")
            .replace(/[\u0300-\u036f]/g, "")
            .trim()
            .toUpperCase();
    }

    function formatearTitulo(texto) {
        return String(texto || "")
            .toLowerCase()
            .replace(/\b\w/g, (c) => c.toUpperCase());
    }

    function formatearNumero(valor) {
        const num = Number(valor);
        return Number.isFinite(num) ? num.toFixed(1) : "-";
    }

    function clasePillNivel(nivel) {
        switch (nivel) {
            case "CRITICO": return "pill-critico";
            case "ALTO": return "pill-alto";
            case "MEDIO": return "pill-medio";
            default: return "pill-bajo";
        }
    }

    function claseBannerNivel(nivel) {
        switch (nivel) {
            case "CRITICO": return "nivel-banner-critico";
            case "ALTO": return "nivel-banner-alto";
            case "MEDIO": return "nivel-banner-medio";
            default: return "nivel-banner-bajo";
        }
    }

    function escaparHtml(texto) {
        return String(texto ?? "")
            .replace(/&/g, "&amp;")
            .replace(/</g, "&lt;")
            .replace(/>/g, "&gt;")
            .replace(/"/g, "&quot;")
            .replace(/'/g, "&#39;");
    }
})();
