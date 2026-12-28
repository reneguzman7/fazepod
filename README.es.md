# FazePod

Batería, modos de ruido y pausa automática para AirPods en Android. Es software libre, sin anuncios, compras ni cuentas.

[English](README.md), con la documentación completa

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

## Privacidad

FazePod no pide el permiso de internet, así que Android no le permite abrir conexiones de red. Lo que lee de los auriculares se procesa en el teléfono. Más detalles en la [política de privacidad](docs/PRIVACY_POLICY.md#español).

## Instalar

Todavía no hay una versión pública. Los APK firmados estarán en [Releases](../../releases) y está prevista la publicación en Google Play.

## Informar de un problema

Abre **Ajustes → Avanzado → Diagnóstico → Exportar diagnóstico seguro** justo después del fallo, revisa el texto y pégalo en un [informe de error](../../issues/new?template=bug_report.yml), en inglés o español. No publiques nunca el registro completo, porque contiene datos privados.

## Licencia y créditos

GNU GPL versión 3 (`GPL-3.0-only`), sin ninguna garantía. Consulta [LICENSE](LICENSE). Algunas partes siguen el código de LibrePods, CAPod y pods-battery, como detalla [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

FazePod es un proyecto independiente. No está afiliado a Apple Inc. ni a Google LLC, ni cuenta con su patrocinio o respaldo. AirPods es una marca de Apple Inc., registrada en EE. UU. y en otros países y regiones.
