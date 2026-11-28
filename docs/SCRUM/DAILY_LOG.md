# Daily Scrum — registro

Usar una entrada por día de trabajo. El Daily Scrum sirve para inspeccionar el progreso hacia el Sprint Goal y adaptar el plan; no es un informe extenso.

## Plantilla

### Fecha: AAAA-MM-DD

**¿Qué avancé desde el último Daily?**
- 

**¿Qué haré antes del siguiente Daily?**
- 

**¿Qué impedimentos tengo?**
- 

**Impacto sobre el Sprint Goal / ajuste del Sprint Backlog:**
- 

No inventar Daily Scrums retrospectivos. Si no se realizó la reunión, registrar el estado real del trabajo sin afirmar que hubo reunión.

---

### Fecha: 2026-11-07 (registro del estado del trabajo del agente backend; no se realizó una reunión Daily)

**¿Qué avancé?**
- Backend del Sprint 1: alta de lote, persistencia con Flyway, token público y URL del QR, consulta pública y listado paginado. 6 pruebas en verde sobre H2.

**¿Qué haré a continuación?**
- Verificar el arranque con PostgreSQL real y ejecutar el flujo con `curl`.
- Apoyar a las apps cliente en la integración con los contratos de §2.1.

**¿Qué impedimentos tengo?**
- No hay credenciales del PostgreSQL local y Docker Desktop estaba detenido.

**Impacto sobre el Sprint Goal / ajuste del Sprint Backlog:**
- El backend ya no bloquea a las apps. Se agregó una tarea pendiente de verificación con PostgreSQL.

---

### Fecha: 2026-11-07, Sprint 2 (registro del estado del trabajo del agente backend; no se realizó una reunión Daily)

**¿Qué avancé?**
- Se resolvió el impedimento del Sprint 1: el backend arranca en PostgreSQL 17.4 (V1 y V2 aplicadas).
- Backend del Sprint 2: eventos, movimientos, historial, división con control de disponible, genealogía y ficha pública ampliada. 9 pruebas en verde sobre H2, y escenario de aceptación verificado por HTTP contra PostgreSQL.

**¿Qué haré a continuación?**
- Apoyar a las apps cliente en el consumo de los contratos §4.1/§4.2.

**¿Qué impedimentos tengo?**
- El puerto 8080 está ocupado por Docker Desktop en este equipo; se usa 8081 para las verificaciones.
- Las apps cliente aún no existen, así que el incremento solo puede demostrarse a nivel API.

**Impacto sobre el Sprint Goal / ajuste del Sprint Backlog:**
- Los criterios de aceptación se cumplen a nivel backend. El Sprint Goal no está completo de punta a punta, porque faltan las apps.

---

### Fecha: 2026-11-07, Sprint 3 (registro del estado del trabajo del agente backend; no se realizó una reunión Daily)

**¿Qué avancé?**
- Backend del Sprint 3: participantes, marketplace de productos y de transporte, negociaciones con historial inmutable, acuerdos comerciales con reserva transaccional por lote y acuerdos logísticos. 12 pruebas en verde (H2), y escenario de 13 pasos más 2 pruebas de concurrencia verificados por HTTP contra PostgreSQL.

**¿Qué haré a continuación?**
- Apoyar la integración de las apps con los contratos §5.1, §8, §9 y §10.

**¿Qué impedimentos tengo?**
- Las apps cliente aún no existen: el incremento solo se demuestra por API.
- Sin autenticación, la identidad del participante es declarativa (`participantId`).

**Impacto sobre el Sprint Goal / ajuste del Sprint Backlog:**
- Los criterios de demostración se cumplen a nivel backend. El Sprint Goal no está completo de punta a punta porque faltan las apps.

---

### Fecha: 2026-11-07, Sprint 4 (registro del estado del trabajo del agente backend; no se realizó una reunión Daily)

**¿Qué avancé?**
- Backend del Sprint 4: ejecución del transporte, GPS por lotes offline, observaciones ambientales, entrega y eventos de hitos. 14 pruebas en verde (H2), y escenario de 11 pasos más 1 prueba de concurrencia verificados por HTTP contra PostgreSQL. Sin regresión en los demos de los Sprints 2 y 3.

**¿Qué haré a continuación?**
- Apoyar la integración de la app operativa (captura GPS periódica y cola offline) con §6.1–§6.4.

**¿Qué impedimentos tengo?**
- Las apps cliente aún no existen: la captura GPS real y el mapa no se pueden demostrar todavía.

