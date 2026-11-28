import 'package:agroruta_operacion/core/theme/app_theme.dart';
import 'package:agroruta_operacion/features/market/widgets/proposal_sheet.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  testWidgets('la hoja de propuesta calcula el total, valida el máximo y devuelve la propuesta (pantalla de 360 dp)', (tester) async {
    tester.view.physicalSize = const Size(360 * 3, 740 * 3);
    tester.view.devicePixelRatio = 3;
    addTearDown(tester.view.reset);

    ProposalInput? result;
    await tester.pumpWidget(MaterialApp(
      theme: AppTheme.light(),
      home: Builder(
        builder: (context) => Scaffold(
          body: Center(
            child: FilledButton(
              onPressed: () async => result = await showProposalSheet(
                context,
                title: 'Tu propuesta de compra',
                unit: 'KG',
                currency: 'PEN',
                maxQuantity: 80,
                initialPrice: 3.5,
              ),
              child: const Text('abrir'),
            ),
          ),
        ),
      ),
    ));
    await tester.tap(find.text('abrir'));
    await tester.pumpAndSettle();

    expect(find.text('S/ 280.00'), findsOneWidget, reason: '80 kg × S/ 3.50');
    await tester.enterText(find.byKey(const Key('proposalQuantity')), '100');
    await tester.tap(find.byKey(const Key('proposalSubmit')));
    await tester.pumpAndSettle();
    expect(find.text('Máximo 80 kg'), findsOneWidget);
    expect(result, isNull);

    await tester.enterText(find.byKey(const Key('proposalQuantity')), '80');
    await tester.enterText(find.byKey(const Key('proposalPrice')), '3,4');
    await tester.pumpAndSettle();
    expect(find.text('S/ 272.00'), findsOneWidget);
    await tester.tap(find.byKey(const Key('proposalSubmit')));
    await tester.pumpAndSettle();
    expect(result!.quantity, 80);
    expect(result!.unitPrice, 3.4);
    expect(tester.takeException(), isNull, reason: 'sin desbordes de diseño');
  });

  testWidgets('transporte con precio por viaje: el total es el precio', (tester) async {
    ProposalInput? result;
    await tester.pumpWidget(MaterialApp(
      theme: AppTheme.light(),
      home: Builder(
        builder: (context) => Scaffold(
          body: FilledButton(
            onPressed: () async => result = await showProposalSheet(
              context,
              title: 'Tu oferta de transporte',
              unit: 'KG',
              currency: 'PEN',
              maxQuantity: 80,
              quantityLocked: true,
              initialPrice: 85,
              transport: true,
              pricingBasis: 'FLAT',
            ),
            child: const Text('abrir'),
          ),
        ),
      ),
    ));
    await tester.tap(find.text('abrir'));
    await tester.pumpAndSettle();
    await tester.enterText(find.byKey(const Key('proposalPrice')), '95');
    await tester.pumpAndSettle();
    expect(find.text('S/ 95.00'), findsOneWidget);
    await tester.tap(find.byKey(const Key('proposalSubmit')));
    await tester.pumpAndSettle();
    expect(result!.pricingBasis, 'FLAT');
    expect(result!.unitPrice, 95);
  });
}
