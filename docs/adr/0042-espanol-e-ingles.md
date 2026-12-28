# ADR 0042: Mensajes y correos en español e inglés

- Estado: aceptada (paso 30). La pidió la persona.
- Decisión 1: el dominio sigue hablando español y la traducción se hace al responder, con `i18n/en.txt`. Cambiar cada excepción por una clave tocaría casi todo el código y dejaría los mensajes sin leer donde se lanzan.
- Decisión 2: una prueba lee el código y falla si a un mensaje le falta su inglés. Si aun así faltara uno, sale en español; nunca falla la petición.
- Decisión 3: el idioma de los errores lo dice cada petición (`Accept-Language`), no la cuenta: antes de entrar no hay cuenta.
- Decisión 4: el de los correos es el de la cuenta de quien los recibe (`users.locale`, que ya existía). Quien no tiene cuenta lo recibe en el de quien lo invita.
- Decisión 5: lo que escribe el servidor en los datos (el nombre del primer espacio, dos categorías, las notas de las cuotas) nace en el idioma de la petición y después es de la persona. Las categorías se buscan por los dos nombres.
- Decisión 6: al importar, el nombre completo de una cuenta se entiende en los dos idiomas. El CSV exportado sale en el idioma de la petición (cabecera, tipo, estado y tipo de cuenta) y se puede volver a cargar en cualquiera de los dos. Lo pidió la persona.
- Consecuencia: añadir un tercer idioma pide otro archivo de mensajes, otra clase de correos y un valor en `Language`.
- Consecuencia: si dos personas usan un espacio en idiomas distintos, las notas de las cuotas quedan en el de quien pagó.
