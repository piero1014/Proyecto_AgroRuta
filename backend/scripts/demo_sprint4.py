"""Demo del Sprint 4 (ejecucion logistica, GPS, ambiente, entrega) contra un backend en ejecucion.

Uso:  python backend/scripts/demo_sprint4.py [BASE_URL]      (por defecto http://localhost:8080)

Solo libreria estandar. Crea datos de demostracion en la BD configurada: usar solo en desarrollo.
Las ubicaciones se capturan despues del inicio y se envian juntas unos segundos mas tarde (simula offline).
"""
import datetime
import json
import os
import sys
import threading
import time
import urllib.error
import urllib.request
import uuid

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


def ok(st, body, expected=(200, 201)):
    assert st in expected, f"{st} {body}"
    return body


def iso(dt):
    return dt.astimezone(datetime.timezone.utc).isoformat().replace("+00:00", "Z")


def parse(ts):
    return datetime.datetime.fromisoformat(ts.replace("Z", "+00:00"))


def participant(name, ptype):
    return ok(*call("POST", "/api/v1/participants", {"displayName": name, "participantType": ptype}))["id"]


def lot(kg):
    return ok(*call("POST", "/api/v1/lots", {
        "productType": "AVOCADO", "variety": "HASS", "quantity": kg, "unit": "KG",
        "productionLocation": {"description": "Huaral, Lima, Peru"},
        "producerName": "Asociacion de Productores de Huaral (demo S4)", "harvestDate": "2026-11-02"}))


print("Preparacion: lote A 1000 kg -> sublotes 600/400; lote B 300 kg; acuerdo comercial y logistico")
producer = participant("Productores Huaral (demo S4)", "PRODUCER")
buyer = participant("Acopio Lima (demo S4)", "INTERMEDIARY")
carrier = participant("Transportes Andinos (demo S4)", "CARRIER")
lot_a = lot(1000)
div = ok(*call("POST", f"/api/v1/lots/{lot_a['id']}/subdivisions",
               {"parts": [{"quantity": 600, "unit": "KG"}, {"quantity": 400, "unit": "KG"}]}))
s1 = div["subLots"][0]
lot_b = lot(300)
offer = ok(*call("POST", "/api/v1/offers", {
    "sellerParticipantId": producer, "actingCapability": "PRODUCER", "productType": "AVOCADO", "quantity": 900,
    "unit": "KG", "priceMode": "NEGOTIABLE", "unitPrice": 5, "currency": "PEN",
    "items": [{"lotId": s1["id"], "quantity": 600, "unit": "KG"}, {"lotId": lot_b["id"], "quantity": 300, "unit": "KG"}],
    "pickupLocation": {"description": "Huaral, Lima"}, "availableFrom": str(TODAY)}))
neg = ok(*call("POST", f"/api/v1/product-listings/{offer['id']}/negotiations", {
    "participantId": buyer, "actingCapability": "BUYER", "quantity": 900, "unit": "KG", "unitPrice": 5,
    "currency": "PEN"}))
commercial = ok(*call("POST", f"/api/v1/negotiations/{neg['id']}/accept", {"participantId": producer}))["commercialAgreement"]
treq = ok(*call("POST", "/api/v1/transport-requests", {
    "requesterParticipantId": buyer, "actingCapability": "BUYER", "cargoDescription": "Palta Hass 900 kg",
    "quantity": 900, "unit": "KG", "pickupLocation": {"description": "Huaral, Lima"},
    "deliveryLocation": {"description": "Mercado Mayorista de Lima"},
    "requiredDate": str(TODAY + datetime.timedelta(days=1)), "refrigerationRequired": True,
    "relatedCommercialAgreementId": commercial["id"]}))
tneg = ok(*call("POST", f"/api/v1/transport-listings/{treq['id']}/negotiations", {
    "participantId": carrier, "actingCapability": "CARRIER", "quantity": 900, "unit": "KG", "unitPrice": 800,
    "pricingBasis": "FLAT", "currency": "PEN"}))
logistics = ok(*call("POST", f"/api/v1/negotiations/{tneg['id']}/accept", {"participantId": buyer}))["logisticsAgreement"]

