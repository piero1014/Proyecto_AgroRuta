# App móvil operativa — AgroRuta (Flutter, Android)

Una sola app para **productores, acopiadores y transportistas**, conectada al backend real:

- **Sprint 6 — marketplace:**
  - registro por rol y perfil;
  - el mercado de cada rol: necesidades, productos o cargas;
  - publicar un producto o una necesidad;
  - negociar con cotización, contraoferta y turnos;
  - acuerdo comercial → solicitud de transporte → oferta del transportista → acuerdo logístico.
- **Sprints 4 y 5 — ejecución del transporte:**
  - GPS periódico y offline;
  - llegada, entrega por el receptor y finalización;
  - observaciones ambientales;
  - lotes con QR.

Contratos consumidos:
- `contracts/domain-contracts.md` §5.1, §6.1–§6.4, §8–§11 y §13;
- `contracts/api-conventions.md`.

No se usa ningún endpoint fuera del contrato.

## Navegación (Sprint 6)

| Pestaña | Productor | Acopiador | Transportista |
|---|---|---|---|
| **Mercado** (inicio) | Necesidades de compra: *¿quién necesita mis productos?* Acciones: + Producto, Mis productos, Negociaciones, Solicitar transporte | Productos en venta, con filtro por producto y por ubicación. Acciones: + Necesidad, Mis necesidades, … | Cargas con ruta y precio sugerido. Acciones: Mis viajes, Mis ofertas |
| **Mapa** (Sprint 7) | OpenStreetMap con necesidades, acopiadores y transportistas | Productos, productores y transportistas | Cargas, productores y acopiadores |
| **Actividad** | Negociaciones (primero las que esperan tu respuesta), acuerdos y transporte | igual | igual |
| **Perfil** | Datos privados, información del rol, Mis publicaciones, Mis lotes y QR, Configuración, Cerrar sesión | igual | Mis viajes en lugar de lotes |

**Identidad visual:**
- Logo oficial en `assets/branding/agroruta_logo.png` (splash, login, registro e ícono Android).
- Paleta y estilos en `lib/core/theme/` y componentes en `lib/core/ui/components.dart`.

## Tiempo real y mapa (Sprint 7)

**WebSocket (ADR-046):**
- `core/realtime/realtime_service.dart` se conecta a `ws://<servidor>/ws` (STOMP) con el token de la sesión, al iniciar sesión, y se desconecta al cerrarla. Hay una sola conexión por cuenta.
- Se suscribe a `/user/queue/events` (negociaciones y transporte propios) y al tema de mercado del rol:
  - productor → necesidades;
  - acopiador → productos;
  - transportista → cargas.
- **Qué se actualiza solo:**
  - la negociación abierta, que recibe contraofertas y la aceptación;
  - el banner "Nueva oportunidad" del Mercado;
  - el contador y la lista de Actividad;
  - los detalles de publicación;
  - Mis viajes;
  - los marcadores nuevos del mapa.

  Los avisos son SnackBar breves, no diálogos.
- **Conexión:** el indicador *En vivo / Reconectando / Sin tiempo real* está en Mercado y Mapa. La app reintenta cada 5 s y, al volver, recarga por REST. Sin conexión, todo sigue funcionando por REST, con una consulta de respaldo cada 30 s.
- **Con `adb reverse`:** el mismo `adb reverse tcp:8081 tcp:8081` sirve también para el WebSocket.

**Mapa (ADR-047):**
- `features/map/map_screen.dart`, con `flutter_map` y teselas de OpenStreetMap (requiere internet en el teléfono).
- Muestra:
  - publicaciones activas con coordenadas (las que no tienen se cuentan aparte);
  - participantes que activaron *Mostrarme en el mapa* en su perfil (ubicación aproximada, sin contactos).
- Para que una publicación aparezca, usa el ícono de ubicación al publicar.
- La búsqueda filtra por la descripción de la ubicación; no hay geocodificación.

## Requisitos

- Flutter 3.41.6 / Dart 3.11.4 (verificado), Android SDK 36.
- Backend en ejecución (ver `backend/README.md`), en este equipo en el puerto **8081**.

## Configuración de la URL del backend

Un solo punto: `lib/core/config/app_config.dart`. Prioridad:
1. URL guardada en la pantalla **Configuración** de la app (se persiste en SQLite).
2. `--dart-define=API_BASE_URL=...`
3. Por defecto `http://localhost:8081`.

| Dónde corre la app | URL |
|---|---|
| Teléfono por USB | `adb reverse tcp:8081 tcp:8081` y `http://localhost:8081` |
| Emulador Android | `http://10.0.2.2:8081` |
| Teléfono por Wi-Fi | IP LAN del PC, p. ej. `http://192.168.1.50:8081` (abrir el puerto en el firewall) |
| Servidor remoto | URL `https://...` |

HTTP sin TLS solo está habilitado en debug (`android/app/src/debug/AndroidManifest.xml`).

