import 'dart:async';

import 'package:flutter/material.dart';

import '../../../app_services.dart';
import '../../../core/realtime/realtime_widgets.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_theme.dart';
import '../../../core/ui/components.dart';
import '../../../core/ui/error_presenter.dart';
import '../../../core/util/catalog.dart';
import '../../../core/util/formatters.dart';
import '../../transport/screens/transport_list_screen.dart';
import '../market_models.dart';
import '../widgets/market_cards.dart';
import '../widgets/proposal_sheet.dart';
import 'create_transport_request_screen.dart';

/// Contexto de la publicación sobre la que se negocia (producto o transporte).
class _Subject {
  _Subject.product(ProductListing this.product) : transport = null;
  _Subject.transport(TransportListing this.transport) : product = null;

  final ProductListing? product;
  final TransportListing? transport;

  String get title => product != null
      ? product!.product.label
      : (transport!.cargoDescription ?? 'Servicio de transporte');
  String get emoji => product?.product.emoji ?? '🚚';
  String get unit => product?.unit ?? transport!.unit;
  double get maxQuantity => product?.availableQuantity ?? transport!.quantity;
  bool get priceLocked => product?.priceMode == 'FIXED';
}

/// Negociación como conversación: propuestas inmutables en orden, turnos del backend
/// (`awaitingResponseFrom`) y acciones Aceptar / Rechazar / Proponer cambio.
/// Se actualiza con los eventos WebSocket de esta negociación; sin conexión, consulta por REST cada 30 s.
class NegotiationScreen extends StatefulWidget {
  const NegotiationScreen({super.key, required this.negotiationId});

  final String negotiationId;

  @override
  State<NegotiationScreen> createState() => _NegotiationScreenState();
}

class _NegotiationScreenState extends State<NegotiationScreen> with RealtimeListener {
  final _s = AppServices.instance;
  Negotiation? _n;
  _Subject? _subject;
  Object? _error;
  bool _busy = false;
  Timer? _poll;

  String get _me => _s.session.participantId!;

  @override
  void initState() {
    super.initState();
    _load();
    // Tiempo real (ADR-046): la contraparte responde → la conversación se actualiza sola.
    listenRealtime((e) => e.isNegotiation && e.entityId == widget.negotiationId, (_) => _load(silent: true));
    // Respaldo solo si WebSocket está desconectado.
    _poll = Timer.periodic(const Duration(seconds: 30), (_) {
      if (mounted && !_busy && !_s.realtime.isConnected && (_n?.isOpen ?? false)) _load(silent: true);
    });
  }

  @override
  void dispose() {
    _poll?.cancel();
    super.dispose();
  }

  Future<void> _load({bool silent = false}) async {
    try {
      final n = await _s.market.getNegotiation(widget.negotiationId);
      final subject = _subject ??
          (n.market == 'PRODUCT'
              ? _Subject.product(await _s.market.resolveProductListing(n.listingId))
              : _Subject.transport(await _s.market.resolveTransportListing(n.listingId)));
      final before = _n;
      if (!mounted) return;
      setState(() {
        _n = n;
        _subject = subject;
        _error = null;
      });
      if (silent && before != null && n.proposals.length > before.proposals.length && n.last?.proposedByParticipantId != _me) {
        showSnack(context, 'Nueva propuesta recibida');
      } else if (silent && before != null && before.effectiveStatus != n.effectiveStatus) {
        showSnack(context, 'La negociación cambió: ${negotiationStatusView(n.effectiveStatus).$1}');
      }
    } catch (e) {
      if (!silent && mounted) setState(() => _error = e);
    }
  }