print("1. Consultar el acuerdo logistico aceptado")
st, la = call("GET", f"/api/v1/logistics-agreements/{logistics['id']}")
check(f"{st} {la['status']} {la['pickupLocationDescription']} -> {la['deliveryLocationDescription']} "
      f"{la['quantity']} {la['unit']} comercial vinculado={la['relatedCommercialAgreementId'] == commercial['id']}",
      st == 200 and la["status"] == "ACTIVE")

print("2. Crear la operacion, asignar vehiculo y preparar")
st, op = call("POST", f"/api/v1/logistics-agreements/{logistics['id']}/transport-operations",
              {"participantId": carrier, "trackingIntervalMinutes": 15})
check(f"{st} {op['status']} lotes precargados={[(l['lotCode'], l['quantity'], 'sublote' if l['subLot'] else 'original') for l in op['lots']]}",
      st == 201 and len(op["lots"]) == 2)
op_id = op["id"]
B = f"/api/v1/transport-operations/{op_id}"
st, op = call("POST", B + "/assign", {"participantId": carrier, "driverName": "Conductor (privado)",
                                       "vehicle": {"plate": "ABC-123", "vehicleType": "REFRIGERATED_TRUCK",
                                                   "description": "Furgon refrigerado 5 t"}})
check(f"{st} {op['status']} vehiculo={op['vehicle']['plate']}", st == 200 and op["status"] == "ASSIGNED")
st, op = call("POST", B + "/prepare", {"participantId": carrier})
check(f"{st} {op['status']} acciones={op['allowedActions']}", st == 200 and op["status"] == "READY")

print("3. Iniciar el transporte")
st, op = call("POST", B + "/start", {"participantId": carrier})
check(f"{st} {op['status']} startedAt={op['startedAt']}", st == 200 and op["status"] == "IN_TRANSIT")
started = parse(op["startedAt"])
st, err = call("POST", f"/api/v1/logistics-agreements/{logistics['id']}/cancel", {"participantId": buyer})
check(f"cancelar acuerdo logistico con transporte iniciado -> {st} {err.get('code')}", st == 409)

print("4. Registrar multiples ubicaciones (lote offline, desordenado, con reenvio)")
time.sleep(4)
ids = [str(uuid.uuid4()) for _ in range(4)]
route = [(-11.48, -77.19, 1), (-11.40, -77.15, 2), (-11.95, -77.06, 3), (-12.03, -77.01, 3.5)]
points = [{"clientPointId": ids[i], "latitude": la_, "longitude": lo, "capturedAt": iso(started + datetime.timedelta(seconds=s)),
           "gpsAccuracyMeters": 10 + i, "speed": 15.0, "source": "DEVICE_GPS", "deviceReference": "android-demo"}
          for i, (la_, lo, s) in enumerate(route)]
batch = [points[2], points[0], points[3], points[1], points[0],
         {"latitude": 120, "longitude": -77, "capturedAt": iso(started + datetime.timedelta(seconds=1)),
          "gpsAccuracyMeters": 5, "source": "DEVICE_GPS"}]
st, res = call("POST", B + "/tracking-points", {"points": batch})
check(f"{st} recibidos={res['received']} aceptados={res['accepted']} duplicados={res['duplicates']} "
      f"rechazados={[(r['index'], r['field']) for r in res['rejected']]}",
      res["accepted"] == 4 and res["duplicates"] == 1 and len(res["rejected"]) == 1)
st, res = call("POST", B + "/tracking-points", {"points": batch})
check(f"reenvio del mismo lote: aceptados={res['accepted']} duplicados={res['duplicates']}", res["accepted"] == 0)

print("5. Consultar historial, ultima ubicacion e intervalo")
st, hist = call("GET", B + "/tracking-points")
check(f"historial ordenado por captura: {[(p['latitude'], p['capturedAt'][11:19]) for p in hist['content']]}",
      [p["clientPointId"] for p in hist["content"]] == ids)
st, last = call("GET", B + "/tracking-points/latest")
check(f"ultima ubicacion=({last['latitude']},{last['longitude']}) capturedAt={last['capturedAt']} receivedAt={last['receivedAt']}",
      last["clientPointId"] == ids[3])
