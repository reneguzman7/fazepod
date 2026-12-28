# FazePod para AirPods Pro 2 en Pixel

## Datos y responsabilidades
app crea un contenedor por Application. La inyección manual por constructor permite compartir un único AirPodsTransport entre Compose y TileService sin introducir generación de código. Las features reciben estado y acciones. El servicio será dueño de los trabajos de radio, nunca la Activity. Fase 0 conecta solo FakeAirPodsTransport, con estado en memoria.

core:model define valores inmutables. core:protocol depende solo de model y la JVM. core:bluetooth implementará dos entradas independientes que se serializan en una sesión por dispositivo.

- BLE → ScanFilter por fabricante Apple y tipo → getManufacturerSpecificData (sin ID) → BleProximityParser → observación aproximada. Validar longitud y modelo antes de leer campos. Distinguir Lightning y USB-C con trazas. RPA cambia y el modelo no identifica al propietario. Aislar candidatos por ventana temporal y descartar ambigüedad. No asociar por RSSI solo. Escanear en ventanas cortas visibles, detener al perder permiso, al salir o al obtener AAP.
- Clásico → dispositivo seleccionado y emparejado → socket → handshake y suscripción → AapFrameCodec → evento confirmado. Representar datos ausentes como null. Priorizar datos exactos de la sesión activa, caducarlos al desconectar. Para gestos futuros añadir comandos tipados al codec tras validar capturas.
- Eventos → AirPodsStateReducer → StateFlow → Dashboard con ciclo de vida y Tile durante onStartListening hasta onStopListening. Acciones → transporte → escritura serializada → confirmación o timeout. El fake simula confirmación inmediata. core:media observará transiciones de oído confirmadas y solo reanudará si inició la pausa y sigue activa la misma ruta.
- Diagnóstico recibirá copias acotadas de bytes y cambios del socket por SharedFlow sin bloquear la lectura. Hex local con dirección y tiempo monotónico, exportación explícita redactada. Logcat solo metadatos con FazePod.BLE, FazePod.AAP y FazePod.Service.

## Puerta de viabilidad en Android 16 y 17
El PSM clásico candidato es 0x1001. BluetoothDevice.createL2capChannel(int) público es LE CoC. RFCOMM tampoco abre ese PSM. Probar en cada build si existe una API accesible para BR/EDR con PSM explícito. Verificar en el Pixel con CONNECT, dispositivo bonded, connect en IO y captura HCI que confirme PSM y transporte. Los métodos internos como createL2capSocket pueden estar bloqueados por restricciones non-SDK aunque el stack acepte el canal. Aislar la apertura tras un adaptador, registrar versión y causa, dejar solo BLE si falla. No prometer acceso sin root por fecha de parche.

## Ciclo de vida previsto
Pedir SCAN y CONNECT en contexto y POST_NOTIFICATIONS por separado. Arrancar desde UI visible con permisos de foreground service y tipo connectedDevice al establecer conexión, publicar notificación inmediata y retirar al desconectar. Respetar restricciones de arranque en segundo plano. Doze puede retrasar reintentos.
Registrar receptor ACL acotado al dispositivo y sesión. CONNECTED despierta un único intento. DISCONNECTED cancela y cierra. Si cae el socket con ACL activo, reintentar con jitter desde 1 s hasta 60 s, reiniciar tras suscripción. Detener por permiso revocado, Bluetooth apagado o incompatibilidad. Cerrar socket desde cancelación para desbloquear read y connect, liberar receptor en finally. Sin polling permanente.

## Estado implementado tras el MVP
El plan anterior conserva las decisiones de Fase 0. El propietario real es PodsController en el proceso de Application. Cada cambio de dispositivo o simulación cancela la sesión con collectLatest. El servicio mantiene la prioridad de proceso durante la conexión confirmada. No hay reinicio tras muerte de proceso hasta abrir la app. El receptor dinámico ACL se libera al cancelar la sesión.

Los informes BLE se agrupan por dirección solo dentro de una ventana de seis segundos a partir de −68 dBm. Se acepta un único candidato, marcado sin confirmar. El modelo no se usa para enviar comandos. El destino de los comandos siempre es la dirección clásica elegida. El primer evento AAP válido habilita controles, que reflejan informes del dispositivo sin actualización optimista. El timeout inicial es de ocho segundos tras conectar. No se correlacionan ACK por comando.

Los diagnósticos guardan 180 entradas en memoria. Copiar incluye datos crudos bajo acción explícita, sin anonimización automática. El sistema de reproducción usa AudioManager y exige una salida A2DP disponible con la dirección elegida. Sin acceso a sesiones multimedia no se puede probar la intención de cada pausa ni verificar la ruta activa de cada reproductor.

## Ventana emergente
La detección de tapa necesita escuchar también cuando no hay sesión clásica. LidScanRegistration solicita un escaneo de bajo consumo por PendingIntent explícito. Android rellena los ScanResult en un receptor privado. Los filtros usan los dos prefijos de BleProximitySpec y el fabricante Apple. No se añade otro servicio permanente ni se lanza una Activity desde el fondo. Las ventanas de diagnóstico de ClassicL2capTransport conservan su función original.

