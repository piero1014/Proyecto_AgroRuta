# Web AgroRuta — centro de administración, monitoreo y trazabilidad (Vite + React + TypeScript)

Es la plataforma web para el **administrador** y el **fiscalizador** (rol `REGULATOR`), desde el Sprint 8 (ADR-048 y ADR-049). Consume el backend real (`/api/v1`) y exige iniciar sesión. La cuenta `OPERATOR` es remitida a la app móvil.

- La web **supervisa, analiza, traza y reporta**. No comercializa, no negocia y no ejecuta transportes; eso se hace en la app.
- Las únicas escrituras son de administración: cuentas, participantes y gestión de datos antiguos.
- La aplicación no usa datos simulados. Los datos falsos solo existen en las pruebas (`src/test/`).

## Requisitos

- Node.js 22 (verificado con 22.17.0) y npm 10.
- Backend en ejecución (`backend/README.md`). Su variable `CORS_ALLOWED_ORIGINS` debe incluir `http://localhost:5173` (es el valor por defecto).

## Instalar y ejecutar

```powershell
cd web_frontend
npm install
$env:VITE_API_BASE_URL = "http://localhost:8081"   # por defecto http://localhost:8080
npm run dev                                       # http://localhost:5173
npm run build                                     # dist/ (incluye la verificación de tipos)
```

Ingresa con la cuenta de administrador o con una cuenta `REGULATOR`. Esta se crea en *Configuración → Cuentas de usuario*, con el rol Regulador/Fiscalizador.

## Navegación por rol

| Sección | Ruta | Administrador | Fiscalizador |
|---|---|---|---|
| Dashboard (métricas, gráficos, actividad; se actualiza en vivo) | `/panel` | sí | sí (versión de fiscalización con búsqueda de lote) |
| Mercado: productos (antigüedad, filtros, CSV) | `/mercado/productos` | sí (con precios) | sí (sin precios) |
| Mercado: necesidades | `/mercado/necesidades` | sí | no |
| Mercado: historial | `/mercado/historial` | sí | no |
| Usuarios: productores, transportistas, acopiadores | `/actores/productores` … | sí | no |
| Ficha de un actor | `/actores/:id` | sí | sí (desde la trazabilidad) |
| Operaciones: negociaciones, transportes | `/operaciones/negociaciones`, `/operaciones/transportes` | sí | no |
| Trazabilidad: lotes (búsqueda) | `/trazabilidad/lotes` | sí | sí |
| Trazabilidad de un lote | `/trazabilidad/lotes/:id` | sí | sí |
| Trazabilidad: historial de movimientos | `/trazabilidad/historial` | sí | sí |
| Trazabilidad: mapa | `/trazabilidad/mapa` | sí | sí |
| Reportes: indicadores agregados | `/reportes` | sí | sí |
| Reportes: exportar datos (CSV) | `/reportes/exportar` | sí | sí (sin precios ni documentos) |
| Gestión: datos antiguos | `/gestion/datos` | sí | no |
| Gestión: auditoría | `/gestion/auditoria` | sí | no |
| Configuración: cuentas, participantes | `/config/cuentas`, `/config/participantes` | sí | no |
| Ficha pública del QR (sin sesión, pensada para teléfono, ADR-050) | `/traceability/:token` (y `/lote/:token`) | — | — |

- Las rutas `/admin/...` anteriores siguen funcionando.
- Ocultar una ruta es solo comodidad: **el servidor aplica los permisos**.

## Qué muestra cada pantalla (todo calculado en el servidor)

- **Dashboard:**
  - KPI de productores, transportistas, acopiadores, lotes, productos en mercado y vendidos, necesidades, transportes y negociaciones;
  - aviso de ofertas con más de 30 días;
  - publicaciones por día, acuerdos y transportes completados por día;
  - lotes por estado (barra segmentada), negociaciones por estado y tiempo promedio hasta el acuerdo;
  - mercado por producto y actividad reciente.
  - Filtros de periodo (Hoy, 7 días, 30 días, 3 y 6 meses, 1 año, personalizado) y de producto: todo el panel se recalcula.
