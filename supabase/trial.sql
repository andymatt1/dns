-- ============================================================
-- Registro de dispositivos que ya usaron la prueba gratis (v1.5.1)
-- Evita que alguien repita la prueba de 1 hora borrando los datos
-- de la app o reinstalándola.
--
-- Ejecutar en: Supabase → SQL Editor → New query → Run
-- ============================================================

create table if not exists public.trial_devices (
  device_id text primary key,
  used_at   timestamptz not null default now()
);

-- Sin políticas de RLS: nadie puede leer ni escribir esta tabla
-- desde la API REST. Solo se toca por la función de abajo.
alter table public.trial_devices enable row level security;

-- Devuelve true  = el dispositivo es nuevo y quedó registrado
--         false  = el dispositivo ya usó la prueba antes
-- (security definer: corre con permisos de la función, no del cliente)
create or replace function public.register_trial(p_device_id text)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
begin
  if p_device_id is null or length(trim(p_device_id)) < 6 then
    return false;
  end if;

  insert into public.trial_devices (device_id)
  values (trim(p_device_id))
  on conflict (device_id) do nothing;

  return found;  -- true si se insertó (nuevo), false si ya existía
end;
$$;

revoke execute on function public.register_trial(text)
  from public, anon, authenticated, service_role;
grant execute on function public.register_trial(text) to anon;

-- Comprobación: debe devolver false (falso device ya registrado arriba)
-- select public.register_trial('prueba-sql-ok');  -- true la primera vez
-- select public.register_trial('prueba-sql-ok');  -- false la segunda
