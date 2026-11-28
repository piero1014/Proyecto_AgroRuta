import 'package:flutter/material.dart';

import '../../app_services.dart';
import '../../core/theme/app_colors.dart';
import '../../core/theme/app_theme.dart';
import '../../core/util/catalog.dart';
import '../../core/util/formatters.dart';
import '../tracking/location_source.dart';
import 'profile_models.dart';

const producerTypes = ['Pequeño productor', 'Mediano productor', 'Asociación / cooperativa', 'Empresa agroindustrial'];
const collectorBusinessTypes = ['Centro de acopio', 'Mayorista de mercado', 'Exportador', 'Agroindustria', 'Minorista'];
const vehicleTypes = ['Camioneta', 'Camión pequeño', 'Camión mediano', 'Camión grande', 'Camión refrigerado', 'Furgón'];

/// Estado editable del perfil (registro y edición comparten el formulario).
class ProfileFormController {
  ProfileFormController([ProfileFields? f]) {
    if (f == null) return;
    documentType = f.documentType;
    documentNumber.text = f.documentNumber;
    phone.text = f.phone;
    location.text = f.locationDescription;
    latitude = f.latitude;
    longitude = f.longitude;
    operationZone.text = f.operationZone ?? '';
    businessType = f.businessType;
    mainProducts = [...f.mainProducts];
    vehicleType = f.vehicleType;
    vehicleCapacity.text = f.vehicleCapacity == null ? '' : formatQuantity(f.vehicleCapacity);
    vehicleCapacityUnit = f.vehicleCapacityUnit ?? 'KG';
    vehicleDetails.text = f.vehicleDetails ?? '';
    commercialInfo.text = f.commercialInfo ?? '';
    showOnMap = f.showOnMap;
  }

  String documentType = 'DNI';
  final documentNumber = TextEditingController();
  final phone = TextEditingController();
  final location = TextEditingController();
  double? latitude;
  double? longitude;
  final operationZone = TextEditingController();
  String? businessType;
  List<String> mainProducts = [];
  String? vehicleType;
  final vehicleCapacity = TextEditingController();
  String vehicleCapacityUnit = 'KG';
  final vehicleDetails = TextEditingController();
  final commercialInfo = TextEditingController();
  bool showOnMap = false;

  ProfileFields build() => ProfileFields(
        documentType: documentType,
        documentNumber: documentNumber.text,
        phone: phone.text,
        locationDescription: location.text,
        latitude: latitude,
        longitude: longitude,
        operationZone: operationZone.text,
        businessType: businessType,
        mainProducts: mainProducts,
        vehicleType: vehicleType,
        vehicleCapacity: double.tryParse(vehicleCapacity.text.trim().replaceAll(',', '.')),
        vehicleCapacityUnit: vehicleCapacityUnit,
        vehicleDetails: vehicleDetails.text,
        commercialInfo: commercialInfo.text,
        showOnMap: showOnMap,
      );

  void dispose() {
    for (final c in [documentNumber, phone, location, operationZone, vehicleCapacity, vehicleDetails, commercialInfo]) {
      c.dispose();
    }
  }
}

/// Campos generales + específicos del rol. [errors] usa las claves del contrato (también `profile.x` del backend).
class ProfileFieldsForm extends StatefulWidget {
  const ProfileFieldsForm({super.key, required this.controller, required this.role, this.errors = const {}});

  final ProfileFormController controller;
  final AppRole role;
  final Map<String, String> errors;

  @override
  State<ProfileFieldsForm> createState() => _ProfileFieldsFormState();
}

class _ProfileFieldsFormState extends State<ProfileFieldsForm> {
  bool _locating = false;
  String? _locationNote;

  ProfileFormController get c => widget.controller;

  String? _err(String k) => widget.errors[k] ?? widget.errors['profile.$k'];

