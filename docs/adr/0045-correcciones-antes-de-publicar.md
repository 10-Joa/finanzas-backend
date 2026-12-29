# ADR 0045: Correcciones antes de publicar

- Estado: aceptada (paso 33).
- Decisión 1: **los archivos exigen el correo confirmado** (decisión de la persona): subir fotos de metas, importar, y cargar o descargar copias y reportes. Es lo que más ocupa y más trabajo da, y con un correo inventado cualquiera podría llenar la base. Lo demás se sigue usando sin confirmar. Lo comprueba `VerifiedEmail`, antes de leer el archivo.
- Decisión 2: quien ya pidió eliminar su cuenta puede descargar sin confirmar: siempre puede llevarse sus datos.
- Decisión 3: las fotos de un espacio ocupan 100 MB como mucho, y se borran con su meta. La V20 quita las que quedaron de metas ya borradas.
- Decisión 4: los límites que duran un día se guardan en la base (`usage_counters`), con la huella de la clave y no el correo. El servidor se duerme a menudo y cada arranque los ponía a cero. Los de minutos siguen en memoria.
- Decisión 5: recuperar la contraseña usa como mucho 150 correos al día entre todos y 8 por dirección, para no dejar sin correos a lo demás.
- Decisión 6: si la fecha de borrar una cuenta llega sin haber avisado, porque el servidor dormía, se aplaza 3 días y se avisa. Sin correo confirmado se borra en su fecha.
- Decisión 7: los fijos se revisan 20 segundos después de arrancar, no a los 15 minutos.
- Decisión 8: `/actuator/health` exige sesión porque consulta la base y la despertaría. Quedan públicas `liveness` y `readiness`.
- Decisión 9: `GET /savings/contributions/totals` da lo aportado en un mes a cada meta. El Resumen hacía una petición por meta.
- Consecuencia: el contrato añade esa ruta y el error `EMAIL_NOT_VERIFIED` en las cinco de archivos.
- Consecuencia: lo usado de un límite se guarda después de responder. Si el servidor se corta justo ahí, se pierde esa cuenta.
