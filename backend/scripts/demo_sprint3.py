"""Demo del Sprint 3 (marketplace) contra un backend en ejecucion (solo libreria estandar de Python 3).

Uso:  python backend/scripts/demo_sprint3.py [BASE_URL]
      BASE_URL por defecto: http://localhost:8080

Ejecuta los 13 pasos del criterio de demostracion y dos pruebas de concurrencia. Crea datos de
demostracion en la base de datos configurada en el backend: usar solo en desarrollo.
"""
import datetime
import json
import os
import sys
import threading
import urllib.error
import urllib.request

BASE = (sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8080").rstrip("/")

# Sprint 5: autenticación (ADR-042). Ver backend/scripts/agroruta_auth.py
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from agroruta_auth import session_or_none  # noqa: E402

AUTH = session_or_none(BASE)

TODAY = (datetime.datetime.now(datetime.timezone.utc) - datetime.timedelta(hours=5)).date()
FAILURES = []


def _call(method, path, body=None):
    data = None if body is None else json.dumps(body).encode("utf-8")
    req = urllib.request.Request(BASE + path, data=data, method=method, headers={"Content-Type": "application/json",
                                          **(AUTH.headers(method, path, body) if AUTH else {})})
    try:
        with urllib.request.urlopen(req) as resp:
            return resp.status, json.loads(resp.read() or b"null")
    except urllib.error.HTTPError as e:
        return e.code, json.loads(e.read() or b"null")



def call(method, path, body=None):
    st, resp = _call(method, path, body)
    if AUTH:
        AUTH.after(method, path, st, resp)
    return st, resp

def check(label, condition):
    print(("  OK   " if condition else "  FAIL ") + label)
    if not condition:
        FAILURES.append(label)


def participant(name, ptype, extra=None):
    st, p = call("POST", "/api/v1/participants",
                 {"displayName": name, "participantType": ptype, "capabilities": extra or []})
    check(f"{ptype} {name}: {st} capacidades={p.get('capabilities')}", st == 201)
    return p["id"]


def lot(kg):
    st, l = call("POST", "/api/v1/lots", {
        "productType": "AVOCADO", "variety": "HASS", "quantity": kg, "unit": "KG",
        "productionLocation": {"description": "Huaral, Lima, Peru"},
        "producerName": "Asociacion de Productores de Huaral (demo)", "harvestDate": "2026-11-02"})
    assert st == 201, l
    return l


def offer(seller, items, qty):
    return call("POST", "/api/v1/offers", {
        "sellerParticipantId": seller, "actingCapability": "PRODUCER", "productType": "AVOCADO", "variety": "HASS",
        "quantity": qty, "unit": "KG", "qualityGrade": "PRIMERA",
        "items": [{"lotId": i, "quantity": q, "unit": "KG"} for i, q in items],
        "priceMode": "NEGOTIABLE", "unitPrice": 5.50, "currency": "PEN",
        "pickupLocation": {"description": "Huaral, Lima"}, "availableFrom": str(TODAY),
        "deliveryTerms": "Recojo en campo"})


def quote(listing_id, who, cap, qty, price):
    return call("POST", f"/api/v1/product-listings/{listing_id}/negotiations", {
        "participantId": who, "actingCapability": cap, "quantity": qty, "unit": "KG", "unitPrice": price,
        "currency": "PEN"})


print("1-2. Registrar productor, intermediario (y transportista que tambien compra)")
producer = participant("Asociacion de Productores de Huaral (demo)", "PRODUCER")
intermediary = participant("Acopio Lima SAC (demo)", "INTERMEDIARY")
carrier = participant("Transportes Andinos (demo)", "CARRIER", ["BUYER"])

print("3. Oferta de 1000 kg de palta asociada a dos lotes (600 + 400)")
lot1, lot2 = lot(600), lot(400)
st, off = offer(producer, [(lot1["id"], 600), (lot2["id"], 400)], 1000)
check(f"{st} oferta {off.get('quantity')} {off.get('unit')} lotes={[i['lotCode'] for i in off.get('items', [])]}",
      st == 201)
offer_id = off["id"]

print("4. Demanda de compra")
st, dem = call("POST", "/api/v1/purchase-requests", {
    "buyerParticipantId": intermediary, "actingCapability": "BUYER", "productType": "AVOCADO", "variety": "HASS",
    "requestedQuantity": 800, "unit": "KG", "qualityRequirements": "Calibre 18-22",
    "deliveryLocation": {"description": "Mercado Mayorista de Lima"},
    "requiredAt": str(TODAY + datetime.timedelta(days=10)), "targetPrice": 5.00, "currency": "PEN"})
check(f"{st} demanda {dem.get('requestedQuantity')} KG", st == 201)

print("5. Consultar oferta y demanda (filtros)")
st, page = call("GET", "/api/v1/offers?productType=AVOCADO&status=ACTIVE&size=100")
check(f"ofertas activas de AVOCADO incluyen la oferta ({page['totalElements']} total)",
      any(o["id"] == offer_id for o in page["content"]))
st, page = call("GET", "/api/v1/product-listings?listingType=PURCHASE_REQUEST&location=mayorista&size=100")
check("busqueda combinada por tipo+ubicacion encuentra la demanda", any(x["id"] == dem["id"] for x in page["content"]))

print("6. Cotizacion: 700 kg a 5.00 PEN")
st, neg = quote(offer_id, intermediary, "BUYER", 700, 5.00)
check(f"{st} {neg.get('status')} total={neg['proposals'][0]['totalAmount']}", st == 201 and neg["status"] == "PENDING")
neg_id = neg["id"]

print("7. Contraoferta del productor: 5.30 PEN")
st, neg = call("POST", f"/api/v1/negotiations/{neg_id}/counteroffers",
               {"participantId": producer, "unitPrice": 5.30, "message": "Precio por calidad PRIMERA"})
check(f"{st} {neg.get('status')} historial={[p['unitPrice'] for p in neg.get('proposals', [])]}",
      st == 200 and neg["status"] == "COUNTEROFFERED" and len(neg["proposals"]) == 2)

print("8-9. Aceptar la propuesta -> acuerdo comercial")
st, acc = call("POST", f"/api/v1/negotiations/{neg_id}/accept", {"participantId": intermediary})
agr = acc.get("commercialAgreement") or {}
check(f"{st} negociacion={acc.get('negotiation', {}).get('status')} acuerdo {agr.get('quantity')} KG x "
      f"{agr.get('unitPrice')} = {agr.get('totalAmount')} {agr.get('currency')} "
      f"lotes={[(l['lotCode'], l['quantity']) for l in agr.get('lots', [])]}",
      st == 200 and agr.get("totalAmount") == 3710.0)
agreement_id = agr["id"]

print("10. Cantidades comprometidas")
st, o = call("GET", f"/api/v1/offers/{offer_id}")
_, l1 = call("GET", f"/api/v1/lots/{lot1['id']}")
_, l2 = call("GET", f"/api/v1/lots/{lot2['id']}")
check(f"oferta comprometida={o['committedQuantity']} disponible={o['availableQuantity']}; "
      f"{l1['code']} disp={l1['availableQuantity']} comp={l1['committedQuantity']}; "
      f"{l2['code']} disp={l2['availableQuantity']} comp={l2['committedQuantity']}",
      o["availableQuantity"] == 300 and l1["availableQuantity"] == 0 and l2["committedQuantity"] == 100)
_, pub = call("GET", "/api/v1/public/traceability/" + l1["publicTraceabilityUrl"].rsplit("/", 1)[1])
raw = json.dumps(pub)
check(f"ficha publica del lote sin datos comerciales (eventos={[e['type'] for e in pub['events']]})",
      "SALE_AGREED" not in raw and agreement_id not in raw and "5.3" not in raw)

print("11. Comprometer mas de lo disponible")
st, err = quote(offer_id, intermediary, "BUYER", 400, 5.30)
check(f"cotizacion de 400 kg con 300 disponibles -> {st} {err.get('code')}", st == 409)
st, err = call("POST", f"/api/v1/lots/{lot1['id']}/subdivisions",
               {"parts": [{"quantity": 1, "unit": "KG"}, {"quantity": 1, "unit": "KG"}]})
check(f"dividir lote ya comprometido -> {st} {err.get('code')}", st == 409)

print("12. Transportista publica disponibilidad")
st, tof = call("POST", "/api/v1/transport-offers", {
    "carrierParticipantId": carrier, "vehicleType": "REFRIGERATED_TRUCK", "capacityQuantity": 5000,
    "capacityUnit": "KG", "operatingZone": {"description": "Lima Norte"}, "routesDescription": "Huaral - Lima - Callao",
    "availableFrom": str(TODAY), "availableUntil": str(TODAY + datetime.timedelta(days=30)), "refrigerated": True,
    "priceMode": "NEGOTIABLE", "rate": 800, "pricingBasis": "FLAT", "currency": "PEN"})
check(f"{st} oferta de transporte {tof.get('vehicleType')} {tof.get('capacityQuantity')} KG", st == 201)

print("13. Solicitar y negociar un servicio de transporte")
st, treq = call("POST", "/api/v1/transport-requests", {
    "requesterParticipantId": intermediary, "actingCapability": "BUYER",
    "cargoDescription": "Palta Hass 700 kg en jabas", "productType": "AVOCADO", "quantity": 700, "unit": "KG",
    "pickupLocation": {"description": "Huaral, Lima"}, "deliveryLocation": {"description": "Mercado Mayorista de Lima"},
    "requiredDate": str(TODAY + datetime.timedelta(days=3)), "refrigerationRequired": False,
    "specialRequirements": "No apilar mas de 8 jabas", "relatedCommercialAgreementId": agreement_id})
check(f"{st} solicitud de transporte vinculada al acuerdo comercial", st == 201)
st, tneg = call("POST", f"/api/v1/transport-listings/{treq['id']}/negotiations", {
    "participantId": carrier, "actingCapability": "CARRIER", "quantity": 700, "unit": "KG", "unitPrice": 900,
    "pricingBasis": "FLAT", "currency": "PEN", "message": "Incluye estiba"})
check(f"{st} cotizacion del transportista 900 PEN", st == 201)
st, tneg = call("POST", f"/api/v1/negotiations/{tneg['id']}/counteroffers",
                {"participantId": intermediary, "unitPrice": 750})
check(f"{st} contraoferta 750 PEN -> {tneg.get('status')}", st == 200)
st, tacc = call("POST", f"/api/v1/negotiations/{tneg['id']}/accept", {"participantId": carrier})
la = tacc.get("logisticsAgreement") or {}
check(f"{st} acuerdo logistico total={la.get('totalAmount')} {la.get('currency')} "
      f"{la.get('pickupLocationDescription')} -> {la.get('deliveryLocationDescription')} "
      f"comercial vinculado={la.get('relatedCommercialAgreementId') == agreement_id}",
      st == 200 and la.get("totalAmount") == 750.0 and tacc.get("commercialAgreement") is None)

print("Extra A. Concurrencia: dos aceptaciones simultaneas de 600 kg sobre una oferta de 1000 kg")
l3 = lot(1000)
_, off2 = offer(producer, [(l3["id"], 1000)], 1000)
_, na = quote(off2["id"], intermediary, "BUYER", 600, 5.4)
_, nb = quote(off2["id"], carrier, "BUYER", 600, 5.4)
results = []
threads = [threading.Thread(target=lambda n=n: results.append(
    call("POST", f"/api/v1/negotiations/{n['id']}/accept", {"participantId": producer})[0])) for n in (na, nb)]
[t.start() for t in threads]
[t.join() for t in threads]
_, l3a = call("GET", f"/api/v1/lots/{l3['id']}")
check(f"estados={sorted(results)} lote disp={l3a['availableQuantity']} comp={l3a['committedQuantity']}",
      sorted(results) == [200, 409] and l3a["committedQuantity"] == 600 and l3a["availableQuantity"] == 400)

print("Extra B. Concurrencia: aceptacion de 1000 kg vs division del mismo lote (Sprint 2)")
l4 = lot(1000)
_, off3 = offer(producer, [(l4["id"], 1000)], 1000)
_, nc = quote(off3["id"], intermediary, "BUYER", 1000, 5.4)
results = {}
t1 = threading.Thread(target=lambda: results.__setitem__("accept", call(
    "POST", f"/api/v1/negotiations/{nc['id']}/accept", {"participantId": producer})[0]))
t2 = threading.Thread(target=lambda: results.__setitem__("subdivide", call(
    "POST", f"/api/v1/lots/{l4['id']}/subdivisions",
    {"parts": [{"quantity": 600, "unit": "KG"}, {"quantity": 400, "unit": "KG"}]})[0]))
[t.start() for t in (t1, t2)]
[t.join() for t in (t1, t2)]
_, l4a = call("GET", f"/api/v1/lots/{l4['id']}")
ok = sorted(results.values()) in ([200, 409], [201, 409])
check(f"resultados={results} lote disp={l4a['availableQuantity']} comp={l4a['committedQuantity']} "
      f"(solo una operacion puede usar los 1000 kg)", ok and l4a["availableQuantity"] == 0)

print()
print("RESULTADO:", "TODO OK" if not FAILURES else f"{len(FAILURES)} FALLO(S): {FAILURES}")
sys.exit(1 if FAILURES else 0)