  Future<void> _run(Future<Negotiation> Function() action, String done) async {
    setState(() => _busy = true);
    try {
      final n = await action();
      if (!mounted) return;
      setState(() => _n = n);
      showSnack(context, done);
    } catch (e) {
      if (mounted) await showErrorDialog(context, e);
      await _load(silent: true);
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _counter() async {
    final n = _n!;
    final last = n.last!;
    final subj = _subject!;
    final input = await showProposalSheet(
      context,
      title: 'Proponer cambio',
      unit: subj.unit,
      currency: last.currency,
      maxQuantity: subj.maxQuantity,
      initialQuantity: last.quantity,
      initialPrice: last.unitPrice,
      priceLocked: subj.priceLocked,
      transport: n.market == 'TRANSPORT',
      pricingBasis: last.pricingBasis ?? 'PER_UNIT',
      suggestedPriceLabel: 'Última propuesta: ${formatQuantity(last.quantity, last.unit)} a ${formatMoney(last.unitPrice, last.currency)}',
    );
    if (input == null) return;
    await _run(
      () => _s.market.counteroffer(n.id, {
        'participantId': _me,
        'quantity': input.quantity,
        'unit': subj.unit,
        'unitPrice': input.unitPrice,
        'currency': last.currency,
        'pricingBasis': input.pricingBasis,
        'message': input.message,
      }),
      'Contraoferta enviada',
    );
  }

  Future<bool> _confirm(String title, String body, String action, {bool danger = false}) async =>
      await showDialog<bool>(
        context: context,
        builder: (ctx) => AlertDialog(
          title: Text(title),
          content: Text(body),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Volver')),
            FilledButton(
              style: danger ? FilledButton.styleFrom(backgroundColor: AppColors.danger) : null,
              onPressed: () => Navigator.pop(ctx, true),
              child: Text(action),
            ),
          ],
        ),
      ) ??
      false;

  Future<void> _accept() async {
    final last = _n!.last!;
    final ok = await _confirm(
      'Aceptar propuesta',
      'Se registrará un acuerdo por ${formatQuantity(last.quantity, last.unit)} a '
          '${formatMoney(last.unitPrice, last.currency)}${last.pricingBasis == 'FLAT' ? ' (total)' : '/${unitLabel(last.unit)}'} '
          '— total ${formatMoney(last.totalAmount, last.currency)}. El pago se coordina fuera de la plataforma.',
      'Aceptar',
    );
    if (ok) await _run(() => _s.market.accept(_n!.id, _me), '¡Acuerdo registrado!');
  }

  Future<void> _reject() async {
    if (await _confirm('Rechazar propuesta', 'La negociación se cerrará como rechazada.', 'Rechazar', danger: true)) {
      await _run(() => _s.market.reject(_n!.id, _me), 'Propuesta rechazada');
    }
  }

  Future<void> _cancel() async {
    if (await _confirm('Cancelar negociación', 'La negociación se cerrará para ambas partes.', 'Cancelar negociación', danger: true)) {
      await _run(() => _s.market.cancel(_n!.id, _me), 'Negociación cancelada');
    }
  }

  @override
  Widget build(BuildContext context) {
    final n = _n;
    return Scaffold(
      appBar: AppBar(title: const Text('Negociación')),
      body: _error != null
          ? ErrorState(error: _error!, onRetry: _load)
          : n == null || _subject == null
              ? const LoadingState()
              : RefreshIndicator(
                  onRefresh: _load,
                  child: ListView(padding: const EdgeInsets.only(bottom: 24), children: [
                    _SummaryCard(n: n, subject: _subject!, me: _me),
                    const SectionHeader('Propuestas'),
                    for (final p in n.proposals) _ProposalBubble(p: p, mine: p.proposedByParticipantId == _me),
                    if (!n.isOpen) _ClosedBanner(n: n, me: _me),
                  ]),
                ),
      bottomNavigationBar: n == null || !n.isOpen ? null : _actions(n),
    );
  }

  Widget _actions(Negotiation n) {
    final myTurn = n.isMyTurn(_me);
    return SafeArea(
      child: Container(
        padding: const EdgeInsets.fromLTRB(16, 10, 16, 10),
        decoration: const BoxDecoration(color: AppColors.white, border: Border(top: BorderSide(color: AppColors.border))),
        child: myTurn
            ? Column(mainAxisSize: MainAxisSize.min, children: [
                PrimaryButton(key: const Key('acceptNegotiation'), label: 'Aceptar', icon: Icons.handshake_outlined, busy: _busy, onPressed: _accept),
                const SizedBox(height: 8),
                Row(children: [
                  Expanded(child: SecondaryButton(label: 'Rechazar', danger: true, onPressed: _busy ? null : _reject)),
                  const SizedBox(width: 8),
                  Expanded(child: SecondaryButton(key: const Key('counterNegotiation'), label: 'Proponer cambio', onPressed: _busy ? null : _counter)),
                ]),
              ])
            : Row(children: [
                const Icon(Icons.hourglass_top, color: AppColors.warning),
                const SizedBox(width: 8),
                Expanded(child: ParticipantName(n.counterpartOf(_me), prefix: 'Esperando respuesta de ', style: AppTextStyles.body)),
                TextButton(onPressed: _busy ? null : _cancel, child: const Text('Cancelar')),
              ]),
      ),
    );
  }
}

class _SummaryCard extends StatelessWidget {
  const _SummaryCard({required this.n, required this.subject, required this.me});

