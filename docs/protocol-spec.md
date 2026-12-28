# Contrato de radio de los AirPods

Especificación derivada de [LibrePods 89356c0](https://github.com/librepods-org/librepods/tree/89356c0) (BluetoothConnectionManager, AirPodsService, AACPManager, Packets, docs/control_commands.md) y [CAPod 1c2bb94](https://github.com/d4rken-org/capod/tree/1c2bb94) (ApplePods, DualApplePods, SingleApplePods, PodModel, AapPodState, DefaultAapDeviceProfile). Crédito a sus autores, proyectos GPLv3. De ellos proceden los datos. El código se escribió después de leerlos y algunas partes siguen el suyo, como detalla [THIRD_PARTY_NOTICES.md](../THIRD_PARTY_NOTICES.md). FazePod se distribuye también bajo GPLv3. Las tramas de las pruebas actuales son sintéticas y las primeras versiones usaron muestras de CAPod. Los datos son observaciones de interoperabilidad y requieren prueba en cada firmware.

## BLE
Offsets desde el inicio de manufacturer data sin ID SIG 004C, base cero. Hex salvo offsets y porcentajes. 27 bytes, tipo 07, longitud 19, byte 2 observado 01, modelo little endian en 3–4 (14 20 es 0x2014).
Lo siguiente vale para los modelos con estuche. Estado S en 5. Si bit 5 activo, izquierda en nibble bajo de 6 y derecha alto. Invertir si inactivo. Deciles 0–10, F ausente. En 7, nibble bajo del estuche, bits 4 y 5 de carga en el mismo orden de los auriculares y bit 6 carga del estuche.
Bits 6, 4 y 2 de S indican emisor, uno o ambos en estuche. Leer tapa solo con 6 o 2 activo, bit 3 de byte 8 a cero significa abierta. Si (!S5 xor S6) usar bits 3 y 1 de S para oído izquierdo y derecho, de lo contrario 1 y 3. No interpretar la región privada. La dirección aleatoria no prueba identidad.

### Catálogo de modelos
BLE usa el identificador y AAP el número de modelo. L es `BLEManager.kt` (BLE) o `AirPods.kt` (AAP) de LibrePods. C es la clase del modelo (BLE) o `PodModel.kt` (AAP) de CAPod.

| Modelo | BLE | Fuente BLE | Números AAP | Fuente AAP |
|---|---|---|---|---|
| AirPods 1 | 0x2002 | L y C | A1523, A1722 | L y C |
| AirPods 2 | 0x200F | L y C | A2031, A2032 | L y C |
| AirPods 3 | 0x2013 | L y C | A2564, A2565 | L y C |
| AirPods 4 | 0x2019 | L y C | A3050, A3053, A3054 | L y C |
| AirPods 4 ANC | 0x201B | L y C | A3055, A3056, A3057 | L y C |
| AirPods 5 | 0x2036 | Solo C | A3531, A3532, A3533 | Solo L |
| AirPods 5, estuche inalámbrico | 0x2030 | Solo C | A3439, A3440, A3441 | Solo L |
| AirPods Pro 1 | 0x200E | L y C | A2083, A2084 | L y C |
| AirPods Pro 2 Lightning | 0x2014 | L y C | A2698, A2699, A2931 | L y C |
| AirPods Pro 2 USB-C | 0x2024 | L y C | A3047, A3048, A3049 | L y C |
| AirPods Pro 3 | 0x2027 | Solo C | A3063, A3064, A3065 | L y C |
| AirPods Max Lightning | 0x200A | L y C | A2096 | Solo C |
| AirPods Max USB-C | 0x201F | L y C | A3184 | Solo C |
| AirPods Max 2 | 0x202D | Solo C | A3454 | Solo C |

Las dos versiones de AirPods 5 comparten `AIRPODS_5`. Todo mensaje con longitud 19 y versión 01 que no esté en la tabla es `UNKNOWN` con batería. Se supone la disposición con estuche.

Los Beats comparten el mensaje. CAPod identifica dieciséis (0x2003, 05, 06, 09, 0B, 0C, 0D, 10, 11, 12, 16, 17, 1D, 25, 26 y 38, todos 0x20xx). FazePod los descarta. No son AirPods, muchos son diademas con una sola batería y aceptarlos como `UNKNOWN` mostraría datos ajenos y haría ambigua la búsqueda. Un Beats posterior a esa lista pasará por `UNKNOWN`.

### AirPods Max
Batería única en el nibble bajo de 6, con carga en el bit 4 de 7. Se ignoran los demás nibbles. Puestos si el bit 5 de S está activo. No hay tapa aunque los bits 6 o 2 de S aparezcan activos. En los Max 2 el bit 5 está siempre activo y los bits 1 y 3 indican cada copa. Se consideran puestos con cualquiera de los dos. Fuente CAPod (SingleApplePods, AirPodsMax, AirPodsMaxUsbc y AirPodsMax2).

### Filtros de escaneo
`scanPrefixes()` devuelve un solo prefijo, 07 19 01, para todos los modelos. `openLidPatterns()` devuelve dos máscaras sin modelo, bit 6 o bit 2 de S activo con la tapa abierta. Unos Max o unos Beats pueden coincidir y despertar la app. El parser los descarta o no informa tapa.

### Sin verificar
- TODO(verify-hci-snoop) Solo se ha probado físicamente AirPods Pro 2. El resto procede de las referencias.
- TODO(verify-hci-snoop) Orejas de los Max por AAP. CAPod exige los dos sensores para considerarlos puestos y FazePod hace lo mismo.
- Dependen de una sola referencia Pro 3 por BLE, los números de los Max y todo lo relativo a AirPods 5 y Max 2.
- CAPod reconoce Beats Studio 3 solo por el byte bajo 09. FazePod exige 0x2009.

## BR/EDR
Equipo bonded, UUID 74ec2172-0bad-4d01-8f77-997b2be0722a, PSM 1001, tipo 3, autenticación y cifrado. LibrePods prueba por reflexión BluetoothSocket(adapter,device,type,true,true,psm,ParcelUuid) en A16 QPR3 y firmas anteriores sin adapter, con o sin descriptor 1. connect() en IO. No hay equivalente SDK público clásico garantizado. Una restricción non-SDK puede impedir abrir en Pixel incluso sin problemas del stack. Degradar a BLE.

Escribir tres SDU independientes en orden

1. 00 00 04 00 01 00 02 00 00 00 00 00 00 00 00 00
2. 04 00 04 00 4D 00 D7 00 00 00 00 00 00 00
3. 04 00 04 00 0F 00 FF FF FF FF

Las tramas posteriores llevan 04 00 04 00 y opcode LE de dos bytes. La suscripción solicita informes, sin sondeo periódico.

| Opcode | Cuerpo |
|---|---|
| 04 00 | Conteo y registros de 5 bytes. Componente (01 batería única, 04 izq, 02 der, 08 estuche), reservado, porcentaje, estado (00 sin definir, y ausente si no trae un nivel de 1 a 100, 01 carga, 02 sin carga, 04 desconectado, 05 optimizada), reservado. 01 y 00 solo constan en CAPod |
| 06 00 | Primario y secundario. 00 dentro, 01 fuera, 02 estuche, otros desconocidos |
| 09 00 | 0D NN 00 00 00 con NN 01 apagado, 02 ANC, 03 transparencia, 04 adaptativo |
| 09 00 | 28 NN 00 00 00 con NN 01 conversación activa, 02 desactivada |
| 09 00 | 34 NN 00 00 00 con NN 01 permite elegir Apagado, 02 no. Equivale a la opción del iPhone y se conserva en los auriculares |
| 1D 00 | Información del dispositivo. 02, longitud LE de dos bytes, 04 00 y textos UTF-8 terminados en 00. El primero es el nombre, el segundo el número de modelo y después van fabricante, series y versiones |

El informe 1D llega solo al conectar y no se puede pedir (LibrePods, device-info.md). `ProtocolEvent.Identity` sale únicamente del segundo texto, con la forma A y cuatro cifras. Un número fuera de la tabla es `UNKNOWN`. El nombre y las series nunca se convierten en texto ni salen del decodificador. La trama en bruto sí los contiene, así que no debe registrarse ni exportarse sin redactar.

### Modos de la pulsación larga (0x1A), sin implementar
El ajuste `ListeningModeConfigs` decide entre qué modos alterna mantener pulsado el tallo. LibrePods (docs/control_commands.md, docs/AAP Definitions.md, AACPManager, AirPodsViewModel) y CAPod (AapControlId, AapSetting, DefaultAapDeviceProfile, AapSettingsCoordinator, PodDeviceAncMode) coinciden en identificador, bits y trama.

| Opcode | Cuerpo |
|---|---|
| 09 00 | 1A MM 00 00 00 con MM máscara de bits. 01 apagado, 02 ANC, 04 transparencia, 08 adaptativo |

Es una máscara, no los valores 01 a 04 de `0D`. Por ejemplo, 0E son ANC, transparencia y adaptativo. No confundir este ajuste con el opcode 1A 00, que cambia el nombre.

- **Mínimo.** Las dos aplicaciones impiden dejar menos de dos modos. Es una regla de sus interfaces. Ninguna documenta qué hacen los auriculares con uno o ninguno.
- **Relación con 0x34.** El bit 01 solo tiene sentido con Apagado permitido (`34 01`). CAPod, al prohibirlo, envía primero la máscara sin el bit 01 y después `34 02`, para no dejar en el ciclo un modo vetado. Si quedan menos de dos modos añade ANC y transparencia. LibrePods solo ofrece Apagado en la lista cuando está permitido.
- **Lectura.** CAPod afirma que los auriculares no devuelven 1A ni 34, y guarda la última máscara pedida. Supone 0E si no conoce ninguna. LibrePods guarda también la suya y parte de 07 si no tiene. Ninguno de los dos valores prueba lo que hay en los auriculares.
- **Persistencia.** LibrePods supone que otro dispositivo de Apple puede sobrescribirla y que habría que reenviarla en cada conexión. Lo presenta como una suposición.
- **Modelos.** CAPod lo ofrece en todos los AirPods con cancelación de ruido, incluidos Pro 1 y Max. Pro 1, Max Lightning y Max USB-C carecen de adaptativo, así que su máscara no debe llevar el bit 08.

TODO(verify-hci-snoop) Sin comprobar en hardware. Falta confirmar el eco, el valor de fábrica, la persistencia al cambiar de dispositivo, la respuesta a una máscara con menos de dos modos o con modos que el modelo no tiene, el efecto del bit 01 con `34 02`, si vale para los dos tallos a la vez y si en los Max actúa sobre el botón.

### Escritura y validación
09 sirve para escritura e informes. 4B informa actividad de conversación y no confirma el ajuste. Validar en hardware límites de SDU, tiempos, flags y respuestas. No enviar comandos de claves ni extensiones desconocidas.
