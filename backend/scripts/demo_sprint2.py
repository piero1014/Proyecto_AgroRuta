"""Demo del Sprint 2 contra un backend en ejecucion (solo libreria estandar de Python 3).

Uso:  python backend/scripts/demo_sprint2.py [BASE_URL]
      BASE_URL por defecto: http://localhost:8080

Ejecuta el escenario de aceptacion del Sprint 2 y una prueba de concurrencia (dos divisiones simultaneas
del mismo lote). Crea datos reales en la base de datos configurada en el backend: usar en desarrollo.
"""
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

FAILURES = []


def _call(method, path, body=None):
    data = None if body is None else json.dumps(body).encode("utf-8")
    req = urllib.request.Request(BASE + path, data=data, method=method,
                                 headers={"Content-Type": "application/json",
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


def token_of(url):
    return url.rsplit("/", 1)[1]


LOT = {
    "productType": "AVOCADO", "variety": "HASS", "quantity": 1000, "unit": "KG",
    "productionLocation": {"description": "Huaral, Lima, Peru", "latitude": -11.495, "longitude": -77.207},
    "producerName": "Asociacion de Productores de Huaral (demo)", "harvestDate": "2026-11-02",
}

print("1. Registrar lote original de 1000 kg")
st, lot = call("POST", "/api/v1/lots", LOT)
check(f"201 creado ({st}) code={lot.get('code')}", st == 201)
lot_id, lot_code, token = lot["id"], lot["code"], token_of(lot["publicTraceabilityUrl"])
print("   QR ->", lot["publicTraceabilityUrl"])

print("2. Consultar ficha publica mediante QR")
st, pub = call("GET", f"/api/v1/public/traceability/{token}")
check(f"200 ({st}), eventos={[e['type'] for e in pub['events']]}", st == 200)

print("3. Registrar evento de trazabilidad")
st, ev = call("POST", f"/api/v1/lots/{lot_id}/events", {
    "eventType": "HARVESTED", "occurredAt": "2026-11-02T08:00:00-05:00",
    "description": "Cosecha manual en campo", "actorName": "Responsable de campo (privado)",
    "location": {"description": "Fundo Las Palmas, Huaral", "latitude": -11.49, "longitude": -77.2},
    "quantity": 1000, "unit": "KG"})
check(f"201 ({st}) occurredAt={ev.get('occurredAt')} recordedAt={ev.get('recordedAt')}", st == 201)

print("4. Registrar movimiento del lote")
st, mv = call("POST", f"/api/v1/lots/{lot_id}/movements", {
    "origin": {"description": "Fundo Las Palmas, Huaral"},
    "destination": {"description": "Centro de acopio Huacho"},
    "occurredAt": "2026-11-04T10:00:00Z", "actorName": "Transportista (privado)"})
check(f"201 ({st}) {mv.get('description')}", st == 201)

print("5. Dividir en 400 / 350 / 250 kg")
st, div = call("POST", f"/api/v1/lots/{lot_id}/subdivisions", {
    "parts": [{"quantity": 400, "unit": "KG"}, {"quantity": 350, "unit": "KG"}, {"quantity": 250, "unit": "KG"}]})
check(f"201 ({st}) disponible padre={div['parentLot']['availableQuantity']}",
      st == 201 and div["parentLot"]["availableQuantity"] == 0)
subs = div["subLots"]
for s in subs:
    print(f"   {s['code']}  {s['quantity']} {s['unit']}  QR -> {s['publicTraceabilityUrl']}")

print("6. Genealogia de los tres sublotes")
for s in subs:
    st, g = call("GET", f"/api/v1/lots/{s['id']}/genealogy")
    check(f"{s['code']}: padre={g['parentLot']['code']} original={g['originalLot']['code']} "
          f"depth={g['lot']['depth']} hermanos={len(g['tree']['children'])}",
          st == 200 and g["parentLot"]["id"] == lot_id and g["originalLot"]["id"] == lot_id)

print("7. Historial cronologico del lote original")
st, hist = call("GET", f"/api/v1/lots/{lot_id}/events")
types = [e["eventType"] for e in hist]
print("   ", [(e["eventType"], e["occurredAt"]) for e in hist])
check(f"orden {types}", types == ["HARVESTED", "MOVED", "LOT_REGISTERED", "SUBDIVIDED"])

print("8. Ficha publica de los sublotes sin informacion privada")
for s in subs:
    st, p = call("GET", f"/api/v1/public/traceability/{token_of(s['publicTraceabilityUrl'])}")
    raw = json.dumps(p)
    leaks = [x for x in [lot_id, s["id"], token, "privado", "-11.49", "-77.2", "actorName", "availableQuantity"]
             if x in raw]
    check(f"{s['code']}: linaje={p['genealogy']['lineage']} eventos={[e['type'] for e in p['events']]} "
          f"fugas={leaks}", st == 200 and not leaks and p["genealogy"]["parentLotCode"] == lot_code)

print("9. Division invalida rechazada")
st, err = call("POST", f"/api/v1/lots/{lot_id}/subdivisions",
               {"parts": [{"quantity": 1, "unit": "KG"}, {"quantity": 1, "unit": "KG"}]})
check(f"sin disponible -> {st} {err.get('code')}", st == 409)
st, err = call("POST", f"/api/v1/lots/{subs[2]['id']}/subdivisions",
               {"parts": [{"quantity": 200, "unit": "KG"}, {"quantity": 100, "unit": "KG"}]})
check(f"300 kg sobre sublote de 250 kg -> {st} {err.get('code')}", st == 409)
st, err = call("POST", f"/api/v1/lots/{subs[2]['id']}/subdivisions",
               {"parts": [{"quantity": -5, "unit": "KG"}, {"quantity": 5, "unit": "KG"}]})
check(f"cantidad negativa -> {st} {err.get('code')}", st == 400)

print("Extra. Concurrencia: dos divisiones simultaneas de 600 kg sobre un lote de 1000 kg")
st, lot2 = call("POST", "/api/v1/lots", LOT)
results = []


def divide():
    results.append(call("POST", f"/api/v1/lots/{lot2['id']}/subdivisions",
                        {"parts": [{"quantity": 300, "unit": "KG"}, {"quantity": 300, "unit": "KG"}]})[0])


threads = [threading.Thread(target=divide) for _ in range(2)]
for t in threads:
    t.start()
for t in threads:
    t.join()
st, after = call("GET", f"/api/v1/lots/{lot2['id']}")
check(f"estados={sorted(results)} disponible final={after['availableQuantity']}",
      sorted(results) == [201, 409] and after["availableQuantity"] == 400)

print()
print("RESULTADO:", "TODO OK" if not FAILURES else f"{len(FAILURES)} FALLO(S): {FAILURES}")
sys.exit(1 if FAILURES else 0)