**Impacto sobre el Sprint Goal / ajuste del Sprint Backlog:**
- Los criterios se cumplen a nivel backend. El Sprint Goal no está completo de punta a punta.

---

### Fecha: 2026-11-07, Sprint 4 (registro del estado del trabajo del agente app_movil_operacion; no se realizó una reunión Daily)

**¿Qué avancé?**
- App operativa Flutter creada desde cero (la carpeta no tenía código) e integrada con el backend real del Sprint 4: flujo del transportista A–H, GPS periódico con servicio en primer plano, cola offline SQLite, sincronización por lotes, historial/última ubicación, observaciones ambientales y entrega.
- Verificado contra Spring Boot + PostgreSQL 17.4 (prueba de integración) y en un Samsung Galaxy A22 (Android 13) con GPS real, modo avión y app en segundo plano.

**¿Qué haré a continuación?**
- Mapa del recorrido, cola persistente de observaciones ambientales, permiso de notificaciones en Android 13+.

**¿Qué impedimentos tengo?**
- El proveedor fused no garantiza la frecuencia con el teléfono quieto; se añadió un temporizador propio (ver ADR-036/bitácora).
- Sin autenticación: el participante se elige en la app.

**Impacto sobre el Sprint Goal / ajuste del Sprint Backlog:**
- Las tareas de la app operativa del Sprint 4 quedan implementadas y verificadas; la web y el mapa siguen pendientes.

---

### Fecha: 2026-11-09, Sprint 4 (registro del estado del trabajo del agente app_movil_operacion; no se realizó una reunión Daily)

**¿Qué avancé?**
- Se retomó la app desde la última prueba pendiente: la de integración contra el backend real, tras la corrección de lecturas GPS repetidas y el temporizador propio (ADR-036). Pasó contra PostgreSQL 17.4.
- En el teléfono apareció un defecto: la última posición en caché, anterior al inicio, se atribuía al viaje nuevo. Se corrigió con el `startedAt` del backend y se verificó (19 pruebas unitarias, integración y teléfono).
- Captura automática cada 10 min con la pantalla apagada: verificada.
- Pruebas 1–9 del flujo en un Samsung A22 con GPS real, modo avión y sincronización automática al reconectar (detalle en `docs/IMPLEMENTATION_LOG.md`).

**¿Qué haré a continuación?**
- Evitar que la optimización de batería cierre el proceso durante viajes largos; aplicar backoff a los reintentos; mapa del recorrido.

**¿Qué impedimentos tengo?**
- El 2026-11-07 el proceso se cerró tras ~9 h de captura sin intervención registrada. No hay logs para confirmar la causa.

**Impacto sobre el Sprint Goal / ajuste del Sprint Backlog:**
- Flujo de la app operativa verificado de punta a punta. La web y el mapa siguen pendientes.

---

### Fecha: 2026-11-09, registro del estado del trabajo (web_frontend, app_movil_usuario_final, app_movil_operacion; no se realizó una reunión Daily)

**¿Qué avancé?**
- Web: administración (lotes, transportes con recorrido GPS, participantes), regulador de solo lectura con agregados y ficha pública del QR. 15 pruebas, 3 de integración y build OK.
- App de usuario final: escaneo o ingreso del QR y ficha pública. 7 pruebas, integración y APK OK.
- App operativa: registro de lote con QR. 22 pruebas e integración OK.

**¿Qué haré a continuación?**
- Probar en el teléfono el registro → QR → escaneo con la app de consulta. Endpoint de reportes (propuesta ADR-039).

**¿Qué impedimentos tengo?**
- Falta el endpoint de reportes en el backend. Tras reconectar el teléfono se verificó registro → QR → escaneo → ficha en el dispositivo.

**Impacto sobre el Sprint Goal / ajuste del Sprint Backlog:**
- Las tareas del Sprint 1 de las tres apps cliente quedan hechas; las de los Sprints 2 y 3 en la app operativa siguen pendientes.

---

### Fecha: 2026-11-09, Sprint 5 (registro del estado del trabajo; no se realizó una reunión Daily)

**¿Qué avancé?**
- Autenticación con roles (ADMIN, REGULATOR, OPERATOR) y permisos aplicados por el servidor. La identidad declarada debe ser la autenticada, y las lecturas privadas quedan restringidas a las partes.
- Reportes agregados en el servidor y gráficas en la web; administración web de participantes, cuentas y marketplace.
- Login en la app operativa, verificado en el teléfono con tres cuentas.

