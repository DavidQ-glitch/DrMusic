# DrMusic

Reproductor de música local para Android (Kotlin + Jetpack Compose + Media3). Funciona 100 % sin conexión; solo usa internet para buscar e instalar sus propias actualizaciones desde GitHub Releases (`DavidQ-glitch/DrMusic`).

- **Android mínimo:** 8.0 (API 26). Compilado contra API 37.
- **Paquete:** `com.drmusic.player` (la versión de depuración usa `com.drmusic.player.debug` y se instala aparte).

---

## 1. Compilar

Requisitos: Android Studio (trae el JDK) y el SDK con la plataforma 37. Desde la carpeta del proyecto:

```powershell
.\gradlew.bat assembleDebug          # APK de prueba: app\build\outputs\apk\debug\app-debug.apk
.\gradlew.bat testDebugUnitTest      # tests unitarios
.\gradlew.bat assembleRelease        # APK firmada (requiere el paso 2)
```

## 2. Crear el keystore de firma (una sola vez)

La firma identifica la app. **Todas las versiones futuras deben firmarse con el mismo keystore**: si lo pierdes, los usuarios tendrán que desinstalar para poder actualizar, y la auto-actualización rechazará el APK porque la firma no coincide.

1. En la carpeta del proyecto ejecuta (te pedirá las contraseñas y tus datos):

   ```powershell
   & "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -genkeypair -v -keystore drmusic-release.jks -alias drmusic -keyalg RSA -keysize 4096 -validity 10000
   ```

2. Copia `keystore.properties.example` como `keystore.properties` y completa las contraseñas.
3. Guarda una copia de `drmusic-release.jks` y de las contraseñas fuera del PC (por ejemplo, en un gestor de contraseñas).

Los dos archivos están en `.gitignore` y nunca se suben al repositorio.

## 3. Instalar la APK en el teléfono

1. Copia `app\build\outputs\apk\release\app-release.apk` al teléfono, o descárgala desde la página de Releases.
2. Ábrela. Android pedirá permitir **Instalar apps desconocidas** para la app con que la abras (Archivos, Chrome…). Concédelo e instala.
3. Al abrir DrMusic, el asistente de bienvenida pide los permisos de audio y notificaciones.

## 4. Publicar una nueva versión (auto-actualización)

La app consulta `https://api.github.com/repos/DavidQ-glitch/DrMusic/releases/latest`, compara el tag con su versión instalada y ofrece instalar el `.apk` adjunto.

1. En `app/build.gradle.kts` sube **las dos** cosas:
   - `versionCode` (entero, +1 cada vez), por ejemplo `2`;
   - `versionName` (semver), por ejemplo `"1.1.0"`.
2. Compila: `.\gradlew.bat assembleRelease`.
3. En GitHub → **Releases → Draft a new release**:
   - **Tag:** `v1.1.0` (exactamente `v` + el `versionName`);
   - **Descripción:** las novedades. La app las muestra como changelog;
   - **Adjunta** `app-release.apk` (cualquier nombre que termine en `.apk`);
   - Publícala. No la marques como *pre-release*, porque la app las ignora.
4. Los teléfonos lo detectan al abrir la app (como mucho cada 12 h, si «Buscar al iniciar» está activado) o desde **Ajustes → Buscar actualizaciones ahora**.

Antes de instalar, la app verifica que el APK descargado sea `com.drmusic.player`, tenga un `versionCode` mayor y esté firmado con el **mismo certificado** que la app instalada.


## 5. Compilar y publicar desde GitHub (sin la PC)

Hay dos flujos en `.github/workflows/`:

- **Compilar APK** (`build-apk.yml`): en cada `push`, corre los tests y genera la APK de prueba (`.debug`). Se baja desde **Actions →** la ejecución **→ Artifacts → DrMusic-debug-apk** (es un `.zip` con la APK adentro). Funciona también desde el celular.
- **Publicar versión** (`release.yml`): al subir un tag `vX.Y.Z`, compila la APK **firmada**, la adjunta a una Release nueva y usa como descripción `release-notes/vX.Y.Z.md`. Esa Release es la que detecta la auto-actualización.

### Configurar la firma (una sola vez, desde la PC)

GitHub necesita tu keystore para firmar. Se guarda cifrado como secreto del repositorio; nunca queda en el código.

1. En PowerShell, en la carpeta donde está `drmusic-release.jks`:

   ```powershell
   [Convert]::ToBase64String([IO.File]::ReadAllBytes("drmusic-release.jks")) | Set-Clipboard
   ```

   Eso copia el keystore como texto al portapapeles.
2. En GitHub → el repositorio → **Settings → Secrets and variables → Actions → New repository secret**, crea estos cuatro (los valores son los de tu `keystore.properties`):

   | Nombre | Valor |
   |---|---|
   | `KEYSTORE_BASE64` | lo que copiaste en el paso 1 |
   | `STORE_PASSWORD` | `storePassword` |
   | `KEY_ALIAS` | `keyAlias` (normalmente `drmusic`) |
   | `KEY_PASSWORD` | `keyPassword` |

Si falta alguno, el flujo «Publicar versión» se detiene con un aviso y no publica nada.

### Publicar una versión

1. Sube `versionCode` y `versionName` en `app/build.gradle.kts` y escribe `release-notes/vX.Y.Z.md`.
2. Llévalo a `main` y crea el tag:

   ```powershell
   git checkout main
   git pull
   git tag v1.2.1
   git push origin v1.2.1
   ```

   También puedes crearlo desde GitHub → **Releases → Draft a new release → Choose a tag** escribiendo `v1.2.1`, pero en ese caso **no publiques la Release a mano**: guárdala como borrador o, mejor, usa el comando de arriba, porque el flujo crea la Release él mismo y fallaría si ya existe.
