-- ============================================================
-- EscudoWeb · Administración de licencias (ejecutar UNA vez)
-- SQL Editor → New query → pega todo → Run
-- ============================================================

-- 1) Tabla oculta: guarda la clave de administración del vendedor.
--    RLS activo y SIN políticas = el cliente (anon) NUNCA puede leerla.
create table if not exists public.app_config (
  key   text primary key,
  value text not null
);
alter table public.app_config enable row level security;

-- Tu clave secreta de administración (generada por ti, solo en tu PC):
insert into public.app_config (key, value)
values ('admin_key', 'ESC-ADM-CH86FQZM-UEGVYXN3-D4Q83BJ2')
on conflict (key) do nothing;

-- 2) Bloque aleatorio de 4 caracteres (sin 0/O/1/I/L, sin confusiones)
create or replace function public.rand_block()
returns text
language plpgsql
as $$
declare
  alphabet constant text := 'ABCDEFGHJKMNPQRSTUVWXYZ23456789';
  r text := '';
begin
  for i in 1..4 loop
    r := r || substr(alphabet, 1 + floor(random() * length(alphabet))::int, 1);
  end loop;
  return r;
end;
$$;

-- 3) Generar licencias desde tu PC (requiere la clave de administración)
create or replace function public.create_license(
  p_admin_key   text,
  p_note        text default '',
  p_max_devices int  default 2,
  p_count       int  default 1
)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_secret text;
  v_codes  text[] := '{}';
  v_code   text;
  i        int;
begin
  -- Validar clave de administración
  select value into v_secret from app_config where key = 'admin_key';
  if v_secret is null or p_admin_key is distinct from v_secret then
    return jsonb_build_object('ok', false, 'error', 'Clave de administración incorrecta.');
  end if;

  if p_count < 1 or p_count > 50 then
    return jsonb_build_object('ok', false, 'error', 'Cantidad entre 1 y 50.');
  end if;
  if p_max_devices < 1 or p_max_devices > 10 then
    return jsonb_build_object('ok', false, 'error', 'Dispositivos entre 1 y 10.');
  end if;

  for i in 1..p_count loop
    -- Reintentar si por casualidad sale un código repetido
    loop
      v_code := 'ESCUDO-' || rand_block() || '-' || rand_block() || '-' || rand_block();
      exit when not exists (select 1 from licenses where code = v_code);
    end loop;

    insert into licenses (code, max_devices, note)
    values (v_code, p_max_devices, coalesce(p_note, ''));

    v_codes := v_codes || v_code;
  end loop;

  return jsonb_build_object('ok', true, 'codes', v_codes);
end;
$$;

-- 4) Ver tus licencias y quién las activó (desde tu PC)
create or replace function public.list_licenses(p_admin_key text)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_secret text;
begin
  select value into v_secret from app_config where key = 'admin_key';
  if v_secret is null or p_admin_key is distinct from v_secret then
    return jsonb_build_object('ok', false, 'error', 'Clave de administración incorrecta.');
  end if;

  return jsonb_build_object(
    'ok', true,
    'licenses', (
      select coalesce(jsonb_agg(x order by x->>'created_at' desc), '[]'::jsonb)
      from (
        select jsonb_build_object(
                 'code',        l.code,
                 'max_devices', l.max_devices,
                 'note',        l.note,
                 'active',      l.active,
                 'created_at',  l.created_at,
                 'devices',     coalesce(
                   (select jsonb_agg(jsonb_build_object(
                                'device_id', a.device_id,
                                'created_at', a.created_at))
                      from activations a where a.license_id = l.id),
                   '[]'::jsonb)
               ) as x
          from licenses l
      ) t
    )
  );
end;
$$;

-- 5) Revocar un código desde tu PC (pon active = false)
create or replace function public.revoke_license(p_admin_key text, p_code text)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_secret text;
begin
  select value into v_secret from app_config where key = 'admin_key';
  if v_secret is null or p_admin_key is distinct from v_secret then
    return jsonb_build_object('ok', false, 'error', 'Clave de administración incorrecta.');
  end if;

  update licenses
     set active = false
   where code = upper(regexp_replace(trim(p_code), '\s+', '', 'g'));

  if found then
    return jsonb_build_object('ok', true, 'revoked', true);
  end if;
  return jsonb_build_object('ok', false, 'error', 'Ese código no existe.');
end;
$$;

-- 6) El cliente (anon) SOLO puede llamar a estas funciones:
revoke execute on function public.create_license(text, text, int, int) from public;
revoke execute on function public.list_licenses(text)                 from public;
revoke execute on function public.revoke_license(text, text)          from public;
grant  execute on function public.create_license(text, text, int, int) to anon;
grant  execute on function public.list_licenses(text)                 to anon;
grant  execute on function public.revoke_license(text, text)          to anon;