frm = urllib.parse.quote(iso(started + datetime.timedelta(seconds=1.5)))
to = urllib.parse.quote(iso(started + datetime.timedelta(seconds=3.2)))
st, rng = call("GET", f"{B}/tracking-points?from={frm}&to={to}")
check(f"intervalo devuelve {rng['totalElements']} puntos", [p["clientPointId"] for p in rng["content"]] == ids[1:3])

print("6. Registrar observaciones ambientales")
cap = iso(started + datetime.timedelta(seconds=2))
st, res = call("POST", B + "/environmental-observations", {"observations": [
    {"variable": "AIR_TEMPERATURE", "value": 6.5, "unit": "CELSIUS", "scope": "CARGO_COMPARTMENT",
     "sourceType": "PHYSICAL_SENSOR", "sensorReference": "LOGGER-01", "capturedAt": cap},
    {"variable": "RELATIVE_HUMIDITY", "value": 88, "unit": "PERCENT", "scope": "CARGO_COMPARTMENT",
     "sourceType": "PHYSICAL_SENSOR", "sensorReference": "LOGGER-01", "capturedAt": cap},
    {"variable": "AIR_TEMPERATURE", "value": 24, "unit": "CELSIUS", "scope": "OUTDOOR_AMBIENT",
     "sourceType": "WEATHER_ESTIMATE", "provider": "Servicio meteorologico (estimado)", "capturedAt": cap,
     "latitude": -11.4, "longitude": -77.15},
    {"variable": "AIR_TEMPERATURE", "value": 20, "unit": "CELSIUS", "scope": "CARGO_COMPARTMENT",
     "sourceType": "WEATHER_ESTIMATE", "provider": "X", "capturedAt": cap}]})
check(f"{st} aceptadas={res['accepted']} rechazadas={[(r['field'], r['message']) for r in res['rejected']]}",
      res["accepted"] == 3 and len(res["rejected"]) == 1)
st, obs = call("GET", B + "/environmental-observations")
for o in obs["content"]:
    print(f"     {o['variable']} {o['value']} {o['unit']} medido={o['measured']} -> {o['interpretation']}")

print("7. Registrar la llegada al destino")
st, op = call("POST", B + "/arrive", {"participantId": carrier})
check(f"{st} {op['status']} arrivedAt={op['arrivedAt']}", st == 200 and op["status"] == "ARRIVED")

print("8. Confirmar las cantidades entregadas")
def deliver(q1, status):
    return call("POST", B + "/delivery", {
        "receiverParticipantId": buyer, "actingCapability": "BUYER", "receptionStatus": status,
        "lots": [{"lotId": s1["id"], "deliveredQuantity": q1}, {"lotId": lot_b["id"], "deliveredQuantity": 300}],
        "observations": "20 kg con dano mecanico"})
st, err = deliver(650, "PARTIAL")
check(f"entregar 650 de 600 transportados -> {st} {err.get('details', [{}])[0].get('message')}", st == 400)
st, dlv = deliver(580, "PARTIAL")
check(f"{st} {dlv.get('receptionStatus')} "
      f"{[(l['lotCode'], l['transportedQuantity'], l['deliveredQuantity'], l['rejectedQuantity']) for l in dlv.get('lots', [])]}",
      st == 201)

print("9. Finalizar el transporte")
st, op = call("POST", B + "/complete", {"participantId": carrier})
check(f"{st} {op['status']} completedAt={op['completedAt']}", st == 200 and op["status"] == "COMPLETED")

print("10. Eventos de trazabilidad generados")
st, ev = call("GET", f"/api/v1/lots/{s1['id']}/events")
transport_events = [e for e in ev if e["relatedOperationId"] == op_id]
for e in ev:
    print(f"     {e['occurredAt'][:19]} {e['eventType']:<24} publico={str(e['publicVisible']):<5} {e['description']}")
