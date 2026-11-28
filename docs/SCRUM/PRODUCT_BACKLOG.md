# Product Backlog

Prioridad inicial propuesta. El Product Owner/docente/equipo puede reordenar según valor y tiempo disponible.

| ID | Product Backlog Item | Prioridad | Criterio de aceptación resumido | Estado |
|---|---|---|---|---|
| PBI-01 | Registrar lote con código único | Alta | Un participante operativo registra datos mínimos y el backend persiste el lote | En progreso (backend implementado; falta la app operativa) |
| PBI-02 | Generar token público y QR del lote | Alta | Se genera URL pública no basada en ID interno | En progreso (backend implementado; falta mostrar el QR en la app) |
| PBI-03 | Consultar trazabilidad pública por QR | Alta | Consumidor visualiza datos públicos del lote | En progreso (endpoint público implementado; falta la app del usuario final) |
| PBI-04 | Mostrar lotes registrados en web | Media | Administrador consulta listado básico | En progreso (endpoint `GET /api/v1/lots` implementado; falta la web) |
| PBI-05 | Registrar eventos de trazabilidad | Alta | Se agrega evento cronológico asociado al lote | Backend hecho (Sprint 2, verificado en PostgreSQL); falta consumo en apps |
| PBI-06 | Registrar división de lote | Alta | Fracciones conservan vínculo con lote padre | Backend hecho (Sprint 2, verificado en PostgreSQL, incluida la concurrencia); falta consumo en apps |
| PBI-07 | Publicar oferta de producto | Alta | Vendedor publica producto/cantidad/unidad/ubicación | Backend hecho (Sprint 3). App operativa hecha (Sprint 6): UI de marketplace, verificada contra el backend real; falta recorrido en teléfono |
| PBI-08 | Publicar demanda de compra | Alta | Comprador publica necesidad | Backend hecho (Sprint 3). App operativa hecha (Sprint 6): UI de marketplace, verificada contra el backend real; falta recorrido en teléfono |
| PBI-09 | Negociar mediante cotizaciones | Alta | Partes envían y aceptan/rechazan propuestas | Backend hecho (Sprint 3). App operativa hecha (Sprint 6): UI de marketplace, verificada contra el backend real; falta recorrido en teléfono |
| PBI-10 | Reservar cantidades aceptadas | Alta | No se compromete más cantidad que la disponible | Backend hecho (Sprint 3, con concurrencia). App operativa hecha (Sprint 6): UI de marketplace, verificada contra el backend real; falta recorrido en teléfono |
| PBI-11 | Publicar oferta logística | Media | Transportista publica capacidad y disponibilidad | Backend hecho (Sprint 3). App operativa hecha (Sprint 6): UI de marketplace, verificada contra el backend real; falta recorrido en teléfono |
| PBI-12 | Solicitar transporte | Media | Participante solicita traslado | Backend hecho (Sprint 3). App operativa hecha (Sprint 6): UI de marketplace, verificada contra el backend real; falta recorrido en teléfono |
| PBI-13 | Registrar operación y puntos GPS | Media | Posiciones incluyen captura/recepción/precisión | Backend y app operativa hechos (Sprint 4): GPS real periódico y offline verificado en Android 13 |
| PBI-14 | Mostrar seguimiento del transporte | Media | Usuario autorizado consulta recorrido registrado | API y app operativa (lista de historial, filtro y última ubicación) hechas; web: recorrido GPS en mapa Leaflet dentro de la trazabilidad del lote y última posición en el mapa de supervisión (Sprint 8). Falta el mapa en la app |
| PBI-15 | Reportes agregados del regulador | Media | Consulta de solo lectura por filtros | Hecho (Sprint 5): `GET /reports/summary` con filtro de fechas y gráficos en la web; verificado en PostgreSQL y en Chrome |
| PBI-16 | Notificaciones WebSocket | Media | Eventos autorizados se notifican en tiempo real | Hecho (Sprint 7, ADR-046): STOMP con JWT, mercado, negociaciones y transporte; verificado en el teléfono. La consulta REST queda solo como respaldo sin conexión |
| PBI-17 | Chat de negociación | Baja inicial | Mensajes persistidos y entregados en vivo | Pendiente |
| PBI-18 | Endurecimiento, pruebas y optimización | Posterior | Calidad y seguridad reforzadas | Posterior |
| PBI-19 | Modelos predictivos de vida útil (V2) | Posterior | Modelos validados con datos locales | V2 |
| PBI-20 | Consultar historial cronológico del lote | Alta | Eventos ordenados por fecha del hecho, consultables por id interno y por QR | Backend hecho (Sprint 2); falta consumo en apps |
| PBI-21 | Registrar movimientos entre ubicaciones | Alta | Se conserva origen, destino, fecha y actor | Backend hecho (Sprint 2); falta consumo en apps |
| PBI-22 | Consultar genealogía de lotes | Alta | Original, padre, sublotes, relaciones y eventos; divisiones sucesivas | Backend hecho (Sprint 2); falta consumo en apps |
| PBI-23 | Historial y genealogía en la ficha pública QR | Alta | Solo información pública autorizada | Backend hecho (Sprint 2); falta la app del usuario final |
| PBI-24 | Registrar participantes y capacidades | Alta | Participante con tipo, capacidades múltiples y estado; cada operación registra la capacidad con la que actúa | Backend hecho (Sprint 3); falta consumo en apps; sin autenticación |
| PBI-25 | Negociar y acordar servicio de transporte | Media | Cotización, contraoferta y aceptación de transporte; acuerdo logístico separado del comercial | Backend hecho (Sprint 3). App operativa hecha (Sprint 6): UI de marketplace, verificada contra el backend real; falta recorrido en teléfono |
| PBI-26 | Ejecutar el transporte acordado | Media | Asignar vehículo, preparar la carga por lote, iniciar, llegar y finalizar con transiciones válidas | Backend y app operativa hechos (Sprint 4); falta consumo en la web |
| PBI-27 | Registrar observaciones ambientales | Media | Variable, valor, unidad, captura/recepción, fuente (sensor/manual/estimación) y ámbito; nunca como temperatura del producto | Backend y app operativa hechos (Sprint 4); falta consumo en la web |
| PBI-29 | Autenticación, roles y permisos | Alta | Cuentas ADMIN/REGULATOR/OPERATOR; el servidor aplica permisos y la identidad declarada = la autenticada | Hecho (Sprint 5): backend, web y app operativa; verificado en PostgreSQL, Chrome y Android 13 |
| PBI-30 | Administración web de participantes, cuentas y marketplace | Media | Registrar participantes, crear o deshabilitar cuentas, consultar publicaciones, negociaciones y acuerdos | Hecho (Sprint 5) |
| PBI-28 | Confirmar la entrega | Media | Receptor, lotes y cantidades ≤ transportado, estado de recepción y eventos de trazabilidad | Backend y app operativa hechos (Sprint 4); falta consumo en la web |
| PBI-31 | Registro por rol y perfil propio | Alta | Productor, transportista o acopiador se registra desde la app; datos por rol validados en el servidor; perfil privado editable | Hecho (Sprint 6, ADR-044): backend + app; falta recorrido en teléfono |
| PBI-32 | Identidad visual y navegación de marketplace | Alta | Logo oficial, tema central, Mercado/Mapa/Actividad/Perfil por rol, sin saludo como inicio | Hecho (Sprint 6, ADR-045); falta recorrido en teléfono |
| PBI-33 | Mapa del mercado (flutter_map + OpenStreetMap) | Media | Marcadores por categoría, filtros y tarjeta inferior | Hecho (Sprint 7, ADR-047): coordenadas en las búsquedas, consentimiento `showOnMap`; verificado en el teléfono. Pendiente: proveedor de teselas para producción |
| PBI-34 | Vehículos del transportista como entidad | Baja | Varios vehículos con capacidad; selección al asignar | Pendiente (hoy, un vehículo en el perfil) |
| PBI-35 | Reputación de participantes | Baja | Calificación tras acuerdos completados | Pendiente (la UI muestra "Sin calificaciones") |
| PBI-36 | Centro web de monitoreo y fiscalización | Alta | Dashboard con métricas del servidor; actores, mercado con antigüedad e historial; el fiscalizador reconstruye origen → transporte → destino de un lote sin datos inventados | Hecho (Sprint 8, ADR-048): backend + web; verificado con datos reales |
| PBI-37 | Exportación CSV con filtros y auditoría | Media | El CSV respeta exactamente los filtros, en UTF-8; cada exportación queda auditada | Hecho (Sprint 8) |
| PBI-39 | Ficha pública del QR para consumidores | Alta | Sin sesión: producto, lote, estado, tiempos, condición estimada documentada, recorrido reducido y ambiente; sin inventar datos ni exponer información privada | Hecho (Sprint 9, ADR-050): backend + web; app de usuario final compatible (ignora los campos nuevos) |
| PBI-38 | Gestión de datos antiguos | Baja | Solo se elimina lo que no reconstruye trazabilidad; vista previa, doble confirmación y auditoría | Hecho (Sprint 8, ADR-049) |

## Sprint Goal sugerido para Sprint 1

Permitir registrar un lote y consultar su ficha pública mediante QR.

## No hacer ahora

No implementar todo el marketplace, chat, WebSocket, rastreo GPS completo, pagos, IA, blockchain ni pruebas exhaustivas en el primer incremento.
