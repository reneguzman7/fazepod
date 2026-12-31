<p align="center">
  <img src="docs/assets/logo.svg" width="88" alt="" />
</p>
<h1 align="center">FazePod</h1>
<p align="center">Batería, control de ruido y pausa automática para tus AirPods en Android.</p>
<p align="center">
  <a href="LICENSE"><img src="docs/assets/badges/license.svg" alt="GPL-3.0" /></a>
  <a href="https://github.com/reneguzman7/fazepod/releases/latest"><img src="docs/assets/badges/release.svg" alt="Última versión" /></a>
  <img src="docs/assets/badges/size.svg" alt="APK ~3.3 MB" />
  <a href="docs/PRIVACY_POLICY.md"><img src="docs/assets/badges/privacy.svg" alt="Sin permiso INTERNET" /></a>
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

Todas las funciones están disponibles para todos.

## Compatibilidad

Solo se ha probado en un **Google Pixel 11 Pro con AirPods Pro 2**. La 0.7 se ha validado ahí. Incluye una corrección para la sesión que en la 0.6 se quedaba congelada a los 20 minutos, más o menos.

Con otros modelos de AirPods y teléfonos con Android 12 o posterior se espera que funcione, pero nadie lo ha probado. Si pruebas otra combinación, [cuéntanoslo](../../issues/new?template=device_compatibility.yml), también si todo funciona. El control completo usa una interfaz no pública de Android. Si el teléfono no la permite, FazePod solo estima la batería y lo indica con ≈. No es compatible con Beats y no necesita root.

## Preguntas frecuentes

**¿Puedo hacer sonar el estuche de los AirPods Pro 2?**

FazePod puede hacer sonar los auriculares, pero no el altavoz del estuche. Esa función usa el protocolo propietario y cifrado de la red Buscar de Apple (Find My), vinculado a iCloud.

## Privacidad

FazePod no pide el permiso de internet, así que Android no le permite abrir conexiones de red. Lo que lee de los auriculares se procesa en el teléfono. Más detalles en la [política de privacidad](docs/PRIVACY_POLICY.md#español).

## Informar de un problema

Abre **Ajustes → Avanzado → Diagnóstico → Exportar diagnóstico seguro** justo después del fallo, revisa el texto y pégalo en un [informe de error](../../issues/new?template=bug_report.yml), en inglés o español. No publiques nunca el registro completo, porque contiene datos privados.

## Licencia y créditos

GNU GPL versión 3 (`GPL-3.0-only`), sin ninguna garantía. Consulta [LICENSE](LICENSE). Algunas partes siguen el código de LibrePods, CAPod y pods-battery, como detalla [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

FazePod es un proyecto independiente. No está afiliado a Apple Inc. ni a Google LLC, ni cuenta con su patrocinio o respaldo. AirPods es una marca de Apple Inc., registrada en EE. UU. y en otros países y regiones.
