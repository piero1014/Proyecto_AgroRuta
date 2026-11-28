import 'package:flutter/material.dart';

import '../../../app_services.dart';
import '../../../core/theme/app_theme.dart';
import '../../../core/ui/error_presenter.dart';
import '../../tracking/location_source.dart';

/// Lugar de una publicación: descripción obligatoria + coordenadas opcionales (para aparecer en el mapa).
class PlaceController {
  PlaceController({String text = '', this.latitude, this.longitude}) : description = TextEditingController(text: text);

  final TextEditingController description;
  double? latitude;
  double? longitude;

  Map<String, dynamic> toJson() => {'description': description.text.trim(), 'latitude': latitude, 'longitude': longitude};

  void dispose() => description.dispose();
}

class PlaceField extends StatefulWidget {
  const PlaceField({super.key, required this.controller, required this.label, this.hint, this.errorText, this.icon = Icons.place_outlined, this.fieldKey});

  final PlaceController controller;
  final String label;
  final String? hint;
  final String? errorText;
  final IconData icon;
  final Key? fieldKey;

  @override
  State<PlaceField> createState() => _PlaceFieldState();
}

class _PlaceFieldState extends State<PlaceField> {
  bool _locating = false;

  Future<void> _locate() async {
    setState(() => _locating = true);
    try {
      final src = AppServices.instance.tracking.location;
      await src.ensurePermission();
      final fix = await src.current();
      setState(() {
        widget.controller.latitude = double.parse(fix.latitude.toStringAsFixed(6));
        widget.controller.longitude = double.parse(fix.longitude.toStringAsFixed(6));
      });
    } on LocationPermissionException catch (e) {
      if (mounted) showSnack(context, e.message);
    } catch (e) {
      if (mounted) showSnack(context, 'No se pudo obtener la ubicación');
    } finally {
      if (mounted) setState(() => _locating = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final c = widget.controller;
    return Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
      TextField(
        key: widget.fieldKey,
        controller: c.description,
        decoration: InputDecoration(
          labelText: widget.label,
          hintText: widget.hint,
          prefixIcon: Icon(widget.icon),
          errorText: widget.errorText,
          suffixIcon: _locating
              ? const Padding(padding: EdgeInsets.all(12), child: SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2)))
              : IconButton(tooltip: 'Usar mi ubicación', icon: const Icon(Icons.my_location), onPressed: _locate),
        ),
      ),
      Padding(
        padding: const EdgeInsets.only(top: 4, left: 4),
        child: Row(children: [
          Expanded(
            child: Text(
              c.latitude == null ? 'Sin coordenadas: no aparecerá en el mapa.' : 'En el mapa: ${c.latitude}, ${c.longitude}',
              style: AppTextStyles.muted,
            ),
          ),
          if (c.latitude != null)
            TextButton(
              onPressed: () => setState(() {
                c.latitude = null;
                c.longitude = null;
              }),
              child: const Text('Quitar'),
            ),
        ]),
      ),
    ]);
  }
}
