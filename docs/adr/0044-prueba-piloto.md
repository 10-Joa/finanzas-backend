# ADR 0044: Prueba piloto en Docker y ramas para publicar

- Estado: aceptada (paso 32).
- Decisión 1: el piloto usa las mismas imágenes y el mismo perfil `prod` que la publicación: dos usuarios en la base, claves propias, correo confirmado y 512 MB para el API. Lo que falle por la configuración se ve antes de publicar.
- Decisión 2: cada parte va en su contenedor, y la web lleva `/api` al backend. El API no abre ningún puerto, y los demás solo se ven desde el propio equipo.
- Decisión 3: el piloto es un proyecto de Docker aparte (`finanzas-piloto`), con su volumen y sus puertos. Convive con el desarrollo y no comparte nada con él.
- Decisión 4: solo cambia cuando se pide (`actualizar`), y antes guarda una copia. Si el código nuevo no compila, sigue el anterior.
- Decisión 5: las contraseñas y las claves se crean la primera vez, en archivos que no se suben. Si faltan y ya hay datos, no se inventan otras: la base no se podría abrir.
- Decisión 6: vive en este repositorio. Uno solo para desplegar es más trabajo que beneficio para una persona.
- Decisión 7: al publicar, Vercel y Render siguen la rama `produccion` de cada repositorio. Subir a `main` no publica nada.
- Consecuencia: en el piloto todos comparten el límite de intentos por conexión, porque todos entran desde el mismo equipo.
- Consecuencia: PostgreSQL se queda en la 17. Pasar a otra versión mayor exige copiar los datos, y Dependabot no la propone.
