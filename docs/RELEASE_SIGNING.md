# Firmar el release

GitHub Actions genera un AAB y un APK firmados cuando existen los secretos de esta guía. Sin ellos se compilan sin firmar y el run sigue en verde. El AAB es para Google Play y el APK para GitHub Releases.

La clave de subida demuestra a Google Play que el envío es tuyo. Google firma lo que reciben los usuarios con otra clave que guarda él, mediante [Firma de apps de Play](https://support.google.com/googleplay/android-developer/answer/9842756).

**Nunca subas al repositorio la clave, su base64 ni las contraseñas.** Tampoco las pegues en un chat, una incidencia o un documento.

## Google Play y GitHub llevan firmas distintas

Android solo actualiza una app con otra que tenga la misma firma. Si Google genera la clave de firma de Google Play, el APK de GitHub llevará la tuya y **quien cambie de un sitio a otro tendrá que desinstalar antes**. El README ya lo avisa.

Para el APK de GitHub esta clave es la definitiva. **Google no puede restablecerla ahí.** Si se pierde, quienes lo instalaron no recibirán más actualizaciones sin desinstalar. Por eso las dos copias del paso 3 son imprescindibles.

Play Console también [permite usar una clave propia como clave de firma](https://support.google.com/googleplay/android-developer/answer/9842756), con **Change key** en la página de firma y solo antes de la prueba abierta o de producción. Entonces las dos descargas serían compatibles, a cambio de entregar esa clave a Google. Después solo se puede pedir un cambio limitado, así que conviene decidirlo al principio.

La GPLv3 pide publicar el código y los scripts de compilación, **no las claves**. Cualquiera puede compilar FazePod y firmarla con la suya.

## 1. Encontrar keytool

`keytool` viene con cualquier JDK. Este PC no tiene un JDK en el `PATH`, así que escribir `keytool` a secas falla. No hace falta instalar nada, porque los IDE de JetBrains y Android Studio traen su propio Java con `keytool`. Este comando de PowerShell lo busca

```powershell
$folders = "$env:LOCALAPPDATA\Programs", "$env:ProgramFiles\JetBrains", "$env:ProgramFiles\Android"
$keytool = Get-ChildItem $folders -Recurse -Filter keytool.exe -ErrorAction SilentlyContinue |
    Select-Object -First 1 -ExpandProperty FullName
$keytool
```

Debe mostrar una ruta terminada en `jbr\bin\keytool.exe` o parecida. Si no muestra nada, usa otro equipo con un JDK. Sigue en la misma ventana de PowerShell, porque los pasos siguientes usan `$keytool` y `$keystore`.

## 2. Crear la clave

```powershell
$keystore = "$env:USERPROFILE\fazepod-upload.p12"
Test-Path $keystore
```

Si responde `True`, ya existe una clave. No la sobrescribas. Si responde `False`

```powershell
& $keytool -genkeypair -keystore $keystore -storetype PKCS12 -alias fazepod-upload `
    -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=FazePod"
```

`keytool` pide una contraseña y no la muestra al escribir. Usa una larga y única, creada en tu gestor de contraseñas. No la añadas al comando, porque quedaría en el historial de PowerShell.

En este formato la clave y el almacén comparten contraseña. Los dos secretos de contraseña llevan el mismo valor.

Comprueba el resultado

```powershell
& $keytool -list -keystore $keystore -alias fazepod-upload
```

Debe indicar `PrivateKeyEntry` y una huella SHA-256. La huella no es secreta. Guárdala para reconocer la clave.

## 3. Guardar dos copias

Hazlo antes de seguir. Cada copia necesita el archivo `.p12`, la contraseña y el alias.

1. Una en tu gestor de contraseñas, si admite archivos adjuntos.
2. Otra en un dispositivo cifrado, guardado en otro lugar.

GitHub no cuenta como copia. Los secretos se pueden sustituir, pero no volver a leer.

## 4. Añadir los secretos en GitHub

Copia el base64 al portapapeles, sin mostrarlo

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes($keystore)) | Set-Clipboard
```

En el repositorio abre **Settings → Secrets and variables → Actions → New repository secret** y crea estos cuatro

| Nombre | Valor |
|---|---|
| `FAZEPOD_KEYSTORE_BASE64` | El contenido del portapapeles |
| `FAZEPOD_KEYSTORE_PASSWORD` | La contraseña |
| `FAZEPOD_KEY_ALIAS` | `fazepod-upload` |
| `FAZEPOD_KEY_PASSWORD` | La misma contraseña |

El quinto nombre, `FAZEPOD_KEYSTORE_PATH`, **no hace falta como secreto**. Es la ruta del archivo y el workflow la crea en cada run. Solo se usa a mano al compilar en otro equipo. Si lo añades en GitHub, se ignora.

Al terminar vacía el portapapeles y, si usas el historial de Windows (`Win + V`), borra también esa entrada

```powershell
Set-Clipboard -Value $null
```

## 5. Obtener el AAB y el APK firmados

1. Guardar secretos no inicia un run. Abre **Actions → Android CI → Run workflow** y elige `main`. También sirve el siguiente push a `main` que cambie algo más que Markdown.
2. Descarga `fazepod-release-aab` y `fazepod-release-apk` en **Artifacts**. Solo aparecen si la firma se verificó. El segundo contiene un archivo como `FazePod-0.7.apk`.
3. Comprueba que lleva tu clave. La huella SHA-256 debe ser la del paso 2

```powershell
& $keytool -printcert -jarfile .\app-release.aab
```

4. Súbelo a la prueba interna de Play Console. Cada envío necesita un `versionCode` mayor que el anterior.

Los artefactos duran 14 días. Con el repositorio público, cualquiera con cuenta de GitHub puede descargarlos. Un AAB no se instala directamente en el teléfono. Pruébalo desde la prueba interna. El APK sí se instala, con `adb install`.

## Publicar en GitHub Releases

1. Prueba antes en el Pixel el APK de `fazepod-release-apk`.
2. En el run mira el commit exacto que lo generó y crea la etiqueta sobre él, por ejemplo `v0.7`.
3. En **Releases → Draft a new release** elige esa etiqueta y adjunta el APK. GitHub añade solo el código fuente de la etiqueta, que es lo que pide la GPLv3.
4. Usa la misma etiqueta para el AAB que subas a Google Play desde ese run.

## Cómo se protege la clave

- Solo se descifra en `main`. Los pull requests nunca reciben los secretos, tampoco los creados dentro del repositorio ni los que lleguen de copias ajenas cuando sea público.
- El archivo se escribe fuera de la carpeta del proyecto y se borra justo después de compilar, también si algo falla.
- Quien pueda escribir en `main` puede cambiar el workflow y llegar a los secretos. Da ese permiso solo a personas de confianza.

## Si algo falla

| Mensaje | Qué hacer |
|---|---|
| `Missing secrets` | Falta alguno de los cuatro. El mensaje dice cuál |
| `is not valid base64` | Repite el paso 4 desde el archivo original |
| `Release signing is incomplete` | Al compilar fuera de GitHub falta una de las cuatro variables. El mensaje dice cuál |
| `FAZEPOD_KEYSTORE_PATH is not a file` | La ruta no existe. El bundle saldrá sin firmar |
| `keystore password was incorrect` | La contraseña no corresponde a ese archivo |
| `The release bundle is not signed` o `The release APK is not signed` | La compilación terminó sin firma. No subas ese archivo |

## Si pierdes la clave o alguien la obtiene

- **Con Firma de apps de Play activa**, las apps instaladas desde Google Play siguen funcionando y actualizándose. Quien tenga la cuenta de Play Console puede pedir que se restablezca la clave de subida, en la sección de firma de la app. Crea otra clave con otro nombre de archivo, exporta su certificado y envíalo. Después sustituye los secretos.

```powershell
& $keytool -exportcert -rfc -keystore $keystore -alias fazepod-upload -file "$env:USERPROFILE\fazepod-upload.pem"
```

- **Hasta que Google acepte la nueva clave** no podrás enviar versiones.
- **Si se filtró**, pide el restablecimiento enseguida y borra los secretos de GitHub. La clave sola no da acceso a Play Console.
- **Sin Firma de apps de Play**, perder la clave impediría actualizar la app para siempre. Las apps nuevas con AAB la usan. Confirma que está activa antes del primer envío.

Esta clave no cambia la firma de depuración. El APK `fazepod-debug-apk` tiene otra firma, así que hay que desinstalarlo antes de instalar un release, y al revés.