  final Negotiation n;
  final _Subject subject;
  final String me;

  @override
  Widget build(BuildContext context) {
    final last = n.last;
    final (label, tone) = negotiationStatusView(n.effectiveStatus);
    final p = subject.product;
    final t = subject.transport;
    return AppCard(
      highlighted: n.isMyTurn(me),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Row(children: [
          Text(subject.emoji, style: const TextStyle(fontSize: 30)),
          const SizedBox(width: 10),
          Expanded(child: Text(subject.title, style: AppTextStyles.headline)),
          StatusBadge(n.isMyTurn(me) ? 'Te toca responder' : label, tone: n.isMyTurn(me) ? BadgeTone.positive : tone),
        ]),
        const SizedBox(height: 4),
        ParticipantName(n.counterpartOf(me), prefix: 'Con '),
        if (last != null) ...[
          const Divider(height: 24),
          Row(children: [
            Expanded(child: _Fig('Cantidad', formatQuantity(last.quantity, last.unit))),
            Expanded(
              child: _Fig(
                last.pricingBasis == 'FLAT' ? 'Precio (viaje)' : 'Precio',
                last.pricingBasis == 'FLAT' ? formatMoney(last.unitPrice, last.currency) : formatUnitPrice(last.unitPrice, last.currency, last.unit),
              ),
            ),
            Expanded(child: _Fig('Total', formatMoney(last.totalAmount, last.currency), strong: true)),
          ]),
        ],
        const SizedBox(height: 12),
        Wrap(spacing: 14, runSpacing: 4, children: [
          if (p != null) ...[
            InfoPill(Icons.place_outlined, p.locationDescription),
            if (p.date != null) InfoPill(Icons.event_outlined, (p.isOffer ? 'Desde ' : 'Para el ') + formatShortDate(p.date)),
            if (p.quality != null) InfoPill(Icons.workspace_premium_outlined, qualityLabel(p.quality)),
          ],
          if (t != null) ...[
            InfoPill(Icons.route_outlined, '${t.originDescription} → ${t.destinationDescription ?? '—'}'),
            if (t.date != null) InfoPill(Icons.event_outlined, formatShortDate(t.date)),
          ],
        ]),
      ]),
    );
  }
}

class _Fig extends StatelessWidget {
  const _Fig(this.label, this.value, {this.strong = false});

  final String label;
  final String value;
  final bool strong;

  @override
  Widget build(BuildContext context) => Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Text(label, style: AppTextStyles.muted),
        Text(value, style: strong ? AppTextStyles.price : AppTextStyles.cardTitle.copyWith(fontSize: 15)),
      ]);
}

class _ProposalBubble extends StatelessWidget {
  const _ProposalBubble({required this.p, required this.mine});

  final Proposal p;
  final bool mine;

