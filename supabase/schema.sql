-- Copia de la charla, la memoria y los equipos de ADA. Pegar entero en Supabase › SQL Editor › Run.
-- Se puede correr más de una vez sin perder datos.

create table if not exists public.mensajes (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users on delete cascade,
  charla_id uuid not null,
  role text not null check (role in ('system','user','assistant','tool')),
  content text,
  tool_calls jsonb,
  tool_call_id text,
  provider_id text,
  created_at timestamptz not null default now()
);
create index if not exists mensajes_por_fecha on public.mensajes (user_id, created_at desc);

create table if not exists public.resumenes (
  charla_id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users on delete cascade,
  texto text not null,
  hasta timestamptz not null
);

create table if not exists public.memoria (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users on delete cascade,
  dato text not null,
  created_at timestamptz not null default now()
);
create index if not exists memoria_por_fecha on public.memoria (user_id, created_at);

-- Cómo es ADA con cada persona.
create table if not exists public.vinculo (
  user_id uuid primary key default auth.uid() references auth.users on delete cascade,
  texto text not null,
  cuando timestamptz not null default now()
);

-- Los hábitos y el ánimo, con todo lo anotado.
create table if not exists public.habitos (
  user_id uuid primary key default auth.uid() references auth.users on delete cascade,
  datos text not null check (length(datos) < 4000000),
  cuando timestamptz not null default now()
);

-- Equipos vinculados y órdenes. «datos», «pedido» y «respuesta» llegan ya cifrados: la base no los puede leer.
create table if not exists public.dispositivos (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users on delete cascade,
  datos text not null check (length(datos) < 20000),
  visto timestamptz not null default now()
);
create table if not exists public.ordenes (
  id uuid primary key,
  user_id uuid not null default auth.uid() references auth.users on delete cascade,
  para uuid not null references public.dispositivos on delete cascade,
  pedido text not null check (length(pedido) < 8000000),
  respuesta text check (length(respuesta) < 14000000),
  created_at timestamptz not null default now()
);
create index if not exists ordenes_por_equipo on public.ordenes (para, created_at) where respuesta is null;

-- Cada persona ve y cambia solo sus filas.
alter table public.mensajes  enable row level security;
alter table public.resumenes enable row level security;
alter table public.memoria   enable row level security;

alter table public.vinculo enable row level security;
drop policy if exists "solo yo" on public.vinculo;
create policy "solo yo" on public.vinculo for all to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
alter table public.habitos enable row level security;
drop policy if exists "solo yo" on public.habitos;
create policy "solo yo" on public.habitos for all to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
alter table public.dispositivos enable row level security;
drop policy if exists "solo yo" on public.dispositivos;
create policy "solo yo" on public.dispositivos for all to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
alter table public.ordenes enable row level security;
drop policy if exists "solo yo" on public.ordenes;
create policy "solo yo" on public.ordenes for all to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
drop policy if exists "solo yo" on public.mensajes;
drop policy if exists "solo yo" on public.resumenes;
drop policy if exists "solo yo" on public.memoria;
create policy "solo yo" on public.mensajes  for all to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy "solo yo" on public.resumenes for all to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
create policy "solo yo" on public.memoria   for all to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);

-- Desde 2026 Supabase no publica las tablas nuevas en la API si no se lo pide.
revoke all on public.mensajes, public.resumenes, public.memoria, public.vinculo, public.habitos, public.dispositivos, public.ordenes from anon;
grant select, insert, update, delete on public.mensajes, public.resumenes, public.memoria, public.vinculo, public.habitos, public.dispositivos, public.ordenes to authenticated;

-- ---- Puente con Duet (2.5) ----

-- De quién es esta base: ADA anota acá la cuenta de la persona al entrar, para que Duet sepa a quién escribirle.
create table if not exists public.ada_dueno (
  unico boolean primary key default true check (unico),
  user_id uuid not null unique default auth.uid() references auth.users on delete cascade,
  desde timestamptz not null default now()
);

