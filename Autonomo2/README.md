# Justicia Quiz (TCP y UDP)

Proyecto de la Tarea 2 de Principios de Software Distribuido hecho en Java 17 con Gradle. Incluye dos carpetas separadas:

- `tcp/`: juego de trivia de personajes con interfaz en Swing, audios en mp3 y tabla de puntajes (`leaderboard.json`).
- `udp/`: versión corta donde el cliente manda su nombre en JSON y el servidor devuelve una imagen al azar.
- `img/` y `aud/`: imágenes y audios de los 6 personajes, además de los de victoria y derrota.

## Qué se necesita

Solo Java 17 instalado. Ambos proyectos traen su propio Gradle Wrapper (`gradlew.bat` en Windows y `./gradlew` en Linux).

## Cómo correrlo

### Versión TCP

En dos terminales dentro de `Autonomo2/tcp/`:

```powershell
# Servidor
.\gradlew.bat runServer

# Cliente
.\gradlew.bat runClient
```

Si se prueba en otra máquina (por ejemplo en Kali), se puede pasar la IP y puerto:

```bash
./gradlew runServer -Pport=8080
.\gradlew.bat runClient "-Phost=192.168.100.68" "-Pport=8080"
```

### Versión UDP

Dentro de `Autonomo2/udp/`, igual en dos terminales:

```powershell
# Servidor UDP
.\gradlew.bat runServer

# Cliente UDP
.\gradlew.bat runClient
```

## Cómo funciona el juego TCP

Al conectarse, el jugador pone su nombre y entra al marcador. Al empezar la partida tiene 60 segundos para adivinar 3 personajes distintos. Por cada personaje el servidor manda una imagen y una frase (hay 4 frases por personaje).

Desde la pantalla se usan los tres comandos:
- `guess`: mandar el nombre del personaje.
- `more`: pedir otra frase del mismo personaje.
- `next`: cambiar de personaje o pasar al siguiente después de acertar.

Cuando se acierta, aparece el personaje en grande con su nombre, una descripción corta y su audio. Si logra los 3 antes de que se acabe el minuto, el servidor manda la imagen de victoria; si no, la de derrota. Al final pregunta si quiere jugar otra vez o salir para dejar libre al servidor.

## Protocolo JSON

Todos los mensajes usan el mismo formato base:

```json
{
  "type": "nombre_del_mensaje",
  "payload": {}
}
```

### TCP

Cada mensaje viaja en UTF-8 precedido por un entero de 4 bytes con su longitud para que no se corten las imágenes en Base64.

Mensajes del cliente al servidor:
- `hello`: `{ "name": "Justin" }` para registrarse.
- `start_game`: `{}` para arrancar la partida.
- `guess`: `{ "answer": "Shrek" }` para intentar adivinar.
- `more`: `{}` para pedir otra pista.
- `next`: `{}` para pasar al siguiente personaje.
- `play_again`: `{ "choice": "yes" }` o `"no"` al terminar.
- `quit`: `{}` para cerrar sesión.

Mensajes del servidor al cliente:
- `welcome`: saludo, configuración de la partida y `leaderboard`.
- `question`: ronda actual, pista inicial, puntaje, tiempo restante e imagen (`imageBase64`, `imageExt`).
- `clue`: nueva frase (`clue`, `clueIndex`, `maxClues`, `remainingSeconds`).
- `guess_result`: indica si acertó (`correct`), puntos, puntaje total, aciertos y `hasWon`. Si acertó, manda `characterName`, `characterDescription`, `characterAudioFile`, `imageBase64` y `awaitingNext`.
- `game_over`: resultado (`won`, `reason`, `score`, `timeBonus`, `imageBase64`, `audioFile`, `leaderboard`).
- `goodbye`: aviso de desconexión.
- `error`: `{ "code": "...", "message": "..." }` para entradas vacías, JSON inválido, estado incorrecto o sin más pistas/personajes.

### UDP

- Cliente al servidor: `hello` con `{ "name": "Justin" }`.
- Servidor al cliente: la imagen se parte en trozos con mensajes `image_chunk` (`transferId`, `greeting`, `imageName`, `imageBytes`, `chunkIndex`, `totalChunks`, `dataBase64`), o un mensaje `error` (`INVALID_JSON`, `UNKNOWN_TYPE`, `EMPTY_INPUT`, `NO_IMAGES`, `READ_ERROR`).

## Ejemplos de mensajes JSON

Mensaje `guess` (cliente TCP al servidor):

```json
{
  "type": "guess",
  "payload": {
    "answer": "Shrek"
  }
}
```

Mensaje `error` (servidor TCP al cliente):

```json
{
  "type": "error",
  "payload": {
    "code": "NO_MORE_CLUES",
    "message": "Ya se mostraron las 4 pistas de este personaje."
  }
}
```

Mensaje `image_chunk` (servidor UDP al cliente):

```json
{
  "type": "image_chunk",
  "payload": {
    "transferId": "a1b2c3d4",
    "greeting": "¡Hola, Justin! Aquí tienes una imagen enviada por UDP desde el servidor.",
    "imageName": "shrek.jpg",
    "imageBytes": 42180,
    "chunkIndex": 0,
    "totalChunks": 15,
    "dataBase64": "/9j/4AAQSkZJRgABAQAAAQABAAD..."
  }
}
```

## Diagrama UML

![Diagrama UML](uml.png)

## Checklist de requisitos

- [x] Estructura separada en carpetas `tcp/` y `udp/`.
- [x] Ejecución con Gradle y valores por defecto (`localhost:8080`).
- [x] Protocolo JSON con manejo de errores en TCP y UDP.
- [x] Comandos principales implementados (`guess`, `more`, `next`).
- [x] Temporizador de 60 segundos para adivinar 3 personajes distintos.
- [x] Marcador persistente guardado en `leaderboard.json`.
- [x] Envío de imágenes en Base64 y reproducción de audios MP3.
- [x] Versión UDP funcional con transferencia de imagen por fragmentos.