check(f"eventos del transporte en {s1['code']}: {[e['eventType'] for e in transport_events]} (ninguno por punto GPS)",
      [e["eventType"] for e in transport_events] == ["DISPATCHED", "MOVED", "DELIVERED", "DELIVERY_REJECTED"])
st, pub = call("GET", "/api/v1/public/traceability/" + s1["publicTraceabilityUrl"].rsplit("/", 1)[1])
raw = json.dumps(pub)
check(f"ficha publica: {[e['type'] for e in pub['events']]}; sin placa/conductor/GPS/sensor",
      "DELIVERY_REJECTED" not in raw and "ABC-123" not in raw and "Conductor" not in raw and "-11.95" not in raw
      and "LOGGER-01" not in raw)

print("11. Relacion con lotes originales y sublotes")
st, op = call("GET", B)
for l in op["lots"]:
    print(f"     {l['lotCode']} {'sublote de ' + l['rootLotCode'] if l['subLot'] else 'lote original'} "
          f"{l['quantity']} {l['unit']}")
check("el sublote conserva padre y lote original", op["lots"][0]["parentLotId"] == lot_a["id"]
      and op["lots"][0]["rootLotId"] == lot_a["id"] and op["lots"][1]["rootLotId"] == lot_b["id"])
st, found = call("GET", f"/api/v1/transport-operations?rootLotId={lot_a['id']}")
check("buscar transportes por lote original encuentra la operacion", [o["id"] for o in found["content"]] == [op_id])
st, ca = call("GET", f"/api/v1/commercial-agreements/{commercial['id']}")
_, s1now = call("GET", f"/api/v1/lots/{s1['id']}")
check(f"sin efecto comercial: acuerdo {ca['status']} {ca['quantity']} KG; {s1now['code']} comprometido={s1now['committedQuantity']}",
      ca["status"] == "ACTIVE" and s1now["committedQuantity"] == 600)

print("Extra. Concurrencia: dos preparaciones simultaneas de 600 kg del mismo lote de 1000 kg (sin acuerdo comercial)")
lot_c = lot(1000)
tof = ok(*call("POST", "/api/v1/transport-offers", {
    "carrierParticipantId": carrier, "vehicleType": "TRUCK", "capacityQuantity": 5000, "capacityUnit": "KG",
    "operatingZone": {"description": "Lima Norte"}, "availableFrom": str(TODAY), "refrigerated": False,
    "priceMode": "NEGOTIABLE", "rate": 500, "pricingBasis": "FLAT", "currency": "PEN"}))
ops = []
for _ in range(2):
    n = ok(*call("POST", f"/api/v1/transport-listings/{tof['id']}/negotiations", {
        "participantId": producer, "actingCapability": "PRODUCER", "quantity": 600, "unit": "KG", "unitPrice": 500,
        "pricingBasis": "FLAT", "currency": "PEN", "cargoDescription": "Palta", "pickupLocationDescription": "Huaral",
        "deliveryLocationDescription": "Lima", "serviceDate": str(TODAY + datetime.timedelta(days=1))}))
    a = ok(*call("POST", f"/api/v1/negotiations/{n['id']}/accept", {"participantId": carrier}))["logisticsAgreement"]
    o = ok(*call("POST", f"/api/v1/logistics-agreements/{a['id']}/transport-operations", {"participantId": carrier}))
    ok(*call("POST", f"/api/v1/transport-operations/{o['id']}/assign",
             {"participantId": carrier, "vehicle": {"plate": "XYZ-987", "vehicleType": "TRUCK"}}))
    ops.append(o["id"])
results = []
threads = [threading.Thread(target=lambda o=o: results.append(call(
    "POST", f"/api/v1/transport-operations/{o}/prepare",
    {"participantId": carrier, "lots": [{"lotId": lot_c["id"], "quantity": 600, "unit": "KG"}]})[0])) for o in ops]
[t.start() for t in threads]
[t.join() for t in threads]
check(f"estados={sorted(results)} (solo una operacion puede llevar esos 600 kg)", sorted(results) == [200, 409])

print()
print("RESULTADO:", "TODO OK" if not FAILURES else f"{len(FAILURES)} FALLO(S): {FAILURES}")
sys.exit(1 if FAILURES else 0)
