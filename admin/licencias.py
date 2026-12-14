#!/usr/bin/env python3
"""
EscudoWeb · Generador de licencias (solo para el vendedor).

Uso:
  python3 licencias.py nueva                       # 1 código
  python3 licencias.py nueva -n 5 --nota "cliente" # 5 códigos
  python3 licencias.py lista                       # ver activaciones
  python3 licencias.py revoca ESCUDO-XXXX-XXXX-XXXX

La clave de administración vive en admin/.env (ignorado por Git).
"""

import json
import os
import sys
import urllib.error
import urllib.request

# ------------------------------------------------------------------
# CONFIGURACIÓN: lee admin/.env (no se sube a GitHub)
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

SUPABASE_URL = os.environ.get("SUPABASE_URL", "https://ahasfuqfjouyggdjgzru.supabase.co")
SUPABASE_ANON_KEY = os.environ.get("SUPABASE_ANON_KEY", "")
ADMIN_KEY = os.environ.get("ESCUDOWEB_ADMIN_KEY", "")
# ------------------------------------------------------------------

# Ejemplo de .env:
# SUPABASE_URL=https://ahasfuqfjouyggdjgzru.supabase.co
# SUPABASE_ANON_KEY=sb_publishable_...
# ESCUDOWEB_ADMIN_KEY=ESC-ADM-...


def _falta_config() -> bool:
    return (
        not SUPABASE_ANON_KEY
        or SUPABASE_ANON_KEY.startswith("PEGA")
        or not ADMIN_KEY
        or ADMIN_KEY.startswith("PEGA")
    )


def pedir_rpc(funcion: str, args: dict) -> dict:
    url = f"{SUPABASE_URL.rstrip('/')}/rest/v1/rpc/{funcion}"
    datos = json.dumps(args).encode()
    req = urllib.request.Request(url, data=datos, method="POST")
    req.add_header("apikey", SUPABASE_ANON_KEY)
    req.add_header("Authorization", f"Bearer {SUPABASE_ANON_KEY}")
    req.add_header("Content-Type", "application/json")
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            texto = resp.read().decode()
            return json.loads(texto) if texto else {}
    except urllib.error.HTTPError as e:
        detalle = e.read().decode(errors="replace")[:300]
        if e.code == 404:
            raise SystemExit(
                "⚠️  Función no encontrada. ¿Ejecutaste supabase/admin.sql en el SQL Editor?"
            )
        if e.code in (401, 403):
            raise SystemExit(f"🔒 Sin permisos (HTTP {e.code}). Revisa las claves de .env\n{detalle}")
        raise SystemExit(f"Error HTTP {e.code} del servidor Supabase.\n{detalle}")
    except urllib.error.URLError as e:
        raise SystemExit(f"🌐 Sin conexión a internet: {e.reason}")


def nueva(n: int = 1, nota: str = "", dispositivos: int = 2) -> None:
    res = pedir_rpc(
        "create_license",
        {"p_admin_key": ADMIN_KEY, "p_note": nota,
         "p_max_devices": dispositivos, "p_count": n},
    )
    if not res.get("ok"):
        raise SystemExit(f"❌ {res.get('error', 'Error desconocido.')}")
    for codigo in res["codes"]:
        print(f"✅  {codigo}   (máx. {dispositivos} dispositivos"
              + (f", nota: {nota}" if nota else "") + ")")


def lista() -> None:
    res = pedir_rpc("list_licenses", {"p_admin_key": ADMIN_KEY})
    if not res.get("ok"):
        raise SystemExit(f"❌ {res.get('error', 'Error desconocido.')}")
    filas = res.get("licenses", [])
    if not filas:
        print("Aún no hay licencias. Crea una con: python3 licencias.py nueva")
        return
    for fila in filas:
        estado = "🟢" if fila.get("active") else "🔴 REVOCADA"
        usos = fila.get("devices", [])
        print(f"\n{estado} {fila['code']}  (usados {len(usos)}/{fila['max_devices']})")
        if fila.get("note"):
            print(f"   cliente: {fila['note']}")
        for u in usos:
            print(f"   · {str(u.get('device_id', ''))[:16]}…  {str(u.get('created_at', ''))[:19]}")


def revoca(codigo: str) -> None:
    res = pedir_rpc("revoke_license", {"p_admin_key": ADMIN_KEY, "p_code": codigo})
    if not res.get("ok"):
        raise SystemExit(f"❌ {res.get('error', 'Error desconocido.')}")
    print(f"🔴 Revocado: {codigo}")


if __name__ == "__main__":
    args = sys.argv[1:]
    if not args or args[0] not in ("nueva", "lista", "revoca"):
        print(__doc__)
        sys.exit(0)

    if _falta_config():
        ruta = os.path.join(os.path.dirname(os.path.abspath(__file__)), ".env")
        print("⚠️  Falta configurar las claves.")
        print(f"   Edita: {ruta}")
        print("   y completa SUPABASE_ANON_KEY y ESCUDOWEB_ADMIN_KEY.")
        sys.exit(1)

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
        nueva(n, nota, disp)
    elif args[0] == "lista":
        lista()
    else:
        if len(args) < 2:
            raise SystemExit("Uso: python3 licencias.py revoca ESCUDO-XXXX-XXXX-XXXX")
        revoca(args[1])
