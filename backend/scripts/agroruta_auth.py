"""Autenticación para los scripts de demostración (Sprint 5, ADR-042).

Los scripts actúan como varios participantes a la vez. Este módulo:
  1. inicia sesión como administrador (AGRORUTA_ADMIN_USER / AGRORUTA_ADMIN_PASSWORD, variables de entorno);
  2. por cada participante que el script crea (POST /api/v1/participants), crea una cuenta OPERATOR con una
     contraseña aleatoria e inicia sesión con ella;
  3. elige el token de cada petición:
       - GET -> administrador (lee todo; el regulador solo ve /reports);
       - POST con un campo de identidad (participantId, sellerParticipantId, ...) -> ese participante;
       - POST de GPS/observaciones -> el último transportista creado;
       - otros POST (lotes, eventos, divisiones) -> el último productor creado (o uno de demostración).
Si el backend tiene la seguridad desactivada (SECURITY_ENABLED=false) no envía tokens.
"""
import json
import os
import secrets
import urllib.error
import urllib.request

IDENTITY_FIELDS = ("participantId", "sellerParticipantId", "buyerParticipantId", "requesterParticipantId",
                   "carrierParticipantId", "receiverParticipantId")


class AuthSession:
    def __init__(self, base):
        self.base = base.rstrip("/")
        self.tokens = {}          # participantId -> token
        self.credentials = {}     # participantId -> (usuario, contraseña) generados en esta ejecución
        self.last_by_type = {}    # participantType -> participantId
        self._default_producer = None
        user, password = os.environ.get("AGRORUTA_ADMIN_USER"), os.environ.get("AGRORUTA_ADMIN_PASSWORD")
        if not user or not password:
            raise SystemExit("Defina AGRORUTA_ADMIN_USER y AGRORUTA_ADMIN_PASSWORD (cuenta ADMIN del backend).")
        self.admin = self.login(user, password)

    def _raw(self, method, path, body=None, token=None):
        data = None if body is None else json.dumps(body).encode("utf-8")
        headers = {"Content-Type": "application/json"}
        if token:
            headers["Authorization"] = "Bearer " + token
        req = urllib.request.Request(self.base + path, data=data, method=method, headers=headers)
        try:
            with urllib.request.urlopen(req) as resp:
                return resp.status, json.loads(resp.read() or b"null")
        except urllib.error.HTTPError as e:
            return e.code, json.loads(e.read() or b"null")

    def login(self, username, password):
        st, body = self._raw("POST", "/api/v1/auth/login", {"username": username, "password": password})
        if st != 200:
            raise SystemExit(f"No se pudo iniciar sesión como {username}: {st} {body}")
        return body["accessToken"]

    def register_operator(self, participant):
        """Crea una cuenta OPERATOR para el participante y guarda su token."""
        pid = participant["id"]
        username = "demo-" + pid[:8] + "-" + secrets.token_hex(2)
        password = secrets.token_urlsafe(18)
        st, body = self._raw("POST", "/api/v1/users", {"username": username, "password": password,
                                                       "role": "OPERATOR", "participantId": pid}, self.admin)
        if st != 201:
            raise SystemExit(f"No se pudo crear la cuenta del participante {pid}: {st} {body}")
        self.tokens[pid] = self.login(username, password)
        self.credentials[pid] = (username, password)
        self.last_by_type[participant.get("participantType")] = pid
        return self.tokens[pid]

    def _producer_token(self):
        pid = self.last_by_type.get("PRODUCER") or self.last_by_type.get("INTERMEDIARY")
        if pid:
            return self.tokens[pid]
        if self._default_producer is None:
            st, p = self._raw("POST", "/api/v1/participants",
                              {"displayName": "Productor de demostración (script)", "participantType": "PRODUCER"}, self.admin)
            assert st == 201, (st, p)
            self._default_producer = self.register_operator(p)
        return self._default_producer

    def token_for(self, method, path, body):
        if path.startswith("/api/v1/public/") or path.startswith("/lote/") or path == "/api/v1/auth/login":
            return None
        if method == "GET" or path.startswith("/api/v1/participants") or path.startswith("/api/v1/users"):
            return self.admin
        if isinstance(body, dict):
            for field in IDENTITY_FIELDS:
                pid = body.get(field)
                if pid in self.tokens:
                    return self.tokens[pid]
        if "/tracking-points" in path or "/environmental-observations" in path:
            pid = self.last_by_type.get("CARRIER")
            if pid:
                return self.tokens[pid]
        return self._producer_token()

    def headers(self, method, path, body):
        token = self.token_for(method, path, body)
        return {"Authorization": "Bearer " + token} if token else {}

    def after(self, method, path, status, body):
        """Llamar tras cada respuesta: registra la cuenta de los participantes que crea el script."""
        if method == "POST" and path == "/api/v1/participants" and status == 201 and isinstance(body, dict):
            self.register_operator(body)


def session_or_none(base):
    """Sin seguridad en el backend (SECURITY_ENABLED=false): None y los scripts no envían tokens."""
    if os.environ.get("AGRORUTA_NO_AUTH") == "1":
        return None
    return AuthSession(base)
