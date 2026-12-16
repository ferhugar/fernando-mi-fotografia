# Mi Fotografía Premium Edition — prueba Android 1.0

Prototipo nativo independiente para comprobar si HyperOS permite abrir la aplicación original de cámara Xiaomi, antes de desarrollar la edición Android completa. Identificador separado: com.ferhugar.mifotografia.cameratest.

- Primer botón: abre el launcher público de com.android.camera, o solicita el modo foto a ese paquete.
- Segundo botón: solicita al sistema la cámara de fotografía sin especificar paquete.
- La aceptación de la solicitud no demuestra que la cámara se haya mostrado; es necesario comprobarlo en el Xiaomi 17 Ultra.
- No solicita permisos, no accede al portafolio, no altera la PWA ni transfiere ajustes de cámara.

## Compilación
Requiere JDK 17 o superior, Android SDK Platform 35, Build Tools 35.0.0 y zip. Con ANDROID_HOME configurado, ejecutar bash build.sh. Resultado: build/Mi-Fotografia-Camara-Test.apk. Firma de prueba, no destinada a distribución de producción.