  Future<void> _useMyLocation() async {
    setState(() {
      _locating = true;
      _locationNote = null;
    });
    try {
      final src = AppServices.instance.tracking.location;
      await src.ensurePermission();
      final fix = await src.current();
      setState(() {
        c.latitude = double.parse(fix.latitude.toStringAsFixed(6));
        c.longitude = double.parse(fix.longitude.toStringAsFixed(6));
        _locationNote = 'Coordenadas guardadas (${c.latitude}, ${c.longitude}). Escribe también una referencia.';
      });
    } on LocationPermissionException catch (e) {
      setState(() => _locationNote = e.message);
    } catch (e) {
      setState(() => _locationNote = 'No se pudo obtener la ubicación: $e');
    } finally {
      if (mounted) setState(() => _locating = false);
    }
  }

  Widget _gap() => const SizedBox(height: 12);

  Widget _choiceChips(String label, List<String> options, String? value, ValueChanged<String> onChanged, {String? error}) =>
      Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Text(label, style: AppTextStyles.muted),
        const SizedBox(height: 6),
        Wrap(spacing: 8, runSpacing: 8, children: [
          for (final o in options)
            ChoiceChip(label: Text(o), selected: value == o, onSelected: (_) => setState(() => onChanged(o))),
        ]),
        if (error != null) Padding(padding: const EdgeInsets.only(top: 4), child: Text(error, style: const TextStyle(color: AppColors.danger, fontSize: 12))),
      ]);

  Widget _productsPicker(String label) => Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Text(label, style: AppTextStyles.muted),
        const SizedBox(height: 6),
        Wrap(spacing: 8, runSpacing: 8, children: [
          for (final p in productCatalog)
            FilterChip(
              label: Text('${p.emoji} ${p.label}'),
              selected: c.mainProducts.contains(p.code),
              onSelected: (on) => setState(() => on ? c.mainProducts.add(p.code) : c.mainProducts.remove(p.code)),
            ),
        ]),
        if (_err('mainProducts') != null)
          Padding(padding: const EdgeInsets.only(top: 4), child: Text(_err('mainProducts')!, style: const TextStyle(color: AppColors.danger, fontSize: 12))),
      ]);

  @override
  Widget build(BuildContext context) {
    final role = widget.role;
    return Column(crossAxisAlignment: CrossAxisAlignment.stretch, children: [
      Row(children: [
        SizedBox(
          width: 110,
          child: DropdownButtonFormField<String>(
            initialValue: c.documentType,
            isExpanded: true,
            decoration: const InputDecoration(labelText: 'Documento'),
            items: [for (final d in documentTypes) DropdownMenuItem(value: d, child: Text(d))],
            onChanged: (v) => setState(() => c.documentType = v ?? 'DNI'),
          ),
        ),
        const SizedBox(width: 10),
        Expanded(
          child: TextField(
            key: const Key('documentNumber'),
            controller: c.documentNumber,
            keyboardType: c.documentType == 'CE' ? TextInputType.text : TextInputType.number,
            decoration: InputDecoration(labelText: 'Número', errorText: _err('documentNumber')),
          ),
        ),
      ]),
      _gap(),
      TextField(
        key: const Key('phone'),
        controller: c.phone,
        keyboardType: TextInputType.phone,
        decoration: InputDecoration(labelText: 'Teléfono', hintText: '+51 987 654 321', prefixIcon: const Icon(Icons.phone_outlined), errorText: _err('phone')),
      ),
      _gap(),
      TextField(
        key: const Key('location'),
        controller: c.location,
        decoration: InputDecoration(
          labelText: role == AppRole.collector ? 'Ubicación del negocio' : 'Ubicación / dirección',
          hintText: 'Distrito, provincia, referencia',
          prefixIcon: const Icon(Icons.place_outlined),
          errorText: _err('location'),
          suffixIcon: _locating
              ? const Padding(padding: EdgeInsets.all(12), child: SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2)))
              : IconButton(tooltip: 'Usar mi ubicación', icon: const Icon(Icons.my_location), onPressed: _useMyLocation),
        ),
      ),
      if (_locationNote != null || c.latitude != null)
        Padding(
          padding: const EdgeInsets.only(top: 4, left: 4),
          child: Text(_locationNote ?? 'Coordenadas: ${c.latitude}, ${c.longitude}', style: AppTextStyles.muted),
        ),
      SwitchListTile(
        key: const Key('showOnMap'),
        contentPadding: EdgeInsets.zero,
        title: const Text('Mostrarme en el mapa del mercado'),
        subtitle: Text(
          c.latitude == null
              ? 'Necesita tus coordenadas: toca el ícono de ubicación. Se muestran nombre, zona y ubicación aproximada (~100 m); nunca tu teléfono, documento ni correo.'
              : 'Se muestran nombre, zona y ubicación aproximada (~100 m); nunca tu teléfono, documento ni correo.',
          style: AppTextStyles.muted,
        ),
        value: c.showOnMap,
        onChanged: (v) => setState(() => c.showOnMap = v),
      ),
      const SizedBox(height: 12),
      Text('INFORMACIÓN DE ${role.label.toUpperCase()}', style: AppTextStyles.sectionLabel),
      const SizedBox(height: 10),
      if (role != AppRole.collector) ...[
        TextField(
          key: const Key('operationZone'),
          controller: c.operationZone,
          decoration: InputDecoration(
            labelText: role == AppRole.producer ? 'Zona de producción' : 'Zona de operación',
            hintText: role == AppRole.producer ? 'Valle de Lurín' : 'Lima – Callao – Huaral',
            errorText: _err('operationZone'),
          ),
        ),
        _gap(),
      ],
      if (role == AppRole.producer) ...[
        _choiceChips('Tipo de productor (opcional)', producerTypes, c.businessType, (v) => c.businessType = v),
        _gap(),
        _productsPicker('Productos principales'),
      ],
      if (role == AppRole.collector) ...[
        _choiceChips('Tipo de negocio', collectorBusinessTypes, c.businessType, (v) => c.businessType = v, error: _err('businessType')),
        _gap(),
        _productsPicker('Productos que compras habitualmente'),
      ],
      if (role == AppRole.carrier) ...[
        _choiceChips('Tipo de vehículo', vehicleTypes, c.vehicleType, (v) => c.vehicleType = v, error: _err('vehicleType')),
        _gap(),
        Row(children: [
          Expanded(
            child: TextField(
              key: const Key('vehicleCapacity'),
              controller: c.vehicleCapacity,
              keyboardType: const TextInputType.numberWithOptions(decimal: true),
              decoration: InputDecoration(labelText: 'Capacidad de carga', errorText: _err('vehicleCapacity')),
            ),
          ),
          const SizedBox(width: 10),
          SizedBox(
            width: 110,
            child: DropdownButtonFormField<String>(
              initialValue: c.vehicleCapacityUnit,
              isExpanded: true,
              decoration: const InputDecoration(labelText: 'Unidad'),
              items: const [
                DropdownMenuItem(value: 'KG', child: Text('kg')),
                DropdownMenuItem(value: 'T', child: Text('t')),
                DropdownMenuItem(value: 'BOX', child: Text('cajas')),
              ],
              onChanged: (v) => setState(() => c.vehicleCapacityUnit = v ?? 'KG'),
            ),
          ),
        ]),
        _gap(),
        TextField(
          controller: c.vehicleDetails,
          decoration: const InputDecoration(labelText: 'Datos del vehículo (opcional)', hintText: 'Placa, marca, refrigeración…'),
        ),
      ],
      if (role != AppRole.carrier) ...[
        _gap(),
        TextField(
          controller: c.commercialInfo,
          maxLines: 2,
          decoration: const InputDecoration(labelText: 'Información comercial (opcional)', hintText: 'Volúmenes, temporadas, condiciones de pago…'),
        ),
      ],
    ]);
  }
}
