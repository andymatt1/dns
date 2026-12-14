#!/usr/bin/env python3
"""
EscudoWeb · Generador de licencias (solo para el vendedor).

Uso:
  python3 licencias.py nueva [--nota "cliente"] [--dispositivos 2]
  python3 licencias.py nueva -n 5
  python3 licencias.py lista

Configura las variables SUPABASE_URL y SUPABASE_SERVICE_ROLE_KEY
abajo, o exportalas en tu terminal (NO las subas a GitHub).
"""

import json
import os
import secrets
import string
import sys
import urllib.request

# ------------------------------------------------------------------
# CONFIGURACIÓN: lee admin/.env si existe (recomendado: no va a GitHub)
# ------------------------------------------------------------------
def _cargar_env() -> None:
    ruta = os.path.join(os.path.dirname(os.path.abspath(__file__)), ".env")
    if not os.path.exists(ruta):
        return
    with open(ruta, encoding="utf-8") as f:
        for linea in f:
            linea = linea.strip()
            if not linea or linea.startswith("#") or "=" not in linea:
                continue
            clave, valor = linea.split("=", 1)
            os.environ.setdefault(clave.strip(), valor.strip().strip('"').strip("'"))


_cargar_env()

SUPABASE_URL = os.environ.get("SUPABASE_URL", "https://TU-PROYECTO.supabase.co")
SUPABASE_SERVICE_ROLE_KEY = os.environ.get(
    "SUPABASE_SERVICE_ROLE_KEY", "TU-SERVICE-ROLE-KEY"
)
# ------------------------------------------------------------------

# Alfabeto sin caracteres confusos (sin 0/O, 1/I/L)
ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"


def generar_codigo() -> str:
    bloque = lambda: "".join(secrets.choice(ALPHABET) for _ in range(4))
    return f"ESCUDO-{bloque()}-{bloque()}-{bloque()}"


def pedir(ruta: str, metodo: str = "GET", cuerpo: dict | None = None) -> dict:
    url = f"{SUPABASE_URL.rstrip('/')}{ruta}"
    datos = json.dumps(cuerpo).encode() if cuerpo is not None else None
    req = urllib.request.Request(url, data=datos, method=metodo)
    req.add_header("apikey", SUPABASE_SERVICE_ROLE_KEY)
    req.add_header("Authorization", f"Bearer {SUPABASE_SERVICE_ROLE_KEY}")
    req.add_header("Content-Type", "application/json")
    req.add_header("Prefer", "return=representation")
    with urllib.request.urlopen(req, timeout=30) as resp:
        texto = resp.read().decode()
        return json.loads(texto) if texto else {}


def nueva(n: int = 1, nota: str = "", dispositivos: int = 2) -> None:
    for _ in range(n):
        codigo = generar_codigo()
        pedir(
            "/rest/v1/licenses",
            metodo="POST",
            cuerpo={"code": codigo, "note": nota, "max_devices": dispositivos},
        )
        print(f"✅  {codigo}   (máx. {dispositivos} dispositivos"
              + (f", nota: {nota}" if nota else "") + ")")


def lista() -> None:
    filas = pedir(
        "/rest/v1/licenses?select=code,max_devices,note,active,created_at,"
        "activations(device_id,created_at)&order=created_at.desc"
    )
    if not filas:
        print("Aún no hay licencias. Crea una con: python3 licencias.py nueva")
        return
    for fila in filas:
        estado = "🟢" if fila.get("active") else "🔴 REVOCADA"
        usos = fila.get("activations") or []
        print(f"\n{estado} {fila['code']}  (usados {len(usos)}/{fila['max_devices']})")
        if fila.get("note"):
            print(f"   cliente: {fila['note']}")
        for u in usos:
            print(f"   · {u['device_id'][:12]}…  {u['created_at'][:19]}")


if __name__ == "__main__":
    args = sys.argv[1:]
    if not args or args[0] not in ("nueva", "lista"):
        print(__doc__)
        sys.exit(0)

    if args[0] == "nueva":
        n, nota, disp = 1, "", 2
        i = 0
        while i < len(args):
            if args[i] in ("-n", "--n"):
                i += 1
                n = int(args[i])
            elif args[i] == "--nota":
                i += 1
                nota = args[i]
            elif args[i] == "--dispositivos":
                i += 1
                disp = int(args[i])
            i += 1
        if "TU-PROYECTO" in SUPABASE_URL or "TU-SERVICE" in SUPABASE_SERVICE_ROLE_KEY:
            print("⚠️  Falta configurar SUPABASE_URL y SUPABASE_SERVICE_ROLE_KEY.")
            sys.exit(1)
        nueva(n, nota, disp)
    else:
        lista()
