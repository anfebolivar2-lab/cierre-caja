# Cierre de caja - Tokala

Calculadora para el cierre de caja diario de la tienda y las canchas.

- `web/`: la página (se publica sola en GitHub Pages).
- `android/`: app Android que abre la página publicada.

Cada push a `main` publica la página y compila `CierreCaja.apk` en Releases.
Como el APK carga la página publicada, los cambios en `web/` le llegan a la app sin reinstalar.
