# EdgeDesk SLA

**En desarrollo · Laboratorio de integración local · Java 25 y Spring Boot**

[English](README.md) · [Vídeo](docs/demo.mp4) · [Pruebas](docs/evidence.md) · [Guía de estudio](docs/study.md) · [OpenAPI](contract/openapi.json)

[English captions](docs/demo.en.vtt) · [Subtítulos en español](docs/demo.es.vtt) · [EdgeDesk · Fuente compatible](https://github.com/diegomera1/edgedesk/tree/85a0251b1b4b5fb8899d421b0834c80ab3eccc90)

Una nota interna no equivale a responder al cliente. El servicio calcula cuándo vence la primera respuesta pública y enseña cómo se reparten los minutos entre turnos. Un caso resuelto sin historial de respuesta queda pendiente de revisión.

![Vista de la cola de Madrid](docs/images/madrid.png)

## Recorrido técnico

![¿Cuándo vence el plazo de atención?](docs/decision.es.svg)

El ejemplo comienza el viernes a las 16:45 en Nueva York. Recorre cada turno según su zona horaria. El servicio contrasta el vencimiento proyectado con un cálculo independiente minuto a minuto.

[Pruebas y resultados](docs/evidence.md) · [Guía de estudio](docs/study.md) · [Asistencia de IA](docs/AI-ASSISTANCE.md)

## Ejecutar

Con Docker local para contenedores Linux, Compose, Bash y Python 3.9 o posterior, ejecuta `bash bin/demo`. La primera compilación descarga imágenes y dependencias públicas. Abre [el panel](http://127.0.0.1:6219/). Pulsa Control+C para detenerlo. Las identidades que genera `scripts/keys.py` sirven solo para la prueba y se guardan en `.local`, fuera de Git.

1. En Nueva York, el ticket 1048 consume 15 minutos el viernes y 15 el lunes. Comprueba la diferencia de hora con Quito y adelanta 15 minutos el reloj.
2. Abre **Replied** y **For review**. Identifica qué cliente tuvo una respuesta tardía y qué caso carece de evidencia suficiente.
3. En Madrid, el mismo número pertenece a otro ticket. Comprueba el cierre de equipo del lunes y descarga el informe con **Full report**.

## Pruebas y conexión

Instala Node 24.22.3 para las pruebas de interfaz. Ejecuta `npm ci --ignore-scripts`, `npx playwright install chromium` y `bash scripts/check.sh`. El script crea su propio contenedor de pruebas en el puerto 6419. Si ya tienes Chrome puedes indicar su ejecutable en `PLAYWRIGHT_CHROMIUM_EXECUTABLE_PATH`.

Para repetir la prueba entre sistemas, mantén el servicio en el puerto 6219 y ejecuta `npm ci --ignore-scripts`, `npm run build` y `node scripts/local.mjs test` dentro de EdgeDesk. Desde esta extensión ejecuta `python3 scripts/edgedesk.py`. El conector abre sesiones de prueba, lee diez tickets de dos empresas, omite el texto y las identidades personales, comprueba las decisiones y cierra las sesiones. [Resultados](results/bridge.json).

La [arquitectura](README.md#architecture) separa las escenas educativas y las consultas de integración. No hay almacenamiento de consultas, cambios de tickets, correos ni despliegues. Las políticas y cierres son ficticios. El cálculo usa el rol y la prioridad actuales. Una reclamación contractual requeriría historial versionado y garantías adicionales sobre la fuente. El costo de nube observado fue USD 0. Consulta la [decisión de diseño](docs/adr/001-calendar.md) y la [atribución](docs/AI-ASSISTANCE.md).
