# ADR 0016: Metas de ahorro: proyecciones, fotos y borrado de aportes

- Estado: aceptada. Aplica al módulo `savings` (paso 9B).
- Decisión 1 (promedio real): cuentan el mes en curso y los cinco anteriores, siempre entre 6. Sin el mes en curso, una meta recién creada mostraría promedio 0 hasta el mes siguiente. A cambio, a principios de mes el promedio sale algo más bajo.
- Decisión 2 (céntimos): el contrato ponía 1,867 como ejemplo de 112,000 en 5 años. Su propia fórmula da 1,866.67, y redondear a enteros falsea las metas pequeñas y la comparación con el promedio. Se redondea hacia arriba al céntimo y se corrigieron los ejemplos.
- Decisión 3 (rendimiento): interés compuesto mensual solo sobre los aportes futuros, no sobre lo ya ahorrado. La estimación es prudente: con rendimiento se puede llegar antes.
- Decisión 4 (más de 100 años): no es un error. Los meses y la fecha simplemente no vienen, para que el simulador no falle al mover el control.
- Decisión 5 (ver la foto): `GET /savings/goals/{goalId}/cover`, con sesión y rol, en lugar de una dirección pública. Es una foto personal y el espacio ya define quién la ve. El navegador no puede ponerla directamente en un `<img>`; el frontend la pide y la muestra.
- Decisión 6 (contenido real): el formato se reconoce por los primeros bytes. No se usan el nombre ni el tipo que declara el cliente. Se responde con el tipo reconocido y `nosniff`.
- Decisión 7 (la foto en PostgreSQL): el diseño original la ponía en un almacenamiento aparte. Es una foto por meta, de hasta 5 MB, en una app de uso personal: en la base hay una sola copia de seguridad, no hace falta un volumen y la foto se guarda en la misma transacción que su referencia. Los bytes van en `asset_contents`, separados de `assets`, para leerlos solo al pedir la foto. La foto reemplazada se borra de verdad: es la excepción a «nada se borra físicamente».
- Decisión 8 (borrar aportes): `DELETE …/contributions/{contributionId}` solo para los de seguimiento. El que movió dinero se borra con su movimiento (ADR 0015), para que un dato de la meta no cambie saldos sin que se note. Se rechaza si dejaría la meta en negativo.
- Consecuencias:
  - La base y sus copias de seguridad crecen con las fotos. Si llegara a pesar, bastaría otro adaptador de `CoverAssetRepository`; `assets.storage_key` queda libre para eso.
  - Las bases creadas antes del paso 9B necesitan `db/V9__asset_contents.sql`.
  - La foto de una meta borrada se conserva, igual que la meta.
  - Las fotos se guardan tal cual, con sus metadatos (por ejemplo, la ubicación donde se tomaron). Solo las ve quien pertenece al espacio.