## Ejecutar

```powershell
cd app_movil_operacion
flutter pub get
# 1) datos de demostración hasta el acuerdo logístico (imprime el id del transportista)
$env:AGRORUTA_ADMIN_USER = "admin"; $env:AGRORUTA_ADMIN_PASSWORD = "<clave>"   # Sprint 5
python -I tool/seed_demo_sprint4.py http://localhost:8081   # imprime las cuentas creadas
# 2) teléfono por USB
adb reverse tcp:8081 tcp:8081
flutter run
```

**Cuentas (Sprint 6):** en el login, *Crear cuenta* → elegir el rol → datos.
- La cuenta queda activa y con la sesión iniciada.
- Para el marketplace no hace falta el script de semilla: basta con registrar un productor, un acopiador y un transportista, y recorrer necesidad → propuesta → contraoferta → aceptación → *Solicitar transporte* → oferta del transportista → aceptación.
- También se puede entrar con el usuario de una cuenta creada por el administrador en la web.

Flujo del transporte con datos de semilla: iniciar sesión con la cuenta del transportista (el script de semilla imprime las cuentas que crea) → abrir el acuerdo logístico → *Crear operación*
(intervalo GPS 10–360 min) → *Asignar vehículo* → *Preparar carga* → *Iniciar* (empieza el GPS,
notificación persistente) → *Capturar ahora* / esperar el intervalo → *Registrar llegada* →
*Confirmar entrega* (lo hace el receptor **con su cuenta**: cerrar sesión e ingresar como receptor) → *Finalizar* (de nuevo como transportista).

Prueba offline: activar modo avión con el transporte en curso, capturar puntos (quedan
"Pendientes" en *Ver recorrido → En el teléfono*), desactivar el modo avión: la app envía el lote
al recuperar la conectividad (también reintenta cada 60 s y con el botón de sincronizar).

## Pruebas

```powershell
flutter analyze
flutter test                                   # unitarias (SQLite FFI real + HTTP simulado)
$env:AGRORUTA_BACKEND_URL = "http://localhost:8081"
$env:AGRORUTA_ADMIN_USER = "admin"; $env:AGRORUTA_ADMIN_PASSWORD = "<clave>"   # Sprint 5
flutter test test/integration                  # transporte, lotes y marketplace (registro → acuerdos) contra el backend real
```

`backend_marketplace_test.dart` no necesita la cuenta de administrador: usa el auto-registro. Para regenerar el ícono
después de cambiar el logo, ejecuta `dart run flutter_launcher_icons`.

## Estructura

```text
lib/
├── main.dart, app_services.dart        arranque (splash), dependencias, sesión (rol, perfil)
├── core/theme/                         AppColors, AppTheme, AppTextStyles, AppButtonStyles, AppCardStyles
├── core/ui/components.dart             logo, badges, botones, estados de carga, vacío y error, tarjetas
├── core/util/catalog.dart              productos (código → etiqueta/emoji), precios y fechas
├── features/auth/                      login (correo o usuario) y registro por rol
├── features/profile/                   perfil propio (GET/PUT /profile) y formulario por rol
├── features/home/home_shell.dart       navegación Mercado · Mapa · Actividad · Perfil
├── features/market/                    MarketApi, modelos, tarjetas, hoja de propuesta y pantallas
├── features/activity/                  negociaciones, acuerdos y transporte
├── features/map/                       pestaña reservada para el mapa (próximo incremento)
├── core/config/app_config.dart         URL del backend y límites del contrato
├── core/api/                           ApiClient (JSON), ApiException/NetworkException por código
├── core/storage/local_database.dart    SQLite: settings y cola de puntos GPS
├── core/ui/error_presenter.dart        mensajes por categoría (estado, cantidad, concurrencia, ...)
├── features/participants/              participante activo (sin autenticación en V1)
├── features/lots/                      registro de lote, lista y detalle con QR (LotApi)
├── features/transport/                 modelos, TransportApi y pantallas A–H
├── features/tracking/                  GPS: LocationSource (geolocator), cola, sincronización, recorrido
├── features/environment/               observaciones ambientales (separadas del GPS)
└── features/settings/                  URL del backend
test/                                   unitarias + test/integration (backend real)
tool/seed_demo_sprint4.py               datos de demostración
```

## Lotes (registro y QR)

Botón **Lotes** en la barra de *Transportes* → lista (`GET /lots`) → **Registrar lote** (`POST /lots`)
→ tras el `201` se muestran el código legible, el QR de `publicTraceabilityUrl` y la URL copiable.
- El formulario aplica las reglas de §2.1 antes de enviar: códigos en mayúsculas, cantidad > 0 con
  hasta 3 decimales, unidad del enum, coordenadas juntas, fecha de cosecha o de producción no futura.
- El backend valida de nuevo: sus errores aparecen junto a cada campo y en un diálogo.
- No se muestra ningún resultado si el backend no confirmó el registro.
- El nombre público del productor se precarga con el participante activo si tiene la capacidad
  `PRODUCER`. Las coordenadas son opcionales y nunca se publican.

