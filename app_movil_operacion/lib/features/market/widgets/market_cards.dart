import 'package:flutter/material.dart';

import '../../../app_services.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_theme.dart';
import '../../../core/ui/components.dart';
import '../../../core/util/catalog.dart';
import '../../../core/util/formatters.dart';
import '../../participants/participant.dart';
import '../market_models.dart';

/// Nombre público del participante (`GET /participants/{id}`, con caché). Nunca muestra datos de contacto.
class ParticipantName extends StatelessWidget {
  const ParticipantName(this.participantId, {super.key, this.style, this.prefix = ''});

  final String participantId;
  final TextStyle? style;
  final String prefix;

  @override
  Widget build(BuildContext context) {
    final dir = AppServices.instance.directory;
    final cached = dir.cached(participantId);
    if (cached != null) return _text(cached);
    return FutureBuilder<Participant?>(
      future: dir.resolve(participantId),
      builder: (_, s) => s.data == null ? Text('$prefix…', style: style ?? AppTextStyles.muted) : _text(s.data!),
    );
  }

  Widget _text(Participant p) =>
      Text('$prefix${p.displayName}', maxLines: 1, overflow: TextOverflow.ellipsis, style: style ?? AppTextStyles.muted);
}

/// Etiqueta del rol que publica según la capacidad declarada en la publicación.
String actingLabel(String capability) => switch (capability) {
      'PRODUCER' => '🌱 Productor',
      'COLLECTOR' || 'INTERMEDIARY' => '🏪 Acopiador',
      'BUYER' => '🏪 Comprador',
      'SELLER' => '🌱 Vendedor',
      'CARRIER' => '🚚 Transportista',
      _ => capabilityLabel(capability),
    };

class _Emoji extends StatelessWidget {
  const _Emoji(this.emoji, {this.background = AppColors.limeSoft});

  final String emoji;
  final Color background;

  @override
  Widget build(BuildContext context) => Container(
        width: 52,
        height: 52,
        alignment: Alignment.center,
        decoration: BoxDecoration(color: background, borderRadius: BorderRadius.circular(14)),
        child: Text(emoji, style: const TextStyle(fontSize: 28)),
      );
}

/// Producto en venta (oferta). Prioriza lo accionable: qué, cuánto, precio, dónde, cuándo.
class ProductCard extends StatelessWidget {
  const ProductCard({super.key, required this.listing, this.onTap, this.actionLabel = 'Ver', this.showOwner = true, this.showStatus = false});

  final ProductListing listing;
  final VoidCallback? onTap;
  final String actionLabel;
  final bool showOwner;
  final bool showStatus;

  @override
  Widget build(BuildContext context) {
    final l = listing;
    final p = l.product;
    final (statusLabel, tone) = listingStatusView(l.status);
    return AppCard(
      onTap: onTap,
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
          _Emoji(p.emoji),
          const SizedBox(width: 12),
          Expanded(
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text([p.label, if (l.variety != null) productInfo(l.variety).label].join(' · '), style: AppTextStyles.cardTitle),
              const SizedBox(height: 2),
              Text('${formatQuantity(l.availableQuantity, l.unit)} disponibles', style: AppTextStyles.body),
              const SizedBox(height: 2),
              Text(formatUnitPrice(l.price, l.currency, l.unit), style: AppTextStyles.price),
            ]),
          ),
          if (showStatus) StatusBadge(statusLabel, tone: tone) else if (l.quality != null) StatusBadge(qualityLabel(l.quality), tone: BadgeTone.active, dot: false),
        ]),
        const SizedBox(height: 10),
        Wrap(spacing: 14, runSpacing: 4, children: [
          InfoPill(Icons.place_outlined, l.locationDescription),
          if (l.date != null) InfoPill(Icons.event_outlined, 'Desde ${formatShortDate(l.date)}'),
          if (l.lotCount > 0) InfoPill(Icons.qr_code_2, '${l.lotCount} lote(s) trazable(s)'),
        ]),
        if (showOwner || onTap != null) ...[
          const SizedBox(height: 10),
          Row(children: [
            if (showOwner) Expanded(child: ParticipantName(l.participantId, prefix: '${actingLabel(l.actingCapability)} · ')) else const Spacer(),
            if (onTap != null) TextButton(onPressed: onTap, child: Text(actionLabel)),
          ]),
        ],
      ]),
    );
  }
}

/// Necesidad de compra (demanda) publicada por un acopiador/comprador.
class NeedCard extends StatelessWidget {
  const NeedCard({super.key, required this.listing, this.onTap, this.showOwner = true, this.showStatus = false});

  final ProductListing listing;
  final VoidCallback? onTap;
  final bool showOwner;
  final bool showStatus;