- **Productos y necesidades:**
  - producto, cantidad, precio (solo administrador), productor, ubicación, fecha y antigüedad con texto: Reciente 0–3 días, Normal 4–7, Antiguo 8–30, Muy antiguo más de 30;
  - filtros por tipo de producto (solo los tipos que existen), estado, tiempo en mercado y fechas;
  - orden por columna, vista de tabla o de tarjetas, y CSV con los mismos filtros.
- **Actores:**
  - columnas por rol (lotes, publicados y ventas; vehículo y transportes; necesidades y compras);
  - ficha con datos autorizados, contadores e historial.
  - No se muestran teléfono ni correo; el documento sale enmascarado y solo para el administrador.
- **Trazabilidad de un lote:**
  - identificación del origen;
  - cadena Origen → Salida → Transportista → Seguimiento GPS → Destino → Recibió;
  - mapa Leaflet con el origen, el recorrido GPS real y los lugares con coordenadas;
  - línea temporal (o tabla de movimientos) con la historia del lote padre y de sus fracciones;
  - transportes con su entrega, acuerdos (montos solo para el administrador), genealogía y avisos de datos no registrados;
  - exportación CSV del historial.
  - No afirma causalidad sanitaria.
- **Historial:** eventos reales con filtros (fecha, tipo, producto, lote, actor y texto), gráfico por periodo, vista de línea temporal o tabla, y CSV.
- **Mapa:** origen de los lotes, transportes en curso (última posición GPS), productos y necesidades. Solo dibuja coordenadas registradas.
- **Datos antiguos:**
  - vista previa por fecha (mínimo 30 días de antigüedad);
  - las categorías protegidas se muestran pero no se eliminan;
  - aviso de acción irreversible, casilla de confirmación y auditoría.
- **Tiempo real:** el indicador "En vivo" muestra la conexión STOMP a `/ws`, suscrita a `/topic/oversight/activity` (avisos sin datos). Al recibir un aviso, la página recarga sus datos por REST. Sin conexión, todo funciona igual.

## Ficha pública del QR (`/traceability/:token`)

Es la página que abre cualquier teléfono al escanear el QR. No pide sesión y consume `GET /api/v1/public/traceability/{token}`. Muestra:
- producto, lote y estado;
- la **condición estimada**, con sus factores y el aviso de que no certifica inocuidad;
- cosecha, días desde el registro y **tiempo en mercado** (no es la edad del producto);
- origen, recorrido (tramos y mapa con los puntos GPS reducidos por el servidor);
- condiciones ambientales resumidas e historia.

Los cálculos los hace el backend; la web solo presenta.

Para probarla desde un teléfono en la misma red:

```powershell
# backend: QR hacia la web y CORS para el origen del teléfono
$env:PUBLIC_TRACEABILITY_BASE_URL = "http://192.168.1.196:5173/traceability"
$env:PUBLIC_TRACEABILITY_WEB_URL  = "http://192.168.1.196:5173/traceability"   # opcional: QR antiguos /lote/
$env:CORS_ALLOWED_ORIGINS         = "http://localhost:5173,http://192.168.1.196:5173"
# web: accesible en la red y apuntando al backend por IP
$env:VITE_API_BASE_URL = "http://192.168.1.196:8081"
npm run dev -- --host
```

## Estructura

```text
src/
├── api/client.ts         ApiClient (GET/POST, descarga CSV con token), errores, URL base
├── api/types.ts          DTO operativos (contracts/domain-contracts.md)
├── api/oversight.ts      DTO de supervisión y gestión (§15–§16)
├── api/endpoints.ts      AgroRutaApi (endpoints documentados), extractPublicToken
├── lib/catalog.ts        etiquetas es-PE (productos, roles, estados, antigüedad)
├── lib/dates.ts          fechas de Lima, preajustes de periodo
├── lib/live.ts           useLiveRefresh (STOMP, avisos de supervisión)
├── lib/format.ts, route.ts, download.ts
├── components/Layout.tsx barra lateral por rol, búsqueda global de lote
├── components/ui.tsx     KPI, insignias, filtros, rango de fechas, exportación
├── components/charts.tsx gráficos SVG (líneas, barras, barra segmentada) con tabla alternativa
├── components/GeoMap.tsx mapa Leaflet + OpenStreetMap
├── pages/                una página por sección
└── router.tsx            enrutador mínimo (History API)
```

**Dependencias** (versiones exactas):
- `react`, `react-dom` y `qrcode`;
- `leaflet` 1.9.4, para los mapas;
- `@stomp/stompjs` 7.0.0, para el tiempo real.