3. El flujo comprueba que el tag coincida con `versionName`; si no coincide, no publica.

## 6. Probar la calidad de sonido (v1.2.1)

Prueba con la APK de prueba (`.debug`, se instala al lado de la normal), conectada por Bluetooth al estéreo del auto:

1. **Canción que antes distorsionaba**, con «Nivelar volumen automáticamente» activado y «Priorizar calidad de sonido» activado: no debería distorsionar. Compara apagando «Priorizar calidad» (comportamiento anterior).
2. **Canción baja** (grabación vieja o en vivo): debe subir, aunque quizás menos que antes si tiene golpes fuertes.
3. **Ecualizador con graves altos** (preset con graves + «Refuerzo de graves» al máximo): no debería saturar. Va a sonar algo más bajo: compensa con el volumen del estéreo.
4. **Volumen extra** en +10 dB: en canciones ya fuertes casi no sube (es lo esperado con calidad priorizada).
5. **Crossfade** activado: el fundido entre canciones no debería distorsionar.

Si algo todavía distorsiona, anota la canción, los ajustes del ecualizador y si estaba en Bluetooth o con cable.

---

## Arquitectura

| Paquete | Contenido |
|---|---|
| `data/media` | Escaneo de MediaStore, `ContentObserver` (detecta MP3 nuevos o borrados), carátulas para Coil |
| `data/db` | Room v1: playlists, sus canciones, favoritos, estadísticas de reproducción (esquema en `app/schemas`) |
| `data/playlist` | Repositorio de playlists, listas inteligentes, importar y exportar `.m3u` |
| `data/prefs` | DataStore: ajustes, ecualizador, presets de usuario, cola para reanudar |
| `domain` | Modelos y lógica pura (orden, búsqueda, filtros) |
| `playback` | `MediaLibraryService` + ExoPlayer, crossfade con dos reproductores, temporizador, `PlayerConnection` para la UI |
| `audiofx` | Equalizer, BassBoost, Virtualizer y LoudnessEnhancer sobre el `audioSessionId`, presets |
| `visualizer` | Tap PCM (`TeeAudioProcessor`, sin permiso de micrófono), FFT en Kotlin, 4 estilos de dibujo |
| `update` | **Único código con red**: GitHub API, DownloadManager, verificación de firma, PackageInstaller |
| `ui/*` | Compose: onboarding, biblioteca, reproductor, cola, ecualizador, playlists, ajustes, pantalla bloqueada |

## Funciones

**Verificado con compilación y tests unitarios** (31 tests en verde; lint con 0 errores):

- Lógica de biblioteca: filtros por duración y carpeta, búsqueda sin tildes, orden y agrupación.
- Lógica de cola: mezclar dejando la canción actual primero, insertar a continuación, índices al mover o quitar, cuándo empieza el crossfade.
- Visualizador: la FFT ubica la frecuencia correcta, 64 barras en 0–255, silencio da cero, caída gradual.
- Presets del ecualizador adaptados a 5 y 10 bandas y al rango del dispositivo.
- DAO de playlists (agregar, mover, quitar, renombrar, borrar en cascada), favoritos y estadísticas.
- Importar y exportar `.m3u` (por ruta, nombre de archivo o etiqueta; también con BOM).
- Comparación de versiones del actualizador.
- El APK release compila y se reduce con R8 (unos 3 MB).

**Implementado pero SIN probar en un teléfono real** (no había dispositivo ni emulador en esta sesión):

- Escaneo real de MediaStore y aparición automática de un MP3 recién descargado.
- Reproducción, notificación y controles en la pantalla bloqueada, auriculares Bluetooth y pausa al desconectar.
- Android Auto: navegación por la biblioteca y búsqueda por voz.
- Crossfade, gapless desactivado (pausa de 1,5 s), temporizador, velocidad y tono, reanudar donde quedó.
- Visualizador con audio real, incluida la sincronía con lo que suena.
- Ecualizador y efectos: dependen de cada fabricante.
- Onboarding y permisos, temas, transición compartida mini-reproductor → «Reproduciendo».
- Reproductor sobre la pantalla bloqueada.
- Flujo completo de auto-actualización: requiere publicar al menos dos releases firmadas.

## Limitaciones conocidas

- **Reproductor sobre la pantalla bloqueada:** desde Android 10 el sistema solo deja abrirlo en segundo plano si el usuario concede «Mostrar sobre otras apps». La app lo pide al activar la opción. Los controles de la notificación en la pantalla bloqueada funcionan siempre, sin ese permiso.
- **Ecualizador:** el número de bandas, su rango y la disponibilidad de graves, envolvente y volumen extra los define cada teléfono. Lo que no está disponible aparece deshabilitado. Los efectos solo afectan el audio de DrMusic. `Virtualizer` está deprecado en API 37, pero sigue funcionando.
- **Visualizador:** el PCM se toma antes del búfer de salida, así que puede ir unos ~100–250 ms por delante del sonido.
- **Crossfade:** se aplica solo al pasar de canción automáticamente, no al saltar a mano. Con crossfade activo, gapless no aplica.
- **Compose BOM:** se usa `2026.09.00`, porque la `2026.11.01` exige la plataforma `android-37.1`. Para usarla, instala esa plataforma en el SDK Manager y cambia `composeBom` y `compileSdk`.
- **Versión de depuración:** usa otro paquete (`.debug`) y la firma de depuración, así que no puede auto-actualizarse desde releases firmadas. Es esperado.
