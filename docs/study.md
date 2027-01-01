# Guía para entrevista · respuesta en horario de servicio

## El problema en un minuto

El viernes 6 de marzo de 2026, a las 16:45 de Nueva York, ingresa un ticket urgente. Se atiende hasta las 17:00. De los 30 minutos del compromiso quedan 15 para el lunes. El lunes 9 se abre a las 09:00. La hora límite es 09:15 en Nueva York, 08:15 en Quito y 13:15 UTC. El cambio de hora del domingo explica por qué el desplazamiento del viernes habría dado una hora incorrecta.

## Recorrido por el código

1. Lee `ServiceCalendar.java` y dibuja dos intervalos. Localiza dónde se convierten los extremos de cada turno a instantes y cómo se acota el trabajo.
2. En `FirstResponse.java` sigue una nota interna, una respuesta del cliente y dos respuestas públicas desordenadas. Predice cuál vence primero. Compara un caso tardío y otro cerrado sin evidencia.
3. En `QueueApi.java` y `QueueKeys.java` separa identidad de servicio, validación del cuerpo y pertenencia del ticket. ¿Por qué una clave de un equipo no prueba la veracidad de sus datos?
4. En `scripts/edgedesk.py` mira los campos que se conservan. Sigue la apertura y el cierre de sesión. Razona cómo detectarías una modificación del ticket entre dos lecturas.
5. En `QueueDashboard.java` y `queue.html` compara el resultado agrupado y la respuesta a la API. La interfaz consume un guion fijo. Las consultas de servicio se descartan al responder.

## Ejercicios para Diego

- Añade un cierre de medio día en una fecha ficticia. Primero describe en una prueba la hora incorrecta. Implementa el cambio en una rama local y compara con el cálculo por minutos.
- Ordena los pendientes por hora de vencimiento sin alterar el número ni el equipo. Mantén el elemento seleccionado al cambiar el reloj y verifica con teclado.
- Diseña una versión de política para conservar el rol original de una respuesta. Define una migración de ejemplo y decide qué hacer si alguna entrada antigua carece de datos.
- Haz que el conector reciba una actividad con visibilidad desconocida. Demuestra que falla sin exportar el texto ni dejar una sesión abierta.

## Debugging y defensa

Si el resultado se atrasa una hora tras un fin de semana, imprime solo los instantes sintéticos de inicio y fin. Revisa los cambios de UTC en cada turno. Si el resultado dice atendido sin respuesta, verifica el campo de visibilidad y la regla de rol antes de cambiar la política.

En inglés, ensaya estas preguntas.

- Why does an answer outside staffed hours sometimes consume zero service minutes?
- Would you store an event log or recompute a snapshot for a contractual penalty? What evidence would change your choice?
- How does a same-number ticket in two organizations stay separate?
- What does the independent clock test share with the implementation? Which bugs could both miss?

La IA preparó la implementación, el conector, las pruebas, la interfaz y la documentación. Contrasta los [resultados](evidence.md) y registra tu cambio propio según [la guía de revisión](AI-ASSISTANCE.md). No te atribuyas trabajo que todavía no puedas explicar.
