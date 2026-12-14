# EscudoWeb 🛡️

Aplicación Android nativa (Kotlin + Jetpack Compose) que **bloquea anuncios y
rastreadores en todo el dispositivo** mediante una VPN local de solo-DNS.
Inspirada en el funcionamiento de las extensiones de bloqueo para navegador
(EasyList / AdGuard DNS), sin depender de ellas ni copiar su código.

## Cómo funciona

1. Al activar el **escudo**, EscudoWeb levanta una `VpnService` con una única
   ruta hacia una IP ficticia (`10.0.0.3`) usada como servidor DNS del sistema.
2. Cada consulta DNS del teléfono llega a la app: si el dominio está en la
   lista se responde `0.0.0.0` (bloqueado); si no, se reenvía a `1.1.1.1` o
   `8.8.8.8`.
3. **El resto del tráfico no pasa por la VPN**: no hay captura, no hay
   servidores externos y no se pierde velocidad. Nada de tu navegación sale
   del teléfono.

## Características

- **Interruptor ON/OFF** animado con halo, activación con un toque.
- **Prueba gratis de 1 hora** con contador regresivo visible en las tres
  pestañas; a los 5 minutos finales avisa por notificación y ofrece las
  licencias **mensual** y **anual** por Telegram. El dispositivo queda
  registrado (servidor + archivos), así que **no se puede repetir** la
  prueba borrando datos o reinstalando.
- **Actualización obligatoria**: `version.json` puede forzar una
  actualización con un diálogo que no se puede cerrar.
- **Notificación persistente** con el contador de bloqueados en vivo y
  botón de apagado, tipo antivirus de escritorio.
- **Arranque automático**: si el escudo estaba encendido, vuelve a
  levantarse solo después de reiniciar el teléfono.
- **Informe semanal**: cada 7 días notifica cuántos anuncios se
  bloquearon (solo si hubo bloqueos).
- **Bloqueo agresivo**: 9 fuentes de listas (AdAway, StevenBlack, AdGuard,
  EasyList, EasyPrivacy, Peter Lowe, someonewhocares, URLhaus y Phishing
  Database) + heurística propia que reconoce banners, pop-ups, píxeles,
  telemetría, **anuncios patrocinados y enlaces de afiliado**, con
  emparejamiento por sufijo (bloquea `sub.ads.ejemplo.com` si la lista
  trae `ejemplo.com`). Las reglas con ruta (p. ej. `||youtube.com/pagead/`)
  nunca rompen el dominio entero, y una lista de dominios esenciales
  (YouTube, Google, X, GitHub…) jamás se bloquea al completo. Los
  servicios de streaming de pago (HBO/Max, Netflix, Disney+, Spotify…)
  están protegidos al 100%: sus APIs, DRM e inicio de sesión nunca se
  bloquean, así la app nunca dice "sin conexión".
- **Se actualiza solo al encender el escudo**: las listas se refrescan
  automáticamente cada vez que activas la protección.
- **Funciona en cualquier dispositivo**: celular, tablet y Android TV /
  TV box (aparece en el menú de TV, se maneja con el mando y la
  interfaz se compacta sola al centro de la pantalla con letra ampliada).
- **Notificación persistente** con el contador de bloqueados en vivo y
  botón de apagado, tipo antivirus de escritorio.
- **Arranque automático**: si el escudo estaba encendido, vuelve a
  levantarse solo después de reiniciar el teléfono.
- **Informe semanal**: cada 7 días notifica cuántos anuncios se
  bloquearon (solo si hubo bloqueos).
- **Todo en uno**: al encender el escudo se activan anti-anuncios,
  anti-phishing/malware en DNS y anti-rastreo.
- **Desinstalar en un toque** las apps detectadas, y **vigilancia en
  tiempo real** que avisa cuando se instala una app con permisos inusuales.
- **Intro con video** al abrir la app (toca para saltar).

### Seguridad y licencias (anti-copia)

- **Firma propia**: cada APK va firmada con la keystore del autor; una
  APK re-firmada por otra persona queda marcada como "no oficial".
- **Ofuscado (R8/ProGuard)**: el código va comprimido y ofuscado en la
  release, para dificultar el parcheo del bloqueo de licencias.
- **Re-validación en cada arranque**: si un código es revocado en el
  servidor, el teléfono pierde el premium al abrir la app.
