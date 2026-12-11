# Cierre de caja - Tokala

Calculadora para el cierre de caja diario de la tienda y las canchas.

- `web/`: la página (se publica sola en GitHub Pages).
- `android/`: app Android que abre la página publicada.

Cada push a `main` publica la página y compila `CierreCaja.apk` en Releases.
Como el APK carga la página publicada, los cambios en `web/` le llegan a la app sin reinstalar.

## Firma de la app (secretos)

La app se firma con una llave que NO está en el repositorio. En GitHub: Settings > Secrets and variables > Actions, crea estos secretos:
`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
Si faltan, el trabajo del APK falla con un mensaje claro (la página sí se publica). Guarda una copia de la llave: sin ella la app no se puede volver a actualizar.

La app nueva usa el identificador `co.tokala.cierrecaja.v2` y se llama «Cierre de caja 2», así se instala junto a la vieja sin desinstalarla. La vieja se puede quitar cuando ya no se necesite.
