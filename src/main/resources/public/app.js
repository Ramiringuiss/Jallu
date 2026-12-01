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

    const NOMBRES_MESES_CORTOS = [
        "", "ene", "feb", "mar", "abr", "may", "jun",
        "jul", "ago", "sep", "oct", "nov", "dic"
    ];

    const NOMBRES_DIAS_CORTOS = ["Dom", "Lun", "Mar", "Mié", "Jue", "Vie", "Sáb"];

    const POLL_INTERVAL_MS = 5000;

    const estado = {
        mapa: null,
        geoJsonActual: null,
        capaGeoJson: null,
        capasPorDepto: new Map(),
        evaluacionesPorDepto: new Map(),
        listaDepartamentos: [],
        capaSeleccionada: null,
        departamentoSeleccionado: null,
        contextoUbicacionActual: null,
        marcadorUsuario: null,
        circuloUsuario: null,
        timerPollingEstado: null,
        enActualizacion: false,
        usandoEjemplo: true
    };

    const el = {
        badgeFuente: document.getElementById("badge-fuente"),
        subtituloEstado: document.getElementById("subtitulo-estado"),
        estadoSync: document.getElementById("estado-sync"),
        estadoSyncTexto: document.getElementById("estado-sync-texto"),
        inputBuscarDepto: document.getElementById("input-buscar-depto"),
        sugerenciasDepto: document.getElementById("sugerencias-depto"),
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
        inicializarBuscador();
        el.btnActualizar.addEventListener("click", manejarActualizarDatosReales);
        el.btnUbicacion.addEventListener("click", manejarMiUbicacion);

        try {
            const [datosAlertas, datosGeoJson, datosEstado] = await Promise.all([
                obtenerJson("/api/alertas", { cache: "no-store" }),
                obtenerJson("/api/geojson"),
                obtenerJson("/api/estado", { cache: "no-store" }).catch(() => null)
            ]);

            estado.geoJsonActual = datosGeoJson;
            cargarResumenAlertas(datosAlertas);
            pintarMapaGeoJson(datosGeoJson, true);
            renderizarListaAlertasInicial(datosAlertas.alertasActivas || []);

            if (datosEstado) {
                aplicarEstadoSincronizacion(datosEstado, false);
            }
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

    function inicializarBuscador() {
        el.inputBuscarDepto.addEventListener("input", () => {
            renderizarSugerenciasBuscador(el.inputBuscarDepto.value);
        });

        el.inputBuscarDepto.addEventListener("focus", () => {
            renderizarSugerenciasBuscador(el.inputBuscarDepto.value);
        });

        el.inputBuscarDepto.addEventListener("keydown", (evento) => {
            if (evento.key === "Enter") {
                evento.preventDefault();
                const coincidencias = filtrarDepartamentos(el.inputBuscarDepto.value);
                if (coincidencias.length > 0) {
                    seleccionarDepartamentoDesdeBuscador(coincidencias[0].departamento);
                }
            } else if (evento.key === "Escape") {
                ocultarSugerenciasBuscador();
            }
        });

        document.addEventListener("click", (evento) => {
            if (!evento.target.closest(".buscador-wrap")) {
                ocultarSugerenciasBuscador();
            }
        });
    }

    function filtrarDepartamentos(consulta) {
        const texto = normalizarClave(consulta);
        if (!texto) {
            return estado.listaDepartamentos;
        }
        return estado.listaDepartamentos.filter((item) =>
            normalizarClave(item.departamento).includes(texto)
        );
    }

    function renderizarSugerenciasBuscador(consulta) {
        const coincidencias = filtrarDepartamentos(consulta);
        if (!coincidencias.length) {
            el.sugerenciasDepto.innerHTML = `<li class="sugerencia-btn">Sin coincidencias</li>`;
            el.sugerenciasDepto.classList.remove("oculto");
            return;
        }

        el.sugerenciasDepto.innerHTML = coincidencias.slice(0, 10).map((item) => `
            <li>
                <button type="button" class="sugerencia-btn" data-depto="${escaparHtml(item.departamento)}">
                    <span>${escaparHtml(item.departamento)}</span>
                    <span class="pill pill-compacto ${clasePillNivel(item.nivelRiesgo)}">
                        ${escaparHtml(etiquetaCortaNivel(item.nivelRiesgo))}
                    </span>
                </button>
            </li>
        `).join("");

        el.sugerenciasDepto.classList.remove("oculto");
        el.sugerenciasDepto.querySelectorAll("button[data-depto]").forEach((btn) => {
            btn.addEventListener("click", () => {
                seleccionarDepartamentoDesdeBuscador(btn.getAttribute("data-depto"));
            });
        });
    }

    function ocultarSugerenciasBuscador() {
        el.sugerenciasDepto.classList.add("oculto");
    }

    function seleccionarDepartamentoDesdeBuscador(departamento) {
        if (!departamento) {
            return;
        }
        el.inputBuscarDepto.value = departamento;
        ocultarSugerenciasBuscador();
        const clave = normalizarClave(departamento);
        seleccionarCapaDepartamento(clave);
        enfocarDepartamentoEnMapa(clave);
        cargarPronosticoDepartamento(departamento);
    }

    function cargarResumenAlertas(datos) {
        const evaluaciones = datos.evaluaciones || [];
        estado.evaluacionesPorDepto.clear();
        for (const ev of evaluaciones) {
            estado.evaluacionesPorDepto.set(normalizarClave(ev.departamento), ev);
        }

        estado.listaDepartamentos = [...evaluaciones].sort((a, b) =>
            a.departamento.localeCompare(b.departamento, "es")
        );

        const resumen = datos.resumen || {};
        el.countCritico.textContent = resumen.critico ?? 0;
        el.countAlto.textContent = resumen.alto ?? 0;
        el.countMedio.textContent = resumen.medio ?? 0;

        const esEjemplo = datos.fuenteDatos === "EJEMPLO";
        estado.usandoEjemplo = esEjemplo;
        el.badgeFuente.textContent = esEjemplo ? "Datos de ejemplo" : "Datos reales (Open-Meteo)";
        el.badgeFuente.className = "pill " + (esEjemplo ? "pill-ejemplo" : "pill-reales");

        const fecha = datos.fechaEvaluada ? `Fecha: ${datos.fechaEvaluada}` : "";
        const enfen = datos.estadoEnfenEtiqueta ? `ENFEN: ${datos.estadoEnfenEtiqueta}` : "";
        el.subtituloEstado.textContent = [fecha, enfen, datos.comunicadoEnfen]
            .filter(Boolean)
            .join(" · ");

        if (esEjemplo && datos.mensajeEstadoDatos && !estado.enActualizacion) {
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
                const nivelTexto = evalDepto ? etiquetaCortaNivel(evalDepto.nivelRiesgo) : "Sin datos";
                const lluviaTexto = evalDepto ? `Lluvia 24h: ${formatearNumero(evalDepto.precip24Mm)} mm` : "";

                layer.bindTooltip(
                    `<strong>${escaparHtml(nombreMostrar)}</strong><br>Peligro ${escaparHtml(nivelTexto.toLowerCase())}` +
                    (lluviaTexto ? `<br>${escaparHtml(lluviaTexto)}` : ""),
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
            el.listaAlertasActivas.innerHTML = "<p>No hay alertas activas por encima del umbral mínimo en este momento.</p>";
            return;
        }

        const top = alertasActivas.slice(0, 8);
        const itemsHtml = top.map((a) => `
            <button type="button" class="alerta-item-btn" data-depto="${escaparHtml(a.departamento)}">
                <div>
                    <div class="alerta-item-nombre">${escaparHtml(a.departamento)}</div>
                    <div class="alerta-item-meta">
                        ${escaparHtml(a.macrozona || a.regionNatural || "")} · Lluvia hoy: ${formatearNumero(a.precip24Mm)} mm
                    </div>
                </div>
                <span class="pill ${clasePillNivel(a.nivelRiesgo)}">${escaparHtml(etiquetaCortaNivel(a.nivelRiesgo))}</span>
            </button>
        `).join("");

        el.listaAlertasActivas.innerHTML = `
            <h3>Regiones con mayor atención (${alertasActivas.length})</h3>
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
        const infoPeligro = describirNivelCiudadano(nivel);

        const badgeDistanciaHtml = contextoUbicacion
            ? `<div class="badge-distancia">A ${formatearNumero(contextoUbicacion.distanciaKm)} km de tu posición GPS</div>`
            : "";

        const avisoSenamhiHtml = alerta?.establecidoPorAvisoSenamhi && alerta?.mensajeAvisoSenamhi
            ? `<div class="aviso-senamhi-box">${escaparHtml(alerta.mensajeAvisoSenamhi)}</div>`
            : "";

        const subtitulo = [
            detalle.capital ? `Capital: ${detalle.capital}` : "",
            detalle.regionNatural ? `Región: ${detalle.regionNatural}` : "",
            detalle.macrozona ? `Zona ${detalle.macrozona}` : ""
        ].filter(Boolean).join(" · ");

        const queEsperarHtml = construirTextoQueEsperar(alerta, clim);
        const accionesHtml = construirAccionesCiudadanas(nivel, alerta?.recomendacion)
            .map((accion) => `<li>${escaparHtml(accion)}</li>`)
            .join("");

        const proximos5Dias = seleccionarProximosDias(serie, detalle.fechaSeleccionada, 5);
        const maxPrecip = Math.max(
            umbrales?.p99Mm || 0,
            ...proximos5Dias.map((d) => Number(d.precip24Mm) || 0),
            25
        );

        const tarjetasHtml = proximos5Dias.map((dia) => {
            const precip = Number(dia.precip24Mm) || 0;
            const porcentaje = Math.min(100, Math.max(precip > 0 ? 6 : 2, Math.round((precip / maxPrecip) * 100)));
            const fechaLegible = formatearFechaCorta(dia.fecha, detalle.fechaSeleccionada);
            const tminTexto = (dia.tminC !== null && dia.tminC !== undefined)
                ? ` · Tmín: <strong>${formatearNumero(dia.tminC)} °C</strong>`
                : "";

            return `
                <article class="dia-card">
                    <div class="dia-card-top">
                        <span class="dia-fecha">${escaparHtml(fechaLegible)}</span>
                        <span class="pill pill-compacto ${clasePillNivel(dia.nivelRiesgo)}">
                            ${escaparHtml(etiquetaCortaNivel(dia.nivelRiesgo))}
                        </span>
                    </div>
                    <div class="dia-barra-track" aria-hidden="true">
                        <div class="dia-barra-fill ${claseBarraNivel(dia.nivelRiesgo)}" style="width: ${porcentaje}%"></div>
                    </div>
                    <div class="dia-metricas">
                        <span>Lluvia: <strong>${formatearNumero(precip)} mm</strong> (${escaparHtml(dia.categoriaLluvia || "-")})</span>
                        <span>Tmáx: <strong>${formatearNumero(dia.tmaxC)} °C</strong>${tminTexto}</span>
                    </div>
                </article>
            `;
        }).join("");

        const bloque5DiasHtml = proximos5Dias.length ? `
            <div class="bloque-info">
                <h3>Pronóstico próximos ${proximos5Dias.length} días</h3>
                <div class="tarjetas-5dias">${tarjetasHtml}</div>
            </div>
        ` : "";

        const climTecnicaHtml = clim ? `
            <div class="tecnico-subbloque">
                <h4>Climatología histórica (${escaparHtml(NOMBRES_MESES[clim.mes] || "mes " + clim.mes)})</h4>
                <div class="clim-grid">
                    <div>Lluvia media diaria: <strong>${formatearNumero(clim.precipMediaMm)} mm</strong></div>
                    <div>Tmáx media: <strong>${formatearNumero(clim.tmaxMediaC)} °C</strong></div>
                    <div>Percentil 90: <strong>${formatearNumero(clim.p90Mm)} mm</strong></div>
                    <div>Percentil 95: <strong>${formatearNumero(clim.p95Mm)} mm</strong></div>
                </div>
            </div>
        ` : "";

        const umbralesTecnicosHtml = umbrales ? `
            <div class="tecnico-subbloque">
                <h4>Umbrales anuales de lluvia (metodología SENAMHI)</h4>
                <div class="clim-grid">
                    <div>P50 (Ligera): <strong>&le; ${formatearNumero(umbrales.p50Mm)} mm</strong></div>
                    <div>P90 (Fuerte): <strong>${formatearNumero(umbrales.p90Mm)} mm</strong></div>
                    <div>P95 (Muy fuerte): <strong>${formatearNumero(umbrales.p95Mm)} mm</strong></div>
                    <div>P99 (Extraordinaria): <strong>&ge; ${formatearNumero(umbrales.p99Mm)} mm</strong></div>
                </div>
            </div>
        ` : "";

        const filasTablaTecnica = serie.map((dia) => `
            <tr>
                <td>${escaparHtml(dia.fecha)}</td>
                <td>${formatearNumero(dia.precip24Mm)}</td>
                <td>${formatearNumero(dia.precip72Mm)}</td>
                <td>${formatearNumero(dia.tmaxC)}</td>
                <td><span class="pill pill-compacto ${clasePillNivel(dia.nivelRiesgo)}">${escaparHtml(etiquetaCortaNivel(dia.nivelRiesgo))}</span></td>
            </tr>
        `).join("");

        const tablaTecnicaHtml = serie.length ? `
            <div class="tecnico-subbloque">
                <h4>Detalle diario completo (${serie.length} días)</h4>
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
                        <tbody>${filasTablaTecnica}</tbody>
                    </table>
                </div>
            </div>
        ` : "";

        const indiceTexto = alerta
            ? `Índice R: ${formatearNumero(alerta.indiceRiesgo)}/100 · P24: ${formatearNumero(alerta.p24Normalizado)} · P72: ${formatearNumero(alerta.p72Normalizado)} · AnomT: ${formatearNumero(alerta.anomTNormalizado)}`
            : "Sin cálculo de índice disponible.";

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
                <span class="nivel-banner-titulo">${escaparHtml(infoPeligro.titulo)}</span>
                <span class="nivel-banner-desc">${escaparHtml(infoPeligro.subtitulo)}</span>
            </div>

            ${avisoSenamhiHtml}

            <div class="bloque-info">
                <h3>Qué esperar hoy</h3>
                <p>${escaparHtml(queEsperarHtml)}</p>
            </div>

            <div class="bloque-info">
                <h3>Qué hacer ahora</h3>
                <ul class="acciones-lista">${accionesHtml}</ul>
            </div>

            ${bloque5DiasHtml}

            <details class="bloque-tecnico">
                <summary>Ver datos técnicos (SENAMHI / Climatología)</summary>
                <div class="bloque-tecnico-contenido">
                    <div class="tecnico-subbloque">
                        <h4>Indicadores del modelo</h4>
                        <p>${escaparHtml(indiceTexto)}</p>
                        <p>Coordenadas capital: ${formatearNumero(detalle.latitud)}°, ${formatearNumero(detalle.longitud)}° · ENFEN: ${escaparHtml(alerta?.estadoEnfen || "-")}</p>
                    </div>
                    ${climTecnicaHtml}
                    ${umbralesTecnicosHtml}
                    ${tablaTecnicaHtml}
                </div>
            </details>
        `;
    }

    function describirNivelCiudadano(nivel) {
        switch (nivel) {
            case "CRITICO":
                return {
                    titulo: "Peligro crítico — Actúa de inmediato",
                    subtitulo: "Riesgo muy alto de lluvias extremas, activación de quebradas o inundaciones."
                };
            case "ALTO":
                return {
                    titulo: "Peligro alto — Prepárate y toma precauciones",
                    subtitulo: "Se esperan lluvias fuertes que pueden afectar vías, drenajes y zonas vulnerables."
                };
            case "MEDIO":
                return {
                    titulo: "Peligro moderado — Mantén atención",
                    subtitulo: "Condiciones variables con lluvias moderadas o calor por encima de lo habitual."
                };
            default:
                return {
                    titulo: "Peligro bajo — Condiciones tranquilas",
                    subtitulo: "No se prevén eventos severos de lluvia para la fecha evaluada."
                };
        }
    }

    function construirTextoQueEsperar(alerta, clim) {
        if (!alerta) {
            return "No hay datos meteorológicos evaluados para este departamento.";
        }
        const p24 = Number(alerta.precip24Mm) || 0;
        const p72 = Number(alerta.precip72Mm) || 0;
        const tmax = Number(alerta.tmaxC) || 0;
        const categoria = (alerta.categoriaLluvia || "ligera").toLowerCase();

        let comparacion = "";
        if (clim) {
            const nombreMes = NOMBRES_MESES[clim.mes] || "esta época";
            const media = Number(clim.precipMediaMm) || 0;
            const p90 = Number(clim.p90Mm) || 0;
            if (p24 >= p90 && p24 > 1) {
                comparacion = ` Es un valor muy por encima de lo normal en ${nombreMes} (promedio: ${formatearNumero(media)} mm).`;
            } else if (p24 > media * 1.25 && p24 >= 2) {
                comparacion = ` Está por encima del promedio habitual de ${nombreMes} (${formatearNumero(media)} mm).`;
            } else {
                comparacion = ` Se mantiene dentro de los valores habituales para ${nombreMes} (promedio: ${formatearNumero(media)} mm).`;
            }
        }

        const intensidadTexto = p24 < 0.5
            ? "Se prevé un día prácticamente seco o con lloviznas aisladas"
            : `Se espera lluvia de intensidad ${categoria} (${formatearNumero(p24)} mm en 24 horas y ${formatearNumero(p72)} mm acumulados en 3 días)`;

        return `${intensidadTexto}.${comparacion} Temperatura máxima estimada: ${formatearNumero(tmax)} °C.`;
    }

    function construirAccionesCiudadanas(nivel, recomendacionRegional) {
        const acciones = [];
        switch (nivel) {
            case "CRITICO":
                acciones.push("Aléjate de riberas de ríos, quebradas secas y laderas con riesgo de deslizamiento.");
                acciones.push("Ten lista tu mochila de emergencia y sigue las indicaciones de INDECI y autoridades locales.");
                break;
            case "ALTO":
                acciones.push("Limpia techos, canaletas y desagües para evitar filtraciones o aniegos.");
                acciones.push("Evita cruzar ríos, puentes precarios o zonas inundadas a pie o en vehículo.");
                break;
            case "MEDIO":
                acciones.push("Revisa el estado de tu techo y protege documentos o bienes sensibles a la humedad.");
                acciones.push("Mantente atento a los avisos locales del tiempo si transitas por carreteras de sierra o selva.");
                break;
            default:
                acciones.push("No se requieren medidas de emergencia; mantén limpios los desagües de tu vivienda.");
                acciones.push("Revisa periódicamente la actualización del pronóstico en los próximos días.");
                break;
        }
        if (recomendacionRegional) {
            acciones.push(recomendacionRegional);
        }
        return acciones;
    }

    function seleccionarProximosDias(serie, fechaReferencia, cantidad) {
        if (!Array.isArray(serie) || serie.length === 0) {
            return [];
        }
        if (fechaReferencia) {
            const desdeHoy = serie.filter((d) => d.fecha >= fechaReferencia);
            if (desdeHoy.length >= cantidad) {
                return desdeHoy.slice(0, cantidad);
            }
        }
        return serie.slice(-cantidad);
    }

    function formatearFechaCorta(fechaIso, fechaReferencia) {
        if (!fechaIso) {
            return "-";
        }
        if (fechaReferencia && fechaIso === fechaReferencia) {
            const partes = fechaIso.split("-");
            const mesCorto = NOMBRES_MESES_CORTOS[Number(partes[1])] || partes[1];
            return `Hoy (${Number(partes[2])} ${mesCorto})`;
        }
        const partes = fechaIso.split("-");
        if (partes.length !== 3) {
            return fechaIso;
        }
        const anio = Number(partes[0]);
        const mes = Number(partes[1]);
        const dia = Number(partes[2]);
        const fechaLocal = new Date(anio, mes - 1, dia);
        const diaSemana = NOMBRES_DIAS_CORTOS[fechaLocal.getDay()] || "";
        const mesCorto = NOMBRES_MESES_CORTOS[mes] || "";
        return `${diaSemana} ${dia} ${mesCorto}`;
    }

    async function manejarActualizarDatosReales() {
        establecerEstadoBoton(el.btnActualizar, true, "Solicitando...");

        try {
            const resp = await fetch("/api/actualizar", {
                method: "POST",
                cache: "no-store"
            });
            const estadoResp = await resp.json().catch(() => ({}));
            if (!resp.ok) {
                throw new Error(estadoResp.error || estadoResp.mensaje || `HTTP ${resp.status}`);
            }

            if (estadoResp.actualizando) {
                aplicarEstadoSincronizacion(estadoResp, true);
                mostrarAviso(
                    "Actualizando datos reales (puede tardar unos segundos)...",
                    "info",
                    true
                );
            } else {
                aplicarEstadoSincronizacion(estadoResp, false);
                if (estadoResp.mensaje) {
                    mostrarAviso(estadoResp.mensaje, "info");
                }
            }
        } catch (err) {
            mostrarAviso(
                "No se pudo iniciar la actualización de datos reales; se mantienen los últimos datos válidos. (" + err.message + ")",
                "warning"
            );
        } finally {
            establecerEstadoBoton(el.btnActualizar, false, "Actualizar datos reales");
        }
    }

    function aplicarEstadoSincronizacion(estadoResp, veniaActualizando) {
        const estabaActualizando = estado.enActualizacion || Boolean(veniaActualizando);
        const cambioDeEjemploAReales = estado.usandoEjemplo && estadoResp.usandoEjemplo === false;
        const estaActualizando = Boolean(estadoResp.actualizando);
        estado.enActualizacion = estaActualizando;

        if (estaActualizando) {
            el.estadoSync.classList.remove("oculto");
            el.estadoSyncTexto.textContent = "Actualizando datos reales...";
            programarSiguienteConsultaEstado();
            return;
        }

        // Ocultar de inmediato cualquier indicador de carga y detener polling
        el.estadoSync.classList.add("oculto");
        detenerPollingEstado();
        ocultarAvisoCargando();

        if (estabaActualizando || cambioDeEjemploAReales) {
            if (estadoResp.ultimoError) {
                mostrarAviso(
                    "No se pudieron actualizar los datos desde Open-Meteo; se mantienen visibles los últimos datos válidos.",
                    "warning"
                );
            } else {
                refrescarDatosTrasActualizacion(estadoResp.ultimaActualizacion);
            }
        }
    }

    function programarSiguienteConsultaEstado() {
        if (estado.timerPollingEstado !== null) {
            return;
        }
        estado.timerPollingEstado = window.setTimeout(async () => {
            estado.timerPollingEstado = null;
            try {
                const datosEstado = await obtenerJson("/api/estado", { cache: "no-store" });
                aplicarEstadoSincronizacion(datosEstado, true);
            } catch (_) {
                // Si falla un ping puntual de /api/estado, reintenta en 5 s manteniendo datos visibles
                if (estado.enActualizacion) {
                    programarSiguienteConsultaEstado();
                }
            }
        }, POLL_INTERVAL_MS);
    }

    function detenerPollingEstado() {
        if (estado.timerPollingEstado !== null) {
            window.clearTimeout(estado.timerPollingEstado);
            estado.timerPollingEstado = null;
        }
    }

    async function refrescarDatosTrasActualizacion(ultimaActualizacion) {
        try {
            const datosAlertas = await obtenerJson("/api/alertas", { cache: "no-store" });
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
            const sufijo = ultimaActualizacion ? ` (${ultimaActualizacion})` : "";
            mostrarAviso(`Datos reales actualizados desde Open-Meteo${sufijo}.`, "info");
        } catch (err) {
            mostrarAviso(
                "Error al refrescar la vista; se mantienen los últimos datos válidos. (" + err.message + ")",
                "warning"
            );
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
        const nivel = etiquetaCortaNivel(datosUbicacion.alertaActual?.nivelRiesgo);
        const distancia = formatearNumero(datosUbicacion.distanciaKm);

        estado.marcadorUsuario = L.marker([lat, lon])
            .addTo(estado.mapa)
            .bindPopup(
                `<strong>Tu ubicación</strong><br>` +
                `Departamento más cercano: <strong>${escaparHtml(depto)}</strong><br>` +
                `Distancia a capital: ${distancia} km<br>` +
                `Peligro actual: <strong>${escaparHtml(nivel)}</strong>`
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
        el.bannerAviso.dataset.cargando = cargando ? "true" : "false";
        el.bannerAviso.className = `banner-aviso banner-${tipo}`;
        const spinnerHtml = cargando ? `<span class="spinner" aria-hidden="true"></span>` : "";
        el.bannerAviso.innerHTML = `
            <span class="banner-contenido">${spinnerHtml}<span>${escaparHtml(mensaje)}</span></span>
            <button type="button" class="banner-cerrar" aria-label="Cerrar aviso">&times;</button>
        `;
        el.bannerAviso.querySelector(".banner-cerrar").addEventListener("click", () => {
            el.bannerAviso.dataset.cargando = "false";
            el.bannerAviso.classList.add("oculto");
        });
    }

    function ocultarAvisoCargando() {
        if (el.bannerAviso.dataset.cargando === "true") {
            el.bannerAviso.dataset.cargando = "false";
            el.bannerAviso.classList.add("oculto");
        }
    }

    async function obtenerJson(url, options = {}) {
        const resp = await fetch(url, options);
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

    function etiquetaCortaNivel(nivel) {
        switch (nivel) {
            case "CRITICO": return "Crítico";
            case "ALTO": return "Alto";
            case "MEDIO": return "Medio";
            default: return "Bajo";
        }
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

    function claseBarraNivel(nivel) {
        switch (nivel) {
            case "CRITICO": return "barra-critico";
            case "ALTO": return "barra-alto";
            case "MEDIO": return "barra-medio";
            default: return "barra-bajo";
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
