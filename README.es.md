<p align="center">
  <img src="docs/assets/logo.svg" width="88" alt="" />
</p>
<h1 align="center">FazePod</h1>
<p align="center">Batería, control de ruido y pausa automática para tus AirPods en Android.</p>
<p align="center">
  <a href="LICENSE"><img src="docs/assets/badges/license.svg" alt="GPL-3.0" /></a>
  <a href="https://github.com/reneguzman7/fazepod/releases"><img src="docs/assets/badges/release.svg" alt="v0.7.0" /></a>
  <img src="docs/assets/badges/size.svg" alt="APK ~3.3 MB" />
  <a href="docs/PRIVACY_POLICY.md#español"><img src="docs/assets/badges/privacy.svg" alt="Sin permiso INTERNET" /></a>
</p>
<p align="center"><a href="README.md">English</a></p>

<p align="center">
  <img src="docs/assets/screenshots/dashboard.png" width="205" align="middle" alt="Pantalla principal con los controles de ruido" />
  <img src="docs/assets/screenshots/popup.png" width="205" align="middle" alt="Ventana de batería de los auriculares y el estuche" />
  <img src="docs/assets/screenshots/widget.png" width="205" align="middle" alt="Widgets de batería y control de ruido" />
</p>

## Instalación

Necesitas Android 12 o posterior. FazePod es software libre, sin anuncios, compras ni cuentas.

