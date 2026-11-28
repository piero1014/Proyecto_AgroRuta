# Arquitectura de alto nivel

## Componentes

```text
App móvil operativa (Flutter) ─────┐
App móvil usuario final (Flutter) ├── REST API ── Spring Boot ── PostgreSQL
Web admin/regulador (React) ───────┘                  │
                                                     └── WebSocket (futuro:
                                                         negociación/notificaciones)
```

## Responsabilidades

### Backend
Fuente de verdad para reglas de negocio, validaciones, persistencia, generación de token QR, publicación de eventos de trazabilidad, marketplace y operaciones logísticas.

### App operativa
Interfaz para registrar lotes, gestionar ofertas/demandas, negociar y registrar actividades logísticas según la capacidad del participante.

### App usuario final
Escanear QR, consultar URL/token y presentar información pública. Debe funcionar como una experiencia sencilla, sin funciones comerciales internas.

### Web
Administración de la plataforma y reportes agregados del regulador. La interfaz del regulador es de solo lectura.

## Decisiones

- Empezar con un backend modular monolítico, no microservicios.
- REST para comandos y consultas persistentes.
- WebSocket/STOMP solo para notificaciones y comunicación en vivo cuando se implemente.
- GPS periódico por REST; guardar localmente si no hay conexión y sincronizar después.
- QR con token opaco que resuelve una URL pública.
- PostgreSQL como base de datos inicial.
- Contratos compartidos en `contracts/`.

## Módulos de backend sugeridos

- participants
- lots
- traceability
- marketplace
- negotiations
- logistics
- tracking
- reporting
- publicaccess

No es obligatorio implementar todos en el primer sprint.
