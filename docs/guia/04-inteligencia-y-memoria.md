# 4. Cómo piensa y qué recuerda

## Varias IA, una sola charla

ADA no depende de un servicio. `Router` elige quién contesta y, si hace falta, cambia en el medio sin perder el hilo.

| Servicio | Costo | Ve imágenes | Para tener en cuenta |
|---|---|---|---|
| Gemini | Gratis con límite | Sí | Puede usar lo que recibe para mejorar sus productos |
| Groq | Gratis con límite | No | No entrena con los datos |
| Cloudflare | Gratis con límite | Sí | No entrena con los datos |
| NVIDIA | Gratis, de prueba | No | Registra y usa lo que recibe |
| OpenRouter | Gratis con límite | Sí | Contesta otra empresa |
| Claude | **Pago** | Sí | Solo si se elige a mano |

Cómo decide:

- Respeta el orden y el modelo elegidos.
- Si la primera no arranca en 2,5 segundos, le pregunta también a otra y contesta la que empiece antes.
- Sin cupo, la deja descansar hasta la hora que indica el servicio.
- Con una clave mala, no la llama más hasta que se cambie.
- Si ya hizo una acción, no la repite con otra IA.
- «Evitar proveedores que entrenan con mis datos» deja solo a los que no lo hacen.
- Sin internet hace sola lo simple: hora, volumen, linterna, batería, temporizador, música.

A cada IA se le mandan solo las herramientas que el pedido puede necesitar. Si le falta una, la pide.

## Que no mienta

`Honest.kt` compara lo que la IA dice que hizo con lo que las herramientas confirmaron. Si dice «ya lo guardé» y no guardó nada, se le avisa antes de que la persona lo escuche. En una respuesta larga, los enlaces inventados se cambian o se sacan.

## Qué recuerda

- **La charla.** Va primero el mensaje al que se contesta, entero. Después lo del mismo tema, lo último del canal, los resúmenes y para qué es el canal. En un subcanal se suman el resumen del canal y el mensaje de donde salió. Los temas se separan con reglas, sin gastar cupo.
- **Datos sobre la persona.** Lo duradero que cuenta: gustos, proyectos, cómo quiere que la traten. Cada dato sabe de dónde salió, reemplaza al viejo si lo contradice y se usa solo cuando viene al caso.
- **La personalidad.** Un texto corto sobre cómo es la relación, que se ajusta cada tanto.
- **El oído.** Las palabras que suele entender mal y cómo corregirlas.

Todo se ve en «Lo que sé de vos», y se puede corregir o borrar. Las claves, contraseñas y tarjetas no se guardan aunque se las digan.

«Buscar en todo» encuentra por significado en charlas, notas, listas, tareas, archivos y reuniones. Funciona dentro del teléfono y dice de dónde salió cada cosa.

## Planes y autonomía

Para un objetivo con varios pasos, ADA arma un plan. La persona elige cuánto hace sola, en cinco niveles. Arranca en «Preparar»: junta, arma y pregunta antes de guardar.

- Mandar, borrar y compartir piden un sí en **todos** los niveles.
- Lo que puede cobrar no entra en un plan.
- El sí vale para esos datos exactos. Si algo cambia, vuelve a preguntar.
- Guarda antes y después de cada paso. Si Android cierra la app, no repite nada que pueda haberse hecho.