1. En [GitHub Releases](https://github.com/reneguzman7/fazepod/releases), abre la última versión y descarga el archivo que termina en `-release.apk`. El archivo `.sha256` sirve para verificar la descarga.
2. Abre el APK y pulsa **Instalar**. Si Android lo solicita, permite la instalación desde esa fuente.
3. Empareja tus AirPods en los ajustes de Bluetooth de Android y abre FazePod.

**Actualizaciones automáticas con Obtainium** — Pulsa **Añadir aplicación**, pega `https://github.com/reneguzman7/fazepod` y confirma. Activa las comprobaciones en segundo plano y la instalación automática de actualizaciones. Android puede pedirte que confirmes la instalación.

Está prevista una versión para Google Play. Si usa otra clave de firma, tendrás que desinstalar una versión antes de instalar la otra.

## Qué hace

- Batería de cada auricular y del estuche, en la app, una notificación y dos widgets.
- Cancelación de ruido, transparencia, adaptativo y desactivado, según el modelo. También desde Ajustes rápidos.
- Detección de conversación.
- Pausa al quitarte un auricular y, si quieres, reanudación al ponértelo.
- Ventana con la batería al abrir el estuche o al conectar.
- Alertas de batería baja y un tono para encontrar un auricular cercano.
- Inglés, español, alemán, portugués de Brasil, chino simplificado, francés e italiano. Temas claro, oscuro y negro puro.

Todas las funciones están disponibles para todos.

## Compatibilidad

La versión 0.7 se validó en un **Google Pixel 11 Pro con AirPods Pro 2**.

«Previsto» indica que FazePod reconoce el modelo, pero aún no lo hemos probado físicamente. Si usas otra combinación, [cuéntanos cómo te fue](https://github.com/reneguzman7/fazepod/issues/new?template=device_compatibility.yml).

| AirPods | Batería | Modos de ruido | Detección de conversación | Estado |
|---|---|---|---|---|
| Pro 2 | Sí | Desactivado, cancelación, transparencia, adaptativo | Sí | Probado |
| Pro 3, AirPods 4 (ANC), AirPods 5, Max 2 | Sí | Desactivado, cancelación, transparencia, adaptativo | Sí | Previsto |
| Pro 1, Max (1.ª generación) | Sí | Desactivado, cancelación, transparencia | No | Previsto |
| AirPods 1, 2, 3 y 4 (sin ANC) | Sí | Ninguno | No | Previsto |
| Beats | No | No | No | No compatible |

El control completo depende de una interfaz Bluetooth no pública de Android. Cuando está disponible, FazePod puede leer la batería exacta, cambiar el modo de ruido y pausar la reproducción automáticamente. Una actualización de Android puede afectar al acceso.

En los demás casos, FazePod estima la batería a partir de señales Bluetooth cercanas. Las estimaciones llevan el símbolo ≈ y pueden corresponder a otro par. No hace falta acceso root.

## Preguntas frecuentes

**¿Puedo hacer sonar el estuche de los AirPods Pro 2?**

FazePod puede hacer sonar los auriculares, pero no el altavoz del estuche. Esa función usa el protocolo propietario y cifrado de la red Buscar de Apple (Find My), vinculado a iCloud.

## Privacidad

**Sin rastreo.** FazePod procesa los datos de los auriculares en tu teléfono. No usa analítica, telemetría ni SDK de rastreo de terceros. No hay cuentas ni anuncios. La app no declara el permiso `INTERNET`, así que Android le impide abrir conexiones a internet.

**Permisos.** FazePod solo te pide el acceso necesario para las funciones que usas. La reconexión y la ventana sobre otras apps son opcionales. No pide acceso a la ubicación, internet, almacenamiento compartido, contactos ni servicios de accesibilidad.

El APK de distribución declara los siguientes permisos. AndroidX añade los cuatro últimos automáticamente. La mayoría no requieren confirmación.

| Permiso | Para qué sirve |
|---|---|
| `BLUETOOTH_SCAN` | Detectar señales de batería y la apertura del estuche. El escaneo usa `neverForLocation`. |
| `BLUETOOTH_CONNECT` | Mostrar dispositivos emparejados e intercambiar lecturas y órdenes con el par elegido. |
| `POST_NOTIFICATIONS` | Mostrar el nivel de batería y avisos de batería baja. |
| `FOREGROUND_SERVICE` | Mantener la sesión Bluetooth al salir de la app. |
| `FOREGROUND_SERVICE_CONNECTED_DEVICE` | Ejecutar ese servicio para un dispositivo Bluetooth conectado. |
| `REQUEST_OBSERVE_COMPANION_DEVICE_PRESENCE` | Recibir avisos de Android sobre la presencia de los auriculares asociados. |
| `REQUEST_COMPANION_RUN_IN_BACKGROUND` | Gestionar la reconexión en segundo plano. |
| `REQUEST_COMPANION_START_FOREGROUND_SERVICES_FROM_BACKGROUND` | Reiniciar el servicio Bluetooth cuando vuelve el par asociado. |
| `SYSTEM_ALERT_WINDOW` | Mostrar la ventana opcional de batería sobre otras apps. |
| `WAKE_LOCK` | WorkManager puede mantener activa la CPU durante una tarea. |
| `ACCESS_NETWORK_STATE` | WorkManager puede consultar la conectividad para programar tareas. No da acceso a internet. |
| `RECEIVE_BOOT_COMPLETED` | WorkManager puede reprogramar tareas pendientes tras un reinicio. |
| `dev.fazepod.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | AndroidX limita los mensajes internos a apps firmadas con la misma clave. |

Tú decides si compartes diagnósticos o abres enlaces en el navegador. Consulta la [política de privacidad](docs/PRIVACY_POLICY.md#español).

## Compilación

Necesitas JDK 21 y el SDK de Android con la plataforma 36 y las herramientas de compilación 35.0.0.

```sh
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest :core:model:test :core:protocol:test
./gradlew lintDebug
```

La versión de depuración incluye un simulador en **Ajustes → Avanzado → Diagnóstico** para trabajar en la interfaz sin auriculares. GitHub Actions ejecuta estas comprobaciones en los cambios de código.

## Estructura del proyecto

| Ruta | Contenido |
|---|---|
| `app` | Actividad, navegación e integración |
| `core/model`, `core/protocol` | Estado y formatos de mensajes en Kotlin puro, sin Android |
| `core/bluetooth` | Sesión, escaneo, notificación e informe seguro |
| `core/media`, `core/tools`, `core/design` | Reproducción, búsqueda de auriculares, alertas y tema |
| `feature/*` | Un módulo por pantalla o componente del sistema |

Consulta los documentos de [arquitectura](docs/architecture.md) y [protocolo](docs/protocol-spec.md).

## Informar de un problema

1. Abre **Ajustes → Avanzado → Diagnóstico → Exportar diagnóstico seguro** justo después del fallo.
2. Revisa el texto. Oculta direcciones Bluetooth, nombres de dispositivos conocidos y el contenido de mensajes desconocidos.
3. Abre un [informe de error](https://github.com/reneguzman7/fazepod/issues/new?template=bug_report.yml) y pega el texto.

Nunca publiques el registro completo. Contiene datos privados.

## Cómo contribuir

Consulta [CONTRIBUTING.md](.github/CONTRIBUTING.md). Aceptamos traducciones a nuevos idiomas mediante pull requests.

## Créditos

FazePod se basa en el trabajo de [LibrePods](https://github.com/librepods-org/librepods), [CAPod](https://github.com/d4rken-org/capod) y [pods-battery](https://github.com/paulheyes-wq/pods-battery) sobre la comunicación de los AirPods. Algunas partes siguen su código. [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) detalla cuáles y enumera las bibliotecas utilizadas. Ninguno de esos proyectos respalda FazePod.

## Apoyar el proyecto

Si usas FazePod con un teléfono o unos auriculares aún sin probar, un [informe de compatibilidad](https://github.com/reneguzman7/fazepod/issues/new?template=device_compatibility.yml) ayuda a otras personas a saber qué esperar.

Si FazePod te resulta útil, también puedes apoyar su desarrollo en [Ko-fi](https://ko-fi.com/reneguzman7).

## Licencia

Copyright (C) 2026 Los autores de FazePod

FazePod es software libre. Puedes redistribuirlo y modificarlo según la versión 3 de la Licencia Pública General de GNU (`GPL-3.0-only`). Se distribuye sin garantía. Consulta el texto completo en [LICENSE](LICENSE).

## Marcas comerciales

FazePod es un proyecto independiente. No está afiliado a Apple Inc. ni a Google LLC, y ninguna de las dos empresas lo patrocina o respalda. AirPods es una marca de Apple Inc., registrada en Estados Unidos y otros países y regiones.