**¿Qué haré a continuación?**
- Marketplace y negociación en la app operativa; cambio y recuperación de contraseña; renovación de token.

**¿Qué impedimentos tengo?**
- Ninguno bloqueante. Es un cambio incompatible de contrato: todos los clientes y scripts operativos se actualizaron en esta sesión.

**Impacto sobre el Sprint Goal / ajuste del Sprint Backlog:**
- Sprint Goal del Sprint 5 cumplido en backend, web y app operativa. Quedan pendientes el endurecimiento (PBI-18) y el marketplace móvil.

## 2026-11-25 — app_movil_operacion + backend (Sprint 6)

**¿Qué hice?**
- Diagnóstico del prompt maestro frente al código. El backend ya tenía todo el marketplace; faltaban el registro, el perfil, la UI móvil, el mapa y WebSocket.
- Registro por rol y perfil privado en el backend (ADR-044), con prueba automatizada.
- En la app: identidad visual con el logo oficial, navegación por rol, publicar producto y necesidad, negociación con turnos y contraoferta, solicitud de transporte y oferta del transportista.

**¿Qué haré a continuación?**
- Recorrer la UI en un teléfono.
- Agregar coordenadas a los resúmenes de búsqueda y un mapa con OpenStreetMap.
- Notificaciones WebSocket (PBI-16).

**¿Qué impedimentos tengo?**
- No había teléfono conectado: la UI se verificó con el análisis estático, pruebas de widget y el APK, no en un dispositivo.

**Impacto sobre el Sprint Goal / ajuste del Sprint Backlog:**
- El flujo completo, de la oportunidad al acuerdo logístico, está verificado contra el backend real. Falta la verificación visual en un dispositivo.

## 2026-11-25 (2) — backend + app_movil_operacion (Sprint 7)

**¿Qué hice?**
- WebSocket STOMP autenticado con JWT: eventos de mercado por tema y de negociación y transporte solo para las partes.
- Mapa con OpenStreetMap: categorías por rol y participantes visibles solo con consentimiento.
- Verificado en el teléfono: la necesidad apareció sola en el mapa y la contraoferta apareció sola en la negociación.

**¿Qué haré a continuación?**
- Tracking GPS en vivo en el mapa.
- Probar la reconexión real en el teléfono.
- Endurecimiento del registro abierto y proveedor de teselas (PBI-18).

**¿Qué impedimentos tengo?**
- Ninguno. Ojo: al agregar dependencias, el backend en ejecución con devtools se detiene y hay que relanzarlo.

**Impacto sobre el Sprint Goal / ajuste del Sprint Backlog:**
- Cumplido para el mercado, las negociaciones y la actividad. Queda pendiente el tracking en vivo.


## 2026-11-26 — backend + web_frontend (Sprint 8)

**¿Qué hice?**
- Supervisión de solo lectura en el backend: panel, mercado con antigüedad, actores, historial, trazabilidad por lote, mapa y CSV, con recortes por rol.
- Gestión de datos antiguos con categorías protegidas y auditoría.
- Rediseño de la web como centro de monitoreo, con vistas para administrador y fiscalizador.
- Verificado con datos reales y capturas en Chrome.

**¿Qué haré a continuación?**
- Proveedor de teselas para producción.
- Normalizar regiones para el gráfico por región.
- Transacción conjunta de la auditoría (PBI-18).

**¿Qué impedimentos tengo?**
- Ninguno.
- El fiscalizador ahora ve el detalle por lote (cambio pedido por el PO, ADR-048). Conviene que el equipo lo valide con el docente.

**Impacto sobre el Sprint Goal / ajuste del Sprint Backlog:**
- Cumplido. No hay datos antiguos reales para probar la eliminación fuera de las pruebas automatizadas.


## 2026-11-26 (2) — backend + web_frontend (Sprint 9)

**¿Qué hice?**
- Amplié la ficha pública del QR: estado, tiempo en mercado, condición estimada, recorrido reducido, resumen ambiental y caché.
- Nueva página `/traceability/{token}` para teléfono.

**¿Qué haré a continuación?**
- Usar los campos nuevos en la app de usuario final.
- Agregar rate limiting en el proxy de despliegue.

**¿Qué impedimentos tengo?**
- Ninguno. Para probar desde el teléfono hay que servir la web con `--host`, usar la IP de la red en `VITE_API_BASE_URL` y agregar ese origen a CORS.

**Impacto sobre el Sprint Goal / ajuste del Sprint Backlog:**
- Cumplido.