La escucha requiere permisos de radio, dispositivo elegido, modo real y avisos activados. Al salir de la app se cancela salvo si se activó Mostrar sobre otras apps y Android concedió SYSTEM_ALERT_WINDOW. La entrega puede retrasarse por ahorro de energía. Tras reiniciar el teléfono, forzar la detención o perder el registro BLE, volver a abrir FazePod.

Solo se aceptan muestras recientes (5 s) y cercanas (desde −65 dBm). LidGate conserva las direcciones efímeras durante una ventana de 2,5 s. No vincula la RPA a la dirección clásica. Ignora tapa desconocida, evita reabrir con anuncios repetidos y se rearma al cerrar o tras 30 s sin anuncios abiertos. PopupCoordinator espera 500 ms para descartar candidatos ambiguos. Un único estuche ajeno compatible aún puede activar el aviso. El popup nunca envía órdenes por Bluetooth.

La vista de Compose se aloja en la Activity o en una ventana TYPE_APPLICATION_OVERLAY acotada a la tarjeta, sin foco ni bloqueo de toques exteriores. Se descarta al apagar la pantalla y no se abre con el teléfono bloqueado. Los valores aproximados llevan ≈. La conexión AAP confirmada tiene prioridad por componente. La vista previa usa una muestra independiente del transporte simulado, sin cambiar la sesión.

## Estabilización para Google Play
Sustituye lo anterior donde difiera. `ClassicL2capTransport` depende de `Radio`. El adaptador apagado es la fase BLUETOOTH_OFF y la sesión se reanuda sola con STATE_ON. Solo cuentan los avisos ACL del dispositivo elegido por transporte clásico. Un CONNECTED repetido despierta un reintento pendiente y nunca reinicia una sesión sana. `LinkFailure` distingue SOCKET_CLOSED, CONNECT_TIMEOUT, HANDSHAKE_TIMEOUT y UNSUPPORTED_API.

`CompanionDeviceManager` asocia el dispositivo elegido con consentimiento del usuario y `PodsCompanionService` recibe la presencia. API 36 usa ObservingDevicePresenceRequest y onDevicePresenceEvent. API 34 y 35 usan onDeviceAppeared y onDeviceDisappeared. El servicio en primer plano se detiene a sí mismo al terminar la sesión, para no competir con startForeground.

El 27 de diciembre de 2026 un Pixel 11 Pro devolvió UNSUPPORTED_API con las cinco firmas de BluetoothSocket. Android las oculta a la reflexión. Se revisa la decisión inicial de no usar exenciones. `ClassicSocket.kt` pide con HiddenApiBypass una exención limitada a `Landroid/bluetooth/` dentro del proceso y registra qué entrada funcionó. LibrePods, CAPod y pods-battery siguen el mismo enfoque. TODO(verify-hci-snoop) confirmar la conexión en el Pixel. Es una API no pública. Puede cambiar con cada versión y pesar en la revisión de Google Play.

`PodsController` selecciona solo los AirPods vinculados, por el UUID de AAP o el nombre. Con varios toma el que está en uso. Nunca sustituye una elección que sigue vinculada.

Los reintentos exigen app visible o presencia. Los comandos esperan dos segundos a su informe. Sin él se restaura el valor informado y aparece un aviso.

## Primera prueba en un Pixel 11 Pro
El 27 de diciembre de 2026 la versión 0.2 conectó por L2CAP clásico, con batería exacta, cambio de modo, pausa y reanudación. La 0.3 corrige lo observado y está pendiente de repetir la prueba.

- Apagado necesita antes el ajuste 0x34. FazePod lo envía solo al elegir ese modo.
- Los auriculares no confirman todos los ajustes. El silencio tras pedir detección de conversación se da por aceptado hasta un informe contrario o el fin de la sesión. Un modo de ruido sí exige informe, con dos intentos de dos segundos.
- Mover un auricular provoca modos pasajeros. Un cambio no pedido se muestra tras 1,5 s y `ModeKeeper` vuelve a pedir una sola vez el modo previo al recolocarlo.
- Sin auriculares puestos se avisa y no se envía nada.
- El estuche rota su dirección al abrirse. `LidGate` trata dos direcciones con la misma batería como un solo estuche.
- CAPod y LibrePods documentan el ajuste 0x34, la falta de eco y los modos pasajeros. La estabilización de los modos sigue la lógica de CAPod. [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md) lo acredita.

## Consumo de batería
Ninguna parte consulta en bucle ni retiene el teléfono despierto. AAP envía sus informes por sí solo y Android vigila la presencia. El coste restante es el escaneo BLE.

- En segundo plano `LidScan.OPEN_ONLY` escanea a bajo consumo. Los filtros piden al chip Bluetooth solo un estuche abierto con un auricular dentro. Los auriculares puestos, que anuncian sin parar, ya no despiertan la app.
- Con los auriculares conectados y la app oculta no se escanea. La ventana se abre al conectar.
- `LidScan.FAST` y las estimaciones de batería por BLE solo funcionan con la app a la vista.
- Los reintentos ocultos se espacian hasta diez minutos. Una conexión nueva o abrir la app los adelanta.
- El registro de escaneo sobrevive al proceso, así que siempre se detiene antes de cambiar de modo.

