# CartoonDex - 3RA Evaluacion de Interfaces Moviles

Aplicacion nativa de catalogo interactivo de personajes de Cartoon Network desarrollada en Android Studio con Java y XML bajo los lineamientos de Material Design 3 y Material You, conectada en tiempo real a la API de MediaWiki (Wikipedia).

## Datos Academicos
- Autor: Aguilar Martinez Juan Israel
- Carrera: Ingenieria en Sistemas Computacionales (7mo Semestre - Grupo 7S2)
- Asignatura: Diseno y Desarrollo de Interfaces Moviles
- Profesor: Romero Gonzalez Gustavo Moises

## Caracteristicas Implementadas
- Material 3 y Material You: Colores dinamicos mediante DynamicColors.applyToActivitiesIfAvailable, MaterialToolbar, MaterialCardView, TextInputLayout, MaterialButton, ShapeableImageView y Chip dinamico por serie.
- Filtrado y seleccion en Spinner: Doble selector en cascada con PersonajeSpinnerAdapter (patron ViewHolder) y busqueda normalizada (Normalizer.Form.NFD) sin acentos ni mayusculas por nombre, serie o numero (#0001).
- Cache local y sincronizacion: Consumo asincrono con ExecutorService a la API de MediaWiki, almacenamiento de catalogo en cache local (getCacheDir), registro de fecha en SharedPreferences y recarga forzada desde la barra superior.
- Pruebas fisicas: Compilado y validado mediante depuracion inalambrica ADB directamente en dispositivo fisico HONOR NIC-LX3.

## Contenido del Repositorio
- Codigo fuente completo en Java (MainActivity.java, CartoonWikiCliente.java, CartoonDexApp.java, Personaje.java, PersonajeSpinnerAdapter.java) y AndroidManifest.xml.
- Disenos XML, temas claros/oscuros, menus, drawables y recursos en app/src/main/res.
- Archivos de configuracion Gradle y estructura base del proyecto en Android Studio.
