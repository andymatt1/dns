-- ============================================================
-- EscudoWeb · Sistema de licencias (Supabase / PostgreSQL)
-- Pega este archivo completo en: SQL Editor → Run
-- ============================================================

-- 1) Licencias generadas por ti (desde tu PC)
create table if not exists public.licenses (
  id          uuid primary key default gen_random_uuid(),
  code        text not null unique,          -- ESCUDO-XXXX-XXXX-XXXX
  max_devices int  not null default 2,       -- máximo 2 dispositivos
  note        text not null default '',      -- a quién la vendiste (opcional)
  active      boolean not null default true, -- false = revocada
  created_at  timestamptz not null default now()
);

-- 2) Activaciones: una fila por dispositivo que usa el código
create table if not exists public.activations (
  id          uuid primary key default gen_random_uuid(),
  license_id  uuid not null references public.licenses(id) on delete cascade,
  device_id   text not null,                 -- ANDROID_ID del teléfono
  created_at  timestamptz not null default now(),
  unique (license_id, device_id)             -- un dispositivo, una vez
);

-- 3) Seguridad: nadie toca las tablas directamente (sin políticas = denegado)
alter table public.licenses     enable row level security;
alter table public.activations  enable row level security;

-- 4) Función de activación atómica y segura.
--    security definer: corre con permisos de administrador,
--    pero solo hace UNA cosa: validar y registrar la activación.
create or replace function public.activate_license(p_code text, p_device_id text)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_license public.licenses%rowtype;
  v_count   int;
begin
  -- Entradas mínimas
  if p_code is null or length(trim(p_code)) < 6
     or p_device_id is null or length(trim(p_device_id)) < 8 then
    return jsonb_build_object('ok', false, 'error', 'Código o dispositivo inválido.');
  end if;

  -- Buscar el código activo (formato sin importar mayúsculas/espacios)
  select * into v_license
    from licenses
   where code = upper(regexp_replace(trim(p_code), '\s+', '', 'g'))
     and active = true;

  if not found then
    return jsonb_build_object('ok', false, 'error', 'El código no existe o fue revocado.');
  end if;

  -- Si este dispositivo ya lo activó: éxito idempotente
  if exists (select 1 from activations
              where license_id = v_license.id and device_id = p_device_id) then
    return jsonb_build_object(
      'ok', true, 'already', true,
      'devices', (select count(*) from activations where license_id = v_license.id),
      'max', v_license.max_devices
    );
  end if;

  -- Contar dispositivos usados
  select count(*) into v_count
    from activations where license_id = v_license.id;

  if v_count >= v_license.max_devices then
    return jsonb_build_object(
      'ok', false,
      'error', 'Este código ya está activado en ' || v_license.max_devices ||
               ' dispositivos. Contacta al vendedor.'
    );
  end if;

  -- Registrar (si otro dispositivo entra al mismo tiempo, unique lo resuelve)
  begin
    insert into activations (license_id, device_id)
    values (v_license.id, p_device_id);
  exception when unique_violation then
    return jsonb_build_object('ok', true, 'already', true, 'max', v_license.max_devices);
  end;

  return jsonb_build_object(
    'ok', true, 'already', false,
    'devices', v_count + 1, 'max', v_license.max_devices
  );
end;
$$;

-- 5) La app (clave anon) SOLO puede llamar a esta función.
revoke execute on function public.activate_license(text, text) from public;
revoke execute on function public.activate_license(text, text) from anon;
grant  execute on function public.activate_license(text, text) to anon;
grant  execute on function public.activate_license(text, text) to authenticated;
