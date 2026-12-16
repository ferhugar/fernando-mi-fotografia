# Mi Fotografía Premium Android 1.0
Edición Android independiente de la versión web 3.6.1. Usa la interfaz original empaquetada y habilita cámara Xiaomi y cámara del sistema mediante intents Android. El selector de documentos permite importar una copia JSON de PortfolioKF Premium, con restauración incremental y sin sobrescribir IDs; los originales se mantienen en el dispositivo. Los ajustes de cámara se copian al portapapeles y se introducen a mano en modo Leica Pro. La galería web no se modifica.
 
La edición Android trabaja localmente: no contiene fotografías privadas ni carga scripts de Internet. Drive debe utilizarse desde la edición web (exportar / importar JSON); la autenticación Google de la web no se reutiliza. La copia JSON v2 incluye fichas, fotos y portada, pero no preferencias locales (tema, bienvenida y plantillas guardadas). Configure estas preferencias en Android. Puede guardar JSON, ZIP, fotos y PDF usando el selector de archivos del sistema.
 
## Compilar
JDK 17+, Android SDK 35 y build-tools 35.0.0. Ejecutar bash build.sh. Se utiliza una firma de prueba; conservar el certificado de firma para versiones de actualización distribuidas fuera de una tienda antes de importar datos reales. Nunca desinstale la versión web para instalar este prototipo. Conserva el JSON y ZIP originales.