  @override
  Widget build(BuildContext context) => Align(
        alignment: mine ? Alignment.centerRight : Alignment.centerLeft,
        child: Container(
          constraints: BoxConstraints(maxWidth: MediaQuery.of(context).size.width * 0.8),
          margin: const EdgeInsets.symmetric(horizontal: 16, vertical: 5),
          padding: const EdgeInsets.all(12),
          decoration: BoxDecoration(
            color: mine ? AppColors.green : AppColors.white,
            border: mine ? null : Border.all(color: AppColors.border),
            borderRadius: BorderRadius.only(
              topLeft: const Radius.circular(16),
              topRight: const Radius.circular(16),
              bottomLeft: Radius.circular(mine ? 16 : 4),
              bottomRight: Radius.circular(mine ? 4 : 16),
            ),
          ),
          child: DefaultTextStyle(
            style: TextStyle(color: mine ? AppColors.white : AppColors.darkGray, fontSize: 14),
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text(p.sequenceNumber == 1 ? (mine ? 'Tu cotización' : 'Cotización') : (mine ? 'Tu contraoferta' : 'Contraoferta'),
                  style: const TextStyle(fontSize: 12, fontWeight: FontWeight.w700)),
              const SizedBox(height: 4),
              Text(
                p.pricingBasis == 'FLAT'
                    ? '${formatQuantity(p.quantity, p.unit)} · ${formatMoney(p.unitPrice, p.currency)} por viaje'
                    : '${formatQuantity(p.quantity, p.unit)} · ${formatUnitPrice(p.unitPrice, p.currency, p.unit)}',
                style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w800),
              ),
              Text('Total: ${formatMoney(p.totalAmount, p.currency)}'),
              if (p.message != null) ...[const SizedBox(height: 6), Text('“${p.message}”')],
              const SizedBox(height: 4),
              Text(formatRelative(p.createdAt), style: const TextStyle(fontSize: 11)),
            ]),
          ),
        ),
      );
}

class _ClosedBanner extends StatelessWidget {
  const _ClosedBanner({required this.n, required this.me});

  final Negotiation n;
  final String me;

  @override
  Widget build(BuildContext context) {
    final (label, tone) = negotiationStatusView(n.effectiveStatus);
    final accepted = n.effectiveStatus == 'ACCEPTED';
    return AppCard(
      highlighted: accepted,
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Row(children: [
          Icon(accepted ? Icons.verified : Icons.info_outline, color: accepted ? AppColors.green : AppColors.mediumGray),
          const SizedBox(width: 8),
          Expanded(child: Text(accepted ? 'Acuerdo registrado' : 'Negociación ${label.toLowerCase()}', style: AppTextStyles.cardTitle)),
          StatusBadge(label, tone: tone),
        ]),
        if (n.closeReason != null) Padding(padding: const EdgeInsets.only(top: 6), child: Text(n.closeReason!, style: AppTextStyles.muted)),
        if (accepted && n.commercialAgreementId != null) ...[
          const SizedBox(height: 8),
          const Text('Acuerdo comercial creado. Siguiente paso: coordinar el transporte de la carga.', style: AppTextStyles.body),
          const SizedBox(height: 12),
          PrimaryButton(
            key: const Key('requestTransportFromAgreement'),
            label: 'Solicitar transporte',
            icon: Icons.local_shipping_outlined,
            onPressed: () => Navigator.push(
              context,
              MaterialPageRoute(builder: (_) => CreateTransportRequestScreen(commercialAgreementId: n.commercialAgreementId)),
            ),
          ),
        ],
        if (accepted && n.logisticsAgreementId != null) ...[
          const SizedBox(height: 8),
          const Text('Acuerdo logístico creado. El transportista crea la operación y la ejecuta desde Mis viajes.', style: AppTextStyles.body),
          const SizedBox(height: 12),
          SecondaryButton(
            label: 'Ir a viajes',
            icon: Icons.route,
            onPressed: () => Navigator.push(context, MaterialPageRoute(builder: (_) => const TransportListScreen())),
          ),
        ],
      ]),
    );
  }
}
