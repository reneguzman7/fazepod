# Próximos PR

1. **BLE real.** Añadir permisos en tiempo de ejecución, ScanFilter y ventanas cancelables. Extender ProtocolEvent con observaciones pasivas. Verificar batería, carga, oído y tapa en ambas revisiones con fixtures. Probar rotación RPA, dos pares próximos y pérdida de permisos.
2. **Diagnóstico en Pixel.** Implementar registro circular y pantalla con BLE, AAP RX/TX y socket. Copiar o exportar tras redacción. Probar apertura BR/EDR por build y documentar resultado con HCI. Si falla, mantener el modo BLE y bloquear los PR de control activo.
3. **Sesión AAP.** Validar handshake, suscripción, batería exacta y oído contra capturas. Probar lectura cancelable, eventos ACL, backoff y servicio connectedDevice al apagar pantalla, cerrar estuche y apagar Bluetooth.
4. **Control AAP.** Verificar cuatro modos y conversación con escrituras serializadas. Probar ACK, timeout, desconexión y cambios desde el auricular. Mostrar solo estados confirmados.
5. **Integraciones.** TileService con ciclo ANC → transparencia → adaptativo, inactivo sin sesión. Auto-pausa opcional con AudioManager y eventos multimedia. Probar que una pausa manual o cambio de ruta impide reanudación automática.
