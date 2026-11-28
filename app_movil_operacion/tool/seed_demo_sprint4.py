"""Prepara datos de DEMOSTRACION para probar la app operativa del Sprint 4 en el telefono.

Crea (con la API real del backend) productor, comprador/acopiador y transportista "(demo app S4)",
lotes (un sublote y un lote original), una oferta, el acuerdo comercial y el acuerdo logistico.
NO crea la operacion de transporte: eso se hace desde la app (A -> H).

Uso:  python -I app_movil_operacion/tool/seed_demo_sprint4.py [BASE_URL]   (por defecto http://localhost:8081)

Solo libreria estandar. Usar solo en desarrollo: los datos quedan en la BD configurada.
"""
import datetime
import json
import os
import sys
import urllib.error
import urllib.request

BASE = (sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8081").rstrip("/")

# Sprint 5: autenticación (ADR-042). Ver backend/scripts/agroruta_auth.py
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'backend', 'scripts'))
from agroruta_auth import session_or_none  # noqa: E402

AUTH = session_or_none(BASE)

TODAY = (datetime.datetime.now(datetime.timezone.utc) - datetime.timedelta(hours=5)).date()


def _call(method, path, body=None):
    data = None if body is None else json.dumps(body).encode("utf-8")
    req = urllib.request.Request(BASE + "/api/v1" + path, data=data, method=method,
                                 headers={"Content-Type": "application/json",
                                          **(AUTH.headers(method, "/api/v1" + path, body) if AUTH else {})})
    try:
        with urllib.request.urlopen(req) as resp:
            return resp.status, json.loads(resp.read() or b"null")
    except urllib.error.HTTPError as e:
        sys.exit(f"{method} {path} -> {e.code} {e.read().decode('utf-8', 'replace')}")



def call(method, path, body=None):
    st, resp = _call(method, path, body)
    if AUTH:
        AUTH.after(method, "/api/v1" + path, st, resp)
    return resp

def participant(name, ptype):
    return call("POST", "/participants", {"displayName": name, "participantType": ptype})["id"]


def lot(kg):
    return call("POST", "/lots", {
        "productType": "AVOCADO", "variety": "HASS", "quantity": kg, "unit": "KG",
        "productionLocation": {"description": "Huaral, Lima, Peru"},
        "producerName": "Productores Huaral (demo app S4)", "harvestDate": str(TODAY)})


producer = participant("Productores Huaral (demo app S4)", "PRODUCER")
buyer = participant("Acopio Lima (demo app S4)", "INTERMEDIARY")
carrier = participant("Transportes Andinos (demo app S4)", "CARRIER")
lot_a = lot(1000)
sub = call("POST", f"/lots/{lot_a['id']}/subdivisions",
           {"parts": [{"quantity": 600, "unit": "KG"}, {"quantity": 400, "unit": "KG"}]})["subLots"][0]
lot_b = lot(300)
offer = call("POST", "/offers", {
    "sellerParticipantId": producer, "actingCapability": "PRODUCER", "productType": "AVOCADO", "quantity": 900,
    "unit": "KG", "priceMode": "NEGOTIABLE", "unitPrice": 5, "currency": "PEN",
    "items": [{"lotId": sub["id"], "quantity": 600, "unit": "KG"}, {"lotId": lot_b["id"], "quantity": 300, "unit": "KG"}],
    "pickupLocation": {"description": "Huaral, Lima"}, "availableFrom": str(TODAY)})
neg = call("POST", f"/product-listings/{offer['id']}/negotiations", {
    "participantId": buyer, "actingCapability": "BUYER", "quantity": 900, "unit": "KG", "unitPrice": 5, "currency": "PEN"})
commercial = call("POST", f"/negotiations/{neg['id']}/accept", {"participantId": producer})["commercialAgreement"]
treq = call("POST", "/transport-requests", {
    "requesterParticipantId": buyer, "actingCapability": "BUYER", "cargoDescription": "Palta Hass 900 kg (demo app S4)",
    "quantity": 900, "unit": "KG", "pickupLocation": {"description": "Huaral, Lima"},
    "deliveryLocation": {"description": "Mercado Mayorista de Lima"},
    "requiredDate": str(TODAY + datetime.timedelta(days=1)), "refrigerationRequired": True,
    "relatedCommercialAgreementId": commercial["id"]})
tneg = call("POST", f"/transport-listings/{treq['id']}/negotiations", {
    "participantId": carrier, "actingCapability": "CARRIER", "quantity": 900, "unit": "KG", "unitPrice": 800,
    "pricingBasis": "FLAT", "currency": "PEN"})
logistics = call("POST", f"/negotiations/{tneg['id']}/accept", {"participantId": buyer})["logisticsAgreement"]

print("Datos de demostracion creados (no son datos reales):")
print(f"  Transportista: {carrier}")
print(f"  Receptor/comprador:               {buyer}")
print(f"  Productor:                        {producer}")
print(f"  Acuerdo logistico:                {logistics['id']}")
print(f"  Lotes: {sub['code']} (sublote de {lot_a['code']}) 600 kg; {lot_b['code']} 300 kg")
print(f"  Ficha publica del sublote: {sub['publicTraceabilityUrl']}")
if AUTH:
    print("Cuentas de la app (contraseñas aleatorias de esta ejecución; no se guardan en ningún archivo):")
    for label, pid in (("Transportista", carrier), ("Receptor/comprador", buyer), ("Productor", producer)):
        user, password = AUTH.credentials[pid]
        print(f"  {label:<19} usuario: {user}   contraseña: {password}")