## GPS en Android

- Frecuencia = `trackingIntervalMinutes` devuelto por el backend (no fija). "Capturar ahora" toma una
  lectura adicional a pedido.
- La captura corre como **servicio en primer plano** (geolocator, `foregroundServiceType=location`,
  notificación persistente) iniciado con la app visible; por eso basta el permiso "mientras se usa
  la app" y no se pide `ACCESS_BACKGROUND_LOCATION`.
- Cada lectura se guarda primero en SQLite con su `clientPointId` (UUID) y luego se envía en lotes
  de hasta 500. Solo cambia a *sincronizado* tras un 200; los duplicados cuentan como sincronizados;
  los rechazados quedan con su motivo. Nada se borra localmente.
- Los puntos solo llevan posición; temperatura/humedad van en observaciones ambientales.
- Se descartan las lecturas con `capturedAt` anterior al `startedAt` de la operación (la posición en caché
  que entrega el proveedor al suscribirse), igual que valida el backend.

## Verificación (2026-11-09)

- `flutter analyze` sin problemas; `flutter test`: 22 OK (incluye lotes).
- `flutter test test/integration` contra el backend real (PostgreSQL 17.4, puerto 8081): OK.
- Samsung A22 (Android 13) por USB: arranque, lista, detalle, crear/asignar/preparar/iniciar, GPS real,
  captura con modo avión, sincronización automática al reconectar, llegada, entrega PARTIAL y
  finalización; captura automática cada 10 min con la pantalla apagada. Resultados contrastados con `psql` (detalle en `docs/IMPLEMENTATION_LOG.md`).
- Para quitar la conectividad con el backend en una prueba por USB no basta el modo avión: `adb reverse`
  va por el cable. Usa también `adb reverse --remove tcp:8081` y vuelve a crearlo después.

## Verificación del Sprint 6 (2026-11-25)

- `flutter analyze`: sin problemas.
- `flutter test`: 36 OK, incluidas 2 pruebas de widget a 360 dp y 3 de integración.
- `flutter build apk --debug`: OK.
- Integración real `backend_marketplace_test.dart`: OK (detalle en `docs/IMPLEMENTATION_LOG.md`).
- **No verificado en un teléfono:** la UI del Sprint 6 no se recorrió en un dispositivo, porque no había ninguno conectado.

## Limitaciones conocidas

- (Sprint 7) **Teselas:** son las públicas de OpenStreetMap, aptas para desarrollo. Para producción hace falta un proveedor de teselas (ADR-047).
- (Sprint 7) **WebSocket con la app cerrada:** no llega nada. Las notificaciones push quedan fuera de alcance; al abrir la app, todo se recarga por REST.
- (Sprint 7) **Tracking en vivo:** el GPS del transporte en curso todavía no se dibuja en el mapa.
- (Sprint 6) **Funciones sin backend todavía:**
  - fotos de perfil y de producto (no hay almacenamiento);
  - reputación (se muestra "Sin calificaciones");
  - varios vehículos por transportista (hay uno en el perfil).
- (Sprint 6) **Necesidades:** el horario y "¿necesitas transporte?" se envían como texto en `terms`, no como campos.
- (Sprint 6) **Registro abierto:** sin verificación de correo ni límite de intentos (PBI-18).

- Si el usuario fuerza el cierre de la app, Android detiene el servicio; al reabrir, la app reanuda
  la captura del transporte activo (sesión persistida). No hay reinicio tras reiniciar el teléfono.
- En Android 13+ la notificación del servicio requiere el permiso de notificaciones; la app no lo
  solicita explícitamente (la captura funciona igual, la notificación puede no verse).
- `source` siempre es `DEVICE_GPS`: geolocator no expone el proveedor (GNSS/red) del sistema fused;
  la precisión real va en `gpsAccuracyMeters`.
- Las observaciones ambientales no tienen cola persistente: si falla la red se conservan en el
  formulario y el reintento usa el mismo `clientObservationId`.
- (Sprint 5) **Inicio de sesión:** cuentas OPERATOR creadas por el administrador en la web. El token se guarda en SQLite y la sesión se restaura al reabrir la app. Un `401` (token vencido o cuenta deshabilitada) cierra la sesión **sin borrar** los puntos GPS pendientes, que se envían al volver a ingresar. Las cuentas ADMIN y REGULATOR no pueden usar la app.
- No hay mapa: el recorrido se muestra como lista (fuera del alcance del Sprint 4 según el pedido).
- Optimización de batería: en una prueba (2026-11-07), el sistema cerró el proceso tras ~9 h y la captura
  se detuvo hasta reabrir la app. Para viajes largos, excluye la app de la optimización de batería en el
  teléfono (la app aún no lo solicita).
- Sin backend, los reintentos ocurren cada 60 s, sin espera creciente.