  @override
  Widget build(BuildContext context) {
    final l = listing;
    final p = l.product;
    final (statusLabel, tone) = listingStatusView(l.status);
    return AppCard(
      onTap: onTap,
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
          _Emoji(p.emoji, background: const Color(0xFFE6F0FA)),
          const SizedBox(width: 12),
          Expanded(
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              const Text('NECESIDAD', style: TextStyle(fontSize: 11, fontWeight: FontWeight.w800, color: AppColors.info, letterSpacing: 1)),
              Text(p.label.toUpperCase(), style: AppTextStyles.cardTitle),
              const SizedBox(height: 2),
              Text('${formatQuantity(l.availableQuantity, l.unit)} requeridos', style: AppTextStyles.body),
              const SizedBox(height: 2),
              Text(l.price == null ? 'Precio a convenir' : 'Hasta ${formatUnitPrice(l.price, l.currency, l.unit)}', style: AppTextStyles.price),
            ]),
          ),
          if (showStatus) StatusBadge(statusLabel, tone: tone) else if (l.quality != null) StatusBadge(qualityLabel(l.quality), tone: BadgeTone.info, dot: false),
        ]),
        const SizedBox(height: 10),
        Wrap(spacing: 14, runSpacing: 4, children: [
          InfoPill(Icons.place_outlined, l.locationDescription),
          if (l.date != null) InfoPill(Icons.event_outlined, 'Para el ${formatShortDate(l.date)}'),
        ]),
        if (showOwner || onTap != null) ...[
          const SizedBox(height: 10),
          Row(children: [
            if (showOwner) Expanded(child: ParticipantName(l.participantId, prefix: '${actingLabel(l.actingCapability)} · ')) else const Spacer(),
            if (onTap != null) TextButton(onPressed: onTap, child: const Text('Ver necesidad')),
          ]),
        ],
      ]),
    );
  }
}

/// Carga que necesita transporte (solicitud). Precio sugerido = `targetPrice` de quien solicita.
class TransportCard extends StatelessWidget {
  const TransportCard({super.key, required this.listing, this.onTap, this.showStatus = false});

  final TransportListing listing;
  final VoidCallback? onTap;
  final bool showStatus;

  @override
  Widget build(BuildContext context) {
    final l = listing;
    final (statusLabel, tone) = listingStatusView(l.status);
    final emoji = l.productType == null ? '📦' : productInfo(l.productType).emoji;
    return AppCard(
      onTap: onTap,
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
          _Emoji(emoji, background: const Color(0xFFFFF3DF)),
          const SizedBox(width: 12),
          Expanded(
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text(l.cargoDescription ?? 'Carga', maxLines: 2, overflow: TextOverflow.ellipsis, style: AppTextStyles.cardTitle),
              const SizedBox(height: 2),
              Text(formatQuantity(l.quantity, l.unit), style: AppTextStyles.body),
            ]),
          ),
          if (showStatus) StatusBadge(statusLabel, tone: tone) else if (l.refrigeration) const StatusBadge('❄ Refrigerado', tone: BadgeTone.info, dot: false),
        ]),
        const SizedBox(height: 10),
        _Route(from: l.originDescription, to: l.destinationDescription ?? '—'),
        const SizedBox(height: 10),
        Row(children: [
          if (l.date != null) InfoPill(Icons.event_outlined, formatShortDate(l.date)),
          const Spacer(),
          Column(crossAxisAlignment: CrossAxisAlignment.end, children: [
            Text(l.price == null ? 'Sin precio sugerido' : 'Precio sugerido', style: AppTextStyles.muted),
            if (l.price != null) Text(formatMoney(l.price, l.currency) + (l.pricingBasis == 'PER_UNIT' ? ' /${unitLabel(l.unit)}' : ''), style: AppTextStyles.price),
          ]),
        ]),
      ]),
    );
  }
}

class _Route extends StatelessWidget {
  const _Route({required this.from, required this.to});

  final String from;
  final String to;

  @override
  Widget build(BuildContext context) => Row(children: [
        Column(children: [
          const Icon(Icons.radio_button_checked, size: 14, color: AppColors.green),
          Container(width: 2, height: 14, color: AppColors.border),
          const Icon(Icons.place, size: 16, color: AppColors.darkGreen),
        ]),
        const SizedBox(width: 8),
        Expanded(
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text(from, maxLines: 1, overflow: TextOverflow.ellipsis, style: AppTextStyles.body),
            const SizedBox(height: 10),
            Text(to, maxLines: 1, overflow: TextOverflow.ellipsis, style: AppTextStyles.body),
          ]),
        ),
      ]);
}

/// Negociación con la última propuesta y a quién le toca responder.
class NegotiationCard extends StatelessWidget {
  const NegotiationCard({super.key, required this.negotiation, required this.me, required this.title, this.emoji = '🤝', this.onTap});

  final Negotiation negotiation;
  final String me;
  final String title;
  final String emoji;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    final n = negotiation;
    final last = n.last;
    final (label, tone) = negotiationStatusView(n.effectiveStatus);
    final myTurn = n.isMyTurn(me);
    return AppCard(
      onTap: onTap,
      highlighted: myTurn,
      child: Row(children: [
        _Emoji(emoji),
        const SizedBox(width: 12),
        Expanded(
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text(title, maxLines: 1, overflow: TextOverflow.ellipsis, style: AppTextStyles.cardTitle),
            ParticipantName(n.counterpartOf(me), prefix: 'Con '),
            if (last != null)
              Text(
                '${formatQuantity(last.quantity, last.unit)} · ${formatMoney(last.unitPrice, last.currency)}'
                '${last.pricingBasis == 'FLAT' ? ' total' : '/${unitLabel(last.unit)}'}',
                style: AppTextStyles.body,
              ),
          ]),
        ),
        const SizedBox(width: 8),
        Column(crossAxisAlignment: CrossAxisAlignment.end, children: [
          myTurn ? const StatusBadge('Te toca', tone: BadgeTone.positive) : StatusBadge(label, tone: tone),
          const SizedBox(height: 6),
          Text(formatRelative(n.updatedAt), style: AppTextStyles.muted),
        ]),
      ]),
    );
  }
}