- **Máx. 2 dispositivos por código**, códigos aleatorios y revocables.
- **Pestaña "Analizar ahora"** con escáner animado: revisa permisos
  inusuales en tus apps, archivos basura, duplicados y auditoría de permisos.
- **Listas de bloqueo**: AdAway + StevenBlack hosts + AdGuard DNS filter +
  Phishing.Database (phishing activo) cada 24 h, con lista integrada de
  respaldo offline (incluye dominios de anuncios de YouTube/Google).
- **Estadísticas**: total de bloqueos, dominios en lista, antigüedad de las
  listas y registro de dominios bloqueados recientemente.
- **Lista blanca**: permite dominios concretos que no deben bloquearse.
- **Aviso de DNS privado**: detecta si tienes un hostname DNS privado activo
  (AdGuard DNS, NextDNS…) que anularía el filtro.
- **Auto-actualización de la app** (mismo modelo que Radio Nebulosa):
  Ajustes → *Buscar actualizaciones* lee `version.json`, descarga el APK con
  progreso, verifica SHA-256 y lo instala vía `FileProvider`.

## Limitaciones honestas

- En **navegadores web** bloquea muy bien (los anuncios vienen de dominios
  publicitarios independientes).
- En la **app de YouTube** el bloqueo es **parcial**: los anuncios del video
  se sirven desde los mismos dominios que el contenido, así que no se pueden
  cortar por DNS sin romper el reproductor. Los anuncios de display/banners
  de Google sí se cortan.
- Apps con *DoH propio* (Firefox, Chrome con DNS seguro forzado) o con
  DNS fijo pueden saltarse el filtro; por eso la app avisa si detecta
  DNS privado.

## Compilar el APK

```bash
# Requisitos: JDK 17+, Android SDK (platform 36, build-tools 36.0.0)
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
./gradlew assembleDebug     # APK de depuración (pruebas)
./gradlew assembleRelease   # APK de release: ofuscada + firmada
```

La release se firma sola con `keystore.properties` + `app/escudoweb.keystore`
(archivos locales, **no se suben a Git**). El APK queda en
`app/build/outputs/apk/release/app-release.apk`.

> ⚠️ **Guarda la keystore y `keystore.properties` en un respaldo seguro
> fuera de Git.** Si se pierden, no podrás publicar actualizaciones con la
> misma firma (Android no permitirá actualizar la app instalada).

## Publicar una actualización

1. Sube `versionCode` / `versionName` en `app/build.gradle.kts`.
2. Compila el release (`./gradlew assembleRelease`).
3. Súbelo a un **Release** de GitHub.
4. Edita [`version.json`](version.json) en la rama `main` con la versión,
   la URL del APK y el SHA-256 (`sha256sum mi.apk`).

## Permisos

| Permiso | Uso |
| --- | --- |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Descarga de listas y auto-actualización |
| `POST_NOTIFICATIONS` | Reservado para avisos de actualización |
| `REQUEST_INSTALL_PACKAGES` | Instalar el APK de actualización |
| `BIND_VPN_SERVICE` (servicio) | Filtro DNS local (sin tráfico remoto) |

## Estructura

```
app/src/main/java/com/andymatt1/escudoweb/
├── data/          # StatsStore (estadísticas/lista blanca) + BlocklistManager
├── vpn/           # DnsVpnService, notificación del escudo y arranque automático
├── analysis/      # Analyzer + ThreatMonitor (vigilancia en tiempo real)
├── report/        # Informe semanal de protección
├── license/       # Licencias Supabase + prueba gratis + registro anti-duplicado
├── updater/       # version.json, descarga e instalación, receiver
├── ui/theme/      # Paleta oscura esmeralda/cian
├── ui/home/       # Escudo: botón, contadores, protecciones, recientes
├── ui/analysis/   # Analizar: escáner cyber animado y resultados
├── ui/common/     # ActivationCard (prueba / Telegram / código)
├── ui/settings/   # Listas, permitidos, pagos, actualizaciones, acerca de
├── MainViewModel.kt
├── SplashActivity.kt   # Intro con video
└── MainActivity.kt
```

## Licencia y marca

EscudoWeb es un proyecto independiente. No está afiliado a Adblock, Inc. ni
usa su código, nombre o recursos. Usa listas de filtros públicas bajo sus
propios términos (AdAway, StevenBlack, AdGuard).