Sin medir. Comparar el uso de batería de FazePod en Ajustes tras un día normal, con y sin Mostrar sobre otras apps.

## Varios modelos y teléfonos
Sustituye lo anterior donde difiera. `minSdk` es 31. `docs/contracts.md` resume los módulos y `docs/protocol-spec.md` los identificadores.

- **Modelo.** `AppleAudioModel` describe capacidades. La identidad que envían los auriculares por AAP manda sobre lo guardado y esto sobre un anuncio cercano. UNKNOWN nunca sustituye a un modelo conocido. Un solo prefijo de escaneo cubre todos los modelos.
- **Control.** `TransportCapabilities` se decide por dispositivo y versión de Android. API_BLOCKED significa que no se pudo crear el socket. STACK_REJECTED exige cinco fallos seguidos con los auriculares accesibles y sin ninguna sesión previa. En BleOnly no hay reintentos. Abrir la app o elegir de nuevo el par permite un intento cada 15 minutos.
- **Confirmación.** El informe de identidad llega sin pedirlo y no confirma la sesión. Hace falta batería, oído o modo.
- **Pares.** `DeviceStore` guarda los perfiles. Seguir el par en uso está apagado por defecto y no cambia la elección guardada.
- **Widgets.** `PodsApplication` llama a `PodsWidgets.update` con cada cambio. No hay actualización periódica. Glance añade WorkManager, que declara WAKE_LOCK, ACCESS_NETWORK_STATE y RECEIVE_BOOT_COMPLETED. El código propio no los usa.
- **Registro.** Los paquetes desconocidos se enmascaran al grabarlos, así que nombres y series no entran ni en la copia completa.

## Versión 0.6
- **Debug y release.** La simulación solo existe en `src/debug`. `createSimulator()`, `DebugTools` y `DebugFooter` tienen la misma firma en `src/release`, sin efecto. CI busca `FakeAirPodsTransport` y los textos `debug_` en el mapa de R8, el AAB y el APK, y falla si aparecen.
- **`core:tools`.** `EarbudFinder` y `BatteryAlerts` dependen de `core:model` y siguen `pods.session`, nunca el simulador. El tono sale solo por la dirección elegida, exige confirmación si el auricular está puesto o no se sabe, y se detiene al salir de la pantalla. Mientras suena, `PodsController.searching` deja quieta la pausa automática.
- **Alertas.** Solo lecturas exactas. Un aviso por batería hasta cargar diez puntos por encima del umbral o empezar otra sesión al menos diez minutos después.
- **Detener.** La acción de la notificación llama a `PodsController.disconnect()`. La sesión vuelve al abrir la app o con la presencia de los auriculares.
- **Tema.** `PodsColors` se lee dentro de composición. `PaletteTest` comprueba el contraste de las tres paletas. Oscuro es el predeterminado.
- **Zonas seguras.** La actividad es edge-to-edge y entrega las zonas ya aplicadas. Solo las pantallas con campos de texto tratan el teclado.

## Versión 0.7
Sustituye lo anterior donde difiera. Las firmas están en [contracts.md](contracts.md).

- **Gratuita y libre.** Desaparecen `core:billing`, los planes y el permiso de internet. Todas las funciones dependen solo de su ajuste. CI falla si `INTERNET` o la facturación vuelven al manifiesto final.
- **Sesión congelada.** En la prueba de la 0.6 la sesión seguía en CONNECTED tras unos 20 minutos, sin tráfico ni respuesta. Las llamadas al socket tienen ahora un límite de tiempo y corren en hilos propios de cada enlace, para que uno bloqueado no detenga el siguiente. Un envío fallido o una orden sin respuesta puede cerrar la sesión y abrir otra. `GuardedLink` es la única excepción a que toda corrutina sea hija de su intento. Límites: 1,5 s para enviar y 1 s para cerrar. El primer reintento forzado llega a los 300 ms, como mucho una vez por minuto. Después rige la espera normal. Falta confirmarlo en el Pixel.
- **Recuperar y reconectar.** `recover()` es automático y comprueba una sesión callada cuando la persona vuelve. `reconnect()` lo pide la persona. `needsReconnect` muestra el botón cuando el audio sale por los auriculares pero no hay control. Solo comprueba si pasaron 30 s sin recibir nada y como mucho cada 10 s. No hay consultas periódicas.
- **Notificación.** Sobrevive hasta 15 s a una reconexión, porque Android puede negar un arranque nuevo con la app oculta.
- **Estuche recordado.** `caseRemembered` marca el último valor conocido cuando AAP deja de informar del estuche.
- **Licencias en la app.** `LICENSE` y `THIRD_PARTY_NOTICES.md` se copian tal cual en `feature/settings/src/main/res/raw`. CI compara ambas copias. `LicensesScreen` los lee fuera del hilo principal y los dibuja por párrafos.
