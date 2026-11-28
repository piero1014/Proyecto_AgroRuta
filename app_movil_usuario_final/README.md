# App de usuario final — AgroRuta Consulta (Flutter, Android)

App para consumidores: escanea el QR de la etiqueta (o ingresa la URL o el código) y muestra la
trazabilidad pública del lote. No requiere cuenta, no modifica datos y no incluye marketplace,
negociación ni transporte.

## Endpoint consumido

Únicamente `GET /api/v1/public/traceability/{publicToken}` (`contracts/domain-contracts.md` §3,
`contracts/api-conventions.md`). El token es el último segmento de la URL del QR (`.../lote/<token>`,
§2.1), por lo que la app funciona aunque el QR apunte a la web o al backend.

| Respuesta | Pantalla |
|---|---|
| 200 | Ficha del lote |
| 404 `PUBLIC_TRACEABILITY_NOT_FOUND` | "Código no encontrado" (token inexistente, revocado o mal formado) |
| Sin red o tiempo agotado | "No se pudo consultar" con *Reintentar* |
| Otro error | Código HTTP y del backend, con *Reintentar* |

Si el texto no tiene el formato del token (`^[A-Za-z0-9_-]{20,128}$`), la app no consulta al backend.

## Pantallas y campos mostrados

- **Inicio:** *Escanear QR*, ingreso manual y servidor en uso (botón de ajustes para pruebas).
- **Escáner:** cámara trasera, solo códigos QR y linterna. Sin permiso de cámara, indica que se puede
  usar el ingreso manual.
- **Ficha:** producto y variedad, código del lote, productor (nombre público), origen, fechas de
  producción y cosecha, cantidad del lote, procedencia si es un sublote (lote original y linaje), última
  actualización e historia de eventos públicos (incluido el traslado origen → destino). Las fechas se
  muestran en hora de Perú.
- **Condiciones ambientales:** la ficha pública no las incluye en esta versión. La app lo indica y aclara
  que una estimación meteorológica no es la temperatura del producto ni acredita su inocuidad. No se
  muestran precios, contactos, coordenadas, recorrido GPS ni identificadores internos.

## Ejecutar

```powershell
cd app_movil_usuario_final
flutter pub get
# teléfono por USB con el backend en el PC (puerto 8081)
adb reverse tcp:8081 tcp:8081
flutter run --dart-define=API_BASE_URL=http://localhost:8081
# emulador: --dart-define=API_BASE_URL=http://10.0.2.2:8081
```

Por defecto usa `http://localhost:8080`. HTTP sin TLS solo está permitido en debug
(`android/app/src/debug/AndroidManifest.xml`).

## Pruebas

```powershell
flutter analyze
flutter test test/consulta_test.dart            # unitarias y de widgets (HTTP simulado)
$env:AGRORUTA_BACKEND_URL = "http://localhost:8081"
$env:AGRORUTA_ADMIN_USER = "admin"; $env:AGRORUTA_ADMIN_PASSWORD = "<clave>"   # Sprint 5: prepara el lote con una cuenta productora
flutter test test/integration                    # crea un lote de demostración y lo consulta por su token
```

## Estructura

```text
lib/
├── main.dart                         ConsultaApp (recibe la API: inyectable en pruebas)
├── core/public_api.dart              AppConfig (URL), extractPublicToken, PublicTraceabilityApi, errores
├── core/public_traceability.dart     modelo §3 y formato (unidades, fechas en hora de Perú, etiquetas)
└── screens/                          home_screen, scanner_screen, lot_screen
```

Dependencias: `http` y `mobile_scanner`.

## Limitaciones

- El cambio de servidor hecho desde la app no se guarda al cerrarla (para pruebas).
- Los nombres de producto en español cubren solo algunos códigos; el resto se muestra con su código
  (el catálogo cerrado está pendiente en el contrato).
- Solo Android.

(Sprint 5) La app **no cambia** con la autenticación: la consulta pública sigue sin token.
