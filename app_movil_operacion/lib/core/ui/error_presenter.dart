import 'package:flutter/material.dart';

import '../../features/tracking/location_source.dart';
import '../api/api_exception.dart';

/// Traduce un error a título + explicación según su categoría (no un mensaje genérico único).
class PresentedError {
  PresentedError(this.title, this.message, {this.details = const [], this.icon = Icons.error_outline, this.code});

  final String title;
  final String message;
  final List<String> details;
  final IconData icon;
  final String? code;

  static PresentedError of(Object error) {
    if (error is NetworkException) {
      return PresentedError(
        'Sin conexión con el servidor',
        'No se pudo contactar al backend. Revisa la red o la URL en Configuración. '
            'Los datos capturados en el teléfono se conservan y se sincronizarán al recuperar la conexión.',
        icon: Icons.cloud_off,
      );
    }
    if (error is LocationPermissionException) {
      return PresentedError('Ubicación no disponible', error.message, icon: Icons.location_off);
    }
    if (error is ApiException) {
      final details = error.details.map((d) => d.toString()).toList();
      final (title, hint, icon) = switch (error.kind) {
        ErrorKind.invalidState => (
            'Acción no permitida en el estado actual',
            'El estado del transporte cambió o no admite esta acción. Se recargó la información.',
            Icons.block
          ),
        ErrorKind.insufficientQuantity => (
            'Cantidad insuficiente',
            'La cantidad solicitada supera lo disponible.',
            Icons.production_quantity_limits
          ),
        ErrorKind.concurrency => (
            'Conflicto de concurrencia',
            'Otra acción modificó el mismo registro al mismo tiempo. Recarga y vuelve a intentar.',
            Icons.sync_problem
          ),
        ErrorKind.duplicate => ('Registro duplicado', 'Ya existe un registro equivalente.', Icons.copy_all),
        ErrorKind.validation => ('Datos inválidos', 'El servidor rechazó los datos enviados.', Icons.rule),
        ErrorKind.forbidden => (
            'Acción no permitida para tu cuenta',
            'Tu participante o tu rol no pueden realizar esta acción (por ejemplo, actuar en nombre de otro).',
            Icons.person_off
          ),
        ErrorKind.notFound => ('No encontrado', 'El recurso no existe en el servidor.', Icons.search_off),
        ErrorKind.unauthorized => (
            'Sesión no válida',
            'Usuario o contraseña incorrectos, o la sesión venció. Vuelve a iniciar sesión.',
            Icons.lock_outline
          ),
        _ => ('Error del servidor', 'El servidor respondió con un error inesperado.', Icons.error_outline),
      };
      return PresentedError(title, '$hint\n\n${error.message}',
          details: details, icon: icon, code: '${error.statusCode} ${error.code}');
    }
    return PresentedError('Error', error.toString());
  }
}

Future<void> showErrorDialog(BuildContext context, Object error) {
  final p = PresentedError.of(error);
  return showDialog<void>(
    context: context,
    builder: (ctx) => AlertDialog(
      icon: Icon(p.icon),
      title: Text(p.title),
      content: SingleChildScrollView(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(p.message),
            for (final d in p.details) Padding(padding: const EdgeInsets.only(top: 6), child: Text('• $d')),
            if (p.code != null)
              Padding(
                padding: const EdgeInsets.only(top: 12),
                child: Text(p.code!, style: Theme.of(ctx).textTheme.bodySmall),
              ),
          ],
        ),
      ),
      actions: [TextButton(onPressed: () => Navigator.pop(ctx), child: const Text('Entendido'))],
    ),
  );
}

/// Bloque de error en línea con botón de reintento.
class ErrorPanel extends StatelessWidget {
  const ErrorPanel({super.key, required this.error, this.onRetry});

  final Object error;
  final VoidCallback? onRetry;

  @override
  Widget build(BuildContext context) {
    final p = PresentedError.of(error);
    return Card(
      color: Theme.of(context).colorScheme.errorContainer,
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Row(children: [Icon(p.icon), const SizedBox(width: 8), Expanded(child: Text(p.title, style: Theme.of(context).textTheme.titleMedium))]),
            const SizedBox(height: 8),
            Text(p.message),
            for (final d in p.details) Text('• $d'),
            if (p.code != null) Text(p.code!, style: Theme.of(context).textTheme.bodySmall),
            if (onRetry != null) Align(alignment: Alignment.centerRight, child: TextButton(onPressed: onRetry, child: const Text('Reintentar'))),
          ],
        ),
      ),
    );
  }
}

void showSnack(BuildContext context, String text) {
  ScaffoldMessenger.of(context)
    ..hideCurrentSnackBar()
    ..showSnackBar(SnackBar(content: Text(text)));
}
