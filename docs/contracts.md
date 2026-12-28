# Contratos de la 0.7

FazePod pasa a ser gratuita y libre bajo GPLv3. No hay compras, planes ni permiso de internet. Los tipos compartidos viven en `core:model`.

**La apertura L2CAP funciona en un Pixel 11 Pro y no se toca:** la lista de firmas y su orden, la exención, el PSM, los tres paquetes iniciales y su orden.

## Modelo

- `EntitlementState`, `ProFeature` y `allows` ya no existen.
- `AirPodsState.caseRemembered` indica que `caseBattery` es el último valor conocido. Entonces `charging` es null. El reducer conserva el valor cuando AAP informa el estuche ausente. Se olvida al desconectar del todo los auriculares, no en una reconexión forzada.

## Bluetooth → app, interfaz y widgets

```kotlin
// PodsController, además de lo que ya existe
fun recover()                          // Automática. Comprueba una sesión sin tráfico reciente o despierta una caída.
                                       // Se puede llamar siempre: limita la frecuencia y no hace nada si todo va bien
fun reconnect()                        // Manual. Cierra y abre la sesión completa, sin límite de espera previo
val needsReconnect: StateFlow<Boolean> // El audio sale por los auriculares pero no hay control, o acaba de fallar
```

`allowExtras` desaparece. Reanudación y seguir otros pares dependen solo de su ajuste. En el simulador `needsReconnect` es false y ambas funciones no hacen nada.

## Interfaz

```kotlin
// core:design: desaparece ProButton
// feature:dashboard: añade onReconnect detrás de onFind. No null muestra el botón compacto junto al estado
fun Dashboard(state, commands, model, capabilities, name, onNoise, onAwareness,
    onFind: (() -> Unit)?, onReconnect: (() -> Unit)?, simulated: Boolean, setup, footer)
// feature:diagnostics: pantalla propia con cabecera y cierre
fun DiagnosticsScreen(pods: PodsController, name: String?, onClose: () -> Unit, tools: @Composable () -> Unit = {})
// feature:settings: SettingsState pierde `pro`. ProOption desaparece, la app usa SwitchRow de core:design
interface SettingsActions {
    fun pause(value: Boolean); fun resume(value: Boolean); fun cycle(value: List<NoiseControlMode>)
    fun alert(value: Int?); fun allowNotifications(); fun appearance(value: Appearance)
    fun find(); fun reconnect(); fun guide(); fun diagnostics(); fun about()
}
// Sección Avanzado: Reconectar y Diagnóstico
// feature:settings: Acerca de y licencias
fun AboutScreen(version: String, sourceUrl: String, privacyUrl: String, onLicenses: () -> Unit, onClose: () -> Unit)
fun LicensesScreen(onClose: () -> Unit)
// feature:popup: PopupSettings pierde `pro` y `onUnlock`. Desaparece PopupOptions.effective
```

La barra inferior queda con AirPods, Ventana y Ajustes. La app define `source_url` como texto no traducible y `privacy_url` en los dos idiomas, con la misma dirección.

## Notificación

Usa las clases de la plataforma (`Notification.DecoratedCustomViewStyle`, API 24). No se añade `androidx.core` a `core:bluetooth`. `core:bluetooth` no depende de `core:design`, así que sus vectores viven en su propio `res`.