Los gráficos son SVG propios. La paleta categórica fue validada con `validate_palette.js`, con ΔE CVD de al menos 11.8, y cada gráfico tiene leyenda y vista de tabla.

## Pruebas

```powershell
npm test                                            # unitarias y de páginas (fetch simulado): 27 pruebas
$env:AGRORUTA_BACKEND_URL = "http://localhost:8081"
npm run test:integration                            # contra el backend real; crea un lote "(demo web)"
```

## Cómo demostrarlo

1. Ingresa como administrador.
   - El **Dashboard** muestra las métricas.
   - Cambia el periodo y el producto, y observa que todo se recalcula.
2. Ve a **Mercado → Productos**.
   - Filtra por "Más de 30 días" o por un producto.
   - Pulsa **Exportar CSV**: el archivo trae exactamente esos registros.
3. En la búsqueda superior, escribe un código de lote (p. ej. `LOT-2026-000140`).
   - Abre **Ver trazabilidad**: origen, transportista, mapa con GPS, destino y receptor.
4. Ingresa como fiscalizador.
   - Ves un menú reducido, sin precios.
   - No tiene acceso a *Gestión*.
5. En **Gestión → Datos antiguos**, elige una fecha.
   - Busca los registros y revisa cuáles quedan protegidos.
   - La eliminación pide una doble confirmación y queda en **Auditoría**.

## Limitaciones

- **Teselas del mapa:** las públicas de OpenStreetMap solo sirven para desarrollo y demostración. Producción necesita un proveedor con acuerdo de uso.
- **Gráfico por región:** no existe, porque las ubicaciones son texto libre y no hay regiones normalizadas.
- **Tamaño de la descarga:** el bundle supera 500 kB (Leaflet); dividirlo queda pendiente.
- **Modo oscuro:** la web no tiene modo oscuro.
- **Operaciones:** la web no gestiona el marketplace ni ejecuta transportes; corresponde a la app operativa.

---

Las secciones siguientes documentan los sprints anteriores. Las rutas que mencionan (`/admin/...`, `/regulador`) se mantienen por compatibilidad.

## Sprint 5: sesión, roles, reportes y administración

| Ruta | Rol | Contenido | Endpoints |
|---|---|---|---|
| (cualquiera sin sesión) | — | Inicio de sesión | `POST /auth/login` |
| `/admin/panel` | ADMIN | Panel con gráficos (mismos reportes que el regulador) | `GET /reports/summary` |
| `/` o `/regulador` | REGULATOR | Reportes agregados de solo lectura: KPI, columnas por mes, barras ordenadas, tabla alternativa y filtro de fechas | `GET /reports/summary?from=&to=` |
| `/admin/marketplace` | ADMIN | Ofertas y demandas, publicaciones de transporte, negociaciones y acuerdos (solo lectura; importes informativos) | `GET /product-listings`, `/transport-listings`, `/negotiations`, `/commercial-agreements`, `/logistics-agreements` |
| `/admin/participantes` | ADMIN | Lista y **registro** de participantes | `GET/POST /participants` |
| `/admin/usuarios` | ADMIN | Cuentas: crear (OPERATOR vinculado a un participante, REGULATOR, ADMIN) y habilitar o deshabilitar | `GET/POST /users`, `POST /users/{id}/status` |

- **Sesión:** el token se guarda en `sessionStorage` (por pestaña). Un `401` cierra la sesión. El servidor aplica los permisos; la web solo oculta lo que el rol no puede usar.
- **Gráficos** (`src/components/charts.tsx`): SVG sin dependencias, siguiendo la guía dataviz:
  - una serie = un tono; dos series = slots 1 y 2 de la paleta de referencia (validados con `validate_palette.js`: CVD ΔE 24.7, visión normal 33.6, contraste ≥ 3:1);
  - extremos de 4 px, tooltip por marca, leyenda solo con dos o más series, botón *Ver tabla*.
- **Reportes:** se calculan en el servidor (ADR-043). Se eliminó la agregación en el navegador (`lib/aggregate.ts`).
- **Integración:** además de `AGRORUTA_BACKEND_URL`, define `AGRORUTA_ADMIN_USER` y `AGRORUTA_ADMIN_PASSWORD`.