-- Lo que Duet le deja a ADA. Duet escribe con su conector, como administrador; ADA solo lee y marca.
create table if not exists public.avisos_duet (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users on delete cascade,
  clave text not null,                 -- la misma clave actualiza el aviso en vez de repetirlo
  tipo text not null check (tipo in ('sugerencia','importante','pendiente','tarea','resumen','respuesta')),
  titulo text not null check (length(titulo) <= 80),
  texto text not null check (length(texto) <= 600),   -- lo que ADA dice en voz alta
  estado text check (estado in ('trabajando','listo_revisar','listo_responder','frenada','esperando','resuelta','proxima')),
  opciones text[] check (coalesce(array_length(opciones, 1), 0) <= 3),
  prioridad smallint not null default 1 check (prioridad between 0 and 2),  -- 2 = decir apenas pueda
  pasos jsonb not null default '[]'::jsonb check (jsonb_typeof(pasos) = 'array'),  -- [{"texto":"…","estado":"hecho|en_curso|pendiente"}]
  proximo_paso text check (length(proximo_paso) <= 200),
  motivo text check (length(motivo) <= 300),          -- por qué pregunta, o qué la frena
  vence timestamptz,
  creado timestamptz not null default now(),
  actualizado timestamptz not null default now(),
  anunciado timestamptz,               -- ADA lo dijo
  visto timestamptz,                   -- la persona lo abrió o dijo que ya está
  unique (user_id, clave)
);
create index if not exists avisos_sin_ver on public.avisos_duet (user_id, actualizado desc) where visto is null;

-- Si Duet cambia un aviso que ya se contó, vuelve a ser novedad. En una tarea, solo si cambió el estado o la pregunta.
create or replace function public.aviso_cambio() returns trigger language plpgsql set search_path = '' as $$
begin
  if (new.titulo, new.texto, new.estado, new.opciones, new.prioridad, new.pasos, new.proximo_paso, new.motivo, new.vence)
     is distinct from (old.titulo, old.texto, old.estado, old.opciones, old.prioridad, old.pasos, old.proximo_paso, old.motivo, old.vence) then
    new.actualizado := now();
    if (new.estado, new.opciones) is distinct from (old.estado, old.opciones)
       or (new.tipo <> 'tarea' and (new.titulo, new.texto) is distinct from (old.titulo, old.texto)) then
      new.anunciado := null; new.visto := null;
    end if;
  end if;
  return new;
end $$;
drop trigger if exists aviso_cambio on public.avisos_duet;
create trigger aviso_cambio before update on public.avisos_duet for each row execute function public.aviso_cambio();

-- Lo que ADA le manda a Duet, solo después de un sí.
create table if not exists public.para_duet (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null default auth.uid() references auth.users on delete cascade,
  texto text not null check (length(texto) between 1 and 2000),
  en_respuesta_a uuid references public.avisos_duet on delete set null,
  creado timestamptz not null default now(),
  estado text not null default 'nuevo' check (estado in ('nuevo','leido','hecho','no_se_puede')),
  respuesta text check (length(respuesta) <= 2000)
);
create index if not exists pedidos_nuevos on public.para_duet (user_id, creado) where estado = 'nuevo';

alter table public.ada_dueno   enable row level security;
alter table public.avisos_duet enable row level security;
alter table public.para_duet   enable row level security;
drop policy if exists "solo yo" on public.ada_dueno;
create policy "solo yo" on public.ada_dueno for select to authenticated using ((select auth.uid()) = user_id);
drop policy if exists "me anoto" on public.ada_dueno;
create policy "me anoto" on public.ada_dueno for insert to authenticated with check ((select auth.uid()) = user_id);
drop policy if exists "leo mis avisos" on public.avisos_duet;
create policy "leo mis avisos" on public.avisos_duet for select to authenticated using ((select auth.uid()) = user_id);
drop policy if exists "marco mis avisos" on public.avisos_duet;
create policy "marco mis avisos" on public.avisos_duet for update to authenticated using ((select auth.uid()) = user_id) with check ((select auth.uid()) = user_id);
drop policy if exists "mis pedidos" on public.para_duet;
create policy "mis pedidos" on public.para_duet for select to authenticated using ((select auth.uid()) = user_id);
drop policy if exists "mando pedidos" on public.para_duet;
create policy "mando pedidos" on public.para_duet for insert to authenticated with check ((select auth.uid()) = user_id and estado = 'nuevo' and respuesta is null
  and (en_respuesta_a is null or exists (select 1 from public.avisos_duet a where a.id = en_respuesta_a and a.user_id = (select auth.uid()))));

-- Permisos justos: ADA marca lo que contó y deja pedidos; no crea avisos ni cambia lo que ya mandó.
revoke all on public.ada_dueno, public.avisos_duet, public.para_duet from anon, authenticated;
grant select, insert on public.ada_dueno to authenticated;
grant select on public.avisos_duet to authenticated;
grant update (anunciado, visto) on public.avisos_duet to authenticated;
grant select, insert on public.para_duet to authenticated;
revoke all on function public.aviso_cambio() from public, anon, authenticated;
