# ADR 0036: La cuenta puede nacer sin espacio

- Estado: aceptada (paso 27).
- Contexto: al registrarse se creaba siempre «Mis finanzas». Quien llegaba por una invitación se encontraba con un espacio que no pidió. La persona quiere que cada quien decida su nombre y sus módulos, y que un invitado cree uno propio solo si lo desea.
- Decisión 1: `POST /auth/register` acepta `createWorkspace`. Con `false` la cuenta nace sin espacios. Por defecto es `true`: quien ya usa el contrato no nota nada.
- Decisión 2: una persona puede quedarse sin ningún espacio, por ejemplo al salir del único que compartía. `GET /workspaces` responde una lista vacía y la interfaz ofrece crear el primero.
