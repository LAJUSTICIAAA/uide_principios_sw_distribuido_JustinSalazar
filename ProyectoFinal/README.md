# ProyectoJusticia — Sistema Distribuido con gRPC, Registry, Round-Robin y Tolerancia a Fallos

Proyecto Final de la asignatura **Principios de Software Distribuido**. Implementa una arquitectura distribuida cliente-servidor sobre **gRPC** y **Protocol Buffers** en Java 17, con registro y descubrimiento dinámico de servicios mediante un servidor **Registry**, balanceo de carga **Round-Robin** del lado del cliente y **tolerancia a fallos** mediante timeouts y failover automático.

---

## 1. Descripción general y tecnologías

| Componente | Tecnología / Versión |
|---|---|
| Lenguaje | Java 17 (OpenJDK 17) |
| Automatización y compilación | Gradle 8.10.2 (incluye Gradle Wrapper `gradlew.bat` / `gradlew`) |
| Comunicación RPC | gRPC Java `1.33.1` (`grpc-netty-shaded`, `grpc-protobuf`, `grpc-stub`) |
| Serialización | Protocol Buffers `3.13.0` (`com.google.protobuf` plugin `0.9.4`) |
| Servicio de registro | `lib/Registry.jar` (`registry.Server`, gRPC en puerto `9002`) |

### Requisitos cumplidos
- Todos los archivos `.proto` originales en `src/main/proto/` se mantuvieron intactos, sin modificaciones.
- Se implementaron 2 servicios base pendientes (`RockPaperScissors` y `Timer`) y 1 servicio propio nuevo (`JusticiaTasks` en `src/main/proto/services/taskmanager.proto`).
- Soporte completo mediante tareas Gradle (`runRegistry` / `runRegistryServer`, `runNode`, `runClient`) con parámetros `-PregOn=true`, `-PregOn=false` y `-Pauto=1`.
- Descubrimiento dinámico, balanceo Round-Robin y detección/recuperación ante caída de nodos con múltiples réplicas simultáneas.

---

## 2. Arquitectura del sistema

```text
                       +-----------------------------------+
                       |          Registry Server          |
                       |   registry.Server (lib/Registry)  |
                       |         gRPC puerto 9002          |
                       +-----------------+-----------------+
                          ^              ^              ^
       1. register()      |              | 2. findServers(metodo)
       + checkAlive()     |              |    getServices()
                          |              |
       +------------------+----+         +------------------------------+
       |                       |                                        |
       v                       v                                        |
+--------------------+  +--------------------+                 +--------+--------------------+
|   Node 1 (node1)   |  |   Node 2 (node2)   |                 |   EchoClient (JUSTICIA)     |
|   localhost:8000   |  |   localhost:8001   |                 |                             |
|--------------------|  |--------------------|                 | - Descubrimiento dinamico   |
| - Echo             |  | - Echo             |   3. RPC gRPC   | - Balanceador Round-Robin   |
| - Joke             |  | - Joke             | <-------------- |   (AtomicInteger circular)  |
| - RockPaperScissors|  | - RockPaperScissors|   timeout 3s +  | - Failover automatico       |
| - Timer            |  | - Timer            |   reintento en  | - Pool ManagedChannel       |
| - TaskManager      |  | - TaskManager      |   siguiente nodo| - Menu interactivo y auto=1 |
| - RegistryAnswer   |  | - RegistryAnswer   |                 +-----------------------------+
+--------------------+  +--------------------+
```

### Flujo de una petición en modo distribuido (`-PregOn=true`)
1. Cada nodo (`Node.java`) levanta sus servicios gRPC en el puerto configurado (`8000`, `8001`, `8002`, etc.) y lanza el hilo `Register.java` para registrarse en el `Registry` (`localhost:9002`).
2. El `Registry` invoca `RegistryAnswerImpl.getServices` en el nodo para registrar automáticamente todos sus métodos gRPC expuestos (16 métodos en total).
3. Antes de cada llamada RPC, `EchoClient` consulta al `Registry` con `findServers(nombreMetodo)` para obtener las réplicas activas.
4. El balanceador ordena la lista de forma determinista y selecciona el siguiente nodo con **Round-Robin**.
5. La llamada se ejecuta con un **deadline de 3 segundos**. Si el nodo falla (`UNAVAILABLE`, `DEADLINE_EXCEEDED`, etc.), el cliente ejecuta **Failover automático** sobre el siguiente nodo disponible sin abortar la ejecución.

---

## 3. Servicios implementados

| Servicio | Archivo `.proto` | Clase Java | Métodos RPC y funcionalidad |
|---|---|---|---|
| **Echo** (base) | `services/echomessage.proto` *(intacto)* | `EchoImpl.java` | `parrot(ClientRequest) -> ServerResponse`: devuelve el mismo mensaje enviado por el cliente registrando qué nodo atendió la llamada. |
| **Joke** (base) | `services/joke.proto` *(intacto)* | `JokeImpl.java` | `getJoke(JokeReq) -> JokeRes` y `setJoke(JokeSetReq) -> JokeSetRes`: gestiona una pila sincronizada con 13 chistes en español por defecto y permite agregar chistes nuevos. |
| **RockPaperScissors** (implementado) | `services/rockpaperscissors.proto` *(intacto)* | `RockPaperScissorsImpl.java` | `play(PlayReq) -> PlayRes`: juega Piedra, Papel o Tijera contra jugada aleatoria del servidor (`ThreadLocalRandom`) y actualiza victorias/derrotas de forma thread-safe. `leaderboard(Empty) -> LeaderboardRes`: devuelve la clasificación ordenada por victorias, derrotas y nombre. |
| **Timer** (implementado) | `services/timer.proto` *(intacto)* | `TimerImpl.java` | `start`, `check`, `close` y `list`: cronómetros nombrados concurrentes (`ConcurrentHashMap` + `System.nanoTime()`), con errores controlados si un nombre ya está en uso o no existe. |
| **JusticiaTasks** (propio — Tarea 2) | `services/taskmanager.proto` *(nuevo)* | `TaskManagerImpl.java` | Gestor de tareas thread-safe (`ConcurrentHashMap` + `AtomicInteger`) con 4 tareas iniciales precargadas y 3 RPCs distintos (ver detalle abajo). |

### Detalle del servicio propio: `services.TaskManager` (`taskmanager.proto`)
Definido en `src/main/proto/services/taskmanager.proto` cumpliendo con los requisitos de diseño propio:
- **`addTask(AddTaskReq) -> AddTaskRes`**: recibe `title`, `category` y `priority`; valida el título, asigna un ID único con `AtomicInteger` y devuelve `isSuccess`, `id`, `message` y `error`.
- **`listTasks(ListTasksReq) -> ListTasksRes`**: recibe `filter` (`"ALL"`, `"PENDING"`, `"DONE"` o el nombre de una categoría como `"Gaming"`, `"Mascota"`, `"Universidad"`) y devuelve un campo `repeated TaskItem tasks` ordenado por ID.
- **`completeTask(CompleteTaskReq) -> CompleteTaskRes`**: recibe `id`, actualiza la tarea de forma atómica con `computeIfPresent` y devuelve la tarea actualizada (`TaskItem`) o un error controlado si el ID no existe.

Al iniciar cada nodo se precargan 4 tareas pendientes reales:
1. `"Subir de rango en Valorant"` (`Gaming` | `ALTA`)
2. `"Subir de rango en Rocket League"` (`Gaming` | `MEDIA`)
3. `"Comprar comida y limpiar arenero de mi gata Kitty"` (`Mascota` | `ALTA`)
4. `"Terminar proyecto final de Distribuidos"` (`Universidad` | `ALTA`)

---

## 4. Implementación de los criterios de la rúbrica

### C1 — Base gRPC y Robustez
- **Validación de entradas**: tanto en los servidores (`RockPaperScissorsImpl`, `TimerImpl`, `TaskManagerImpl`) como en el menú interactivo de `EchoClient`, se validan cadenas vacías, números inválidos, opciones fuera de rango y EOF sin lanzar excepciones no controladas.
- **Concurrencia segura**: los servicios utilizan `ConcurrentHashMap`, `AtomicInteger`, `putIfAbsent`, `computeIfPresent` y bloques sincronizados para soportar múltiples clientes concurrentes.
- **Gestión de recursos**: `EchoClient` mantiene un pool reutilizable `ConcurrentHashMap<String, ManagedChannel>` y cierra todos los canales en `finally` (`shutdown()`) mediante `shutdownNow().awaitTermination(...)` para no dejar hilos colgados. `Register` cierra igualmente su canal temporal tras registrarse.
- **Deadlines**: todas las llamadas gRPC (hacia nodos y hacia el Registry) configuran un límite de tiempo explícito para evitar bloqueos indefinidos.

### C2 — Registro y Descubrimiento Dinámico
- **Registro automático**: al arrancar un nodo con `-PregOn=true`, `Node.java` inicia `Register.java`, que envía su `Connection` (`uri`, `port`, `discoveryPort`, `protocol="Grpc"`, `name`) al `Registry`. El nodo expone `RegistryAnswerImpl` para responder `getServices` al Registry.
- **Consulta dinámica por petición**: antes de cada RPC, `EchoClient.discoverNodes(fullMethodName)` invoca `Registry.findServers` para obtener la lista viva de nodos que soportan ese método.
- **Resiliencia en el descubrimiento**:
  - Se ordenan y deduplican los destinos (`host:port`) mediante `TreeSet` para mantener consistencia en el balanceo.
  - Se incluye un reintento automático en `findServers` ante `Status.Code.UNKNOWN` para absorber de forma transparente una `ConcurrentModificationException` interna que `Registry.jar` puede disparar en `checkAlive()` al purgar un nodo recién caído.
  - Si el `Registry` queda temporalmente inalcanzable, el cliente recurre a la última lista conocida en caché (`lastKnownNodes`) o muestra un `[ERROR]` limpio sin colapsar.

### C3 — Balanceo de Carga Round-Robin
- Implementado en `EchoClient.executeOnCandidates(...)` mediante un contador atómico `AtomicInteger roundRobinIndex`.
- El nodo inicial de cada solicitud se calcula en orden circular con `Math.floorMod(roundRobinIndex.getAndIncrement(), candidates.size())`.
- Antes de ejecutar cada llamada, el cliente muestra la traza en consola:
  ```text
  [Round-Robin] Nodos disponibles: [localhost:8000, localhost:8001] -> Seleccionado: localhost:8000
  ```
- Cada nodo imprime en su terminal el prefijo `[nombre@host:puerto]` al atender cada petición, permitiendo comprobar visualmente el reparto equitativo entre réplicas.

### C4 — Detección y Tolerancia a Fallos
- **Timeout por llamada**: cada stub se invoca con `.withDeadlineAfter(3, TimeUnit.SECONDS)`.
- **Failover automático**: si el nodo seleccionado lanza `StatusRuntimeException` (`UNAVAILABLE`, `DEADLINE_EXCEEDED`, etc.), el bucle de reintentos recorre circularmente los nodos restantes de la lista:
  ```text
  [Failover] El nodo localhost:8000 no respondio (UNAVAILABLE). Reintentando automaticamente en localhost:8001...
  [OK] Respuesta recibida desde localhost:8001: Prueba Failover #1
  ```
- Si todos los nodos fallan, el cliente informa `[ERROR]` limpiamente y regresa al menú sin cerrarse.
- Incluye una prueba guiada en el menú (`[6] -> [2]`) que descubre los nodos activos, pausa para permitir detener un nodo manualmente (`Ctrl+C`) y dispara peticiones que evidencian el failover inmediato y la posterior actualización del `Registry`.

---

## 5. Instrucciones exactas de ejecución (Windows PowerShell)

> **Consejo para PowerShell 5.1:** si deseas asegurar que todas las tildes y signos `¿`/`¡` se muestren correctamente en consolas antiguas de Windows, ejecuta `chcp 65001` antes de correr el cliente.

### Compilación completa
Desde la raíz del proyecto (`ProyectoJusticia`):
```powershell
.\gradlew.bat clean build
```

### Modo 1: Distribuido con Registry y múltiples nodos (`-PregOn=true`)
Abre **4 terminales de PowerShell** en la raíz del proyecto:

- **Terminal 1 — Iniciar el Registry (puerto gRPC `9002`)**:
  ```powershell
  .\gradlew.bat runRegistry
  ```
  *(También disponible como `.\gradlew.bat runRegistryServer`.)*

- **Terminal 2 — Iniciar Nodo 1 (puerto `8000`)**:
  ```powershell
  .\gradlew.bat runNode -PnodeName=node1 -PservicePort=8000 -PregOn=true
  ```

- **Terminal 3 — Iniciar Nodo 2 (puerto `8001`)**:
  ```powershell
  .\gradlew.bat runNode -PnodeName=node2 -PservicePort=8001 -PregOn=true
  ```
  *(Opcional — puedes levantar un tercer nodo en otra terminal:)*
  ```powershell
  .\gradlew.bat runNode -PnodeName=node3 -PservicePort=8002 -PregOn=true
  ```

- **Terminal 4 — Cliente en modo interactivo**:
  ```powershell
  .\gradlew.bat runClient -PregOn=true --console=plain
  ```

- **Terminal 4 — Cliente en modo automático (`-Pauto=1`) con Round-Robin**:
  ```powershell
  .\gradlew.bat runClient -PregOn=true -Pauto=1 --console=plain
  ```

### Modo 2: Directo sin Registry (`-PregOn=false`)
Abre **2 terminales de PowerShell**:

- **Terminal 1 — Nodo en modo local sin registro**:
  ```powershell
  .\gradlew.bat runNode -PnodeName=nodeLocal -PservicePort=8000 -PregOn=false
  ```

- **Terminal 2 — Cliente interactivo directo**:
  ```powershell
  .\gradlew.bat runClient -PservicePort=8000 -PregOn=false --console=plain
  ```

- **Terminal 2 — Cliente automático (`-Pauto=1`) directo**:
  ```powershell
  .\gradlew.bat runClient -PservicePort=8000 -PregOn=false -Pauto=1 --console=plain
  ```

### Parámetros Gradle soportados
| Parámetro | Valor por defecto | Descripción |
|---|---|---|
| `-PregOn` | `true` | Activa (`true`) o desactiva (`false`) el uso del Registry. |
| `-Pauto` | `0` | `0` abre el menú interactivo; `1` ejecuta la batería automática sin teclado. |
| `-PserviceHost` | `localhost` | Host donde escucha el nodo de servicios. |
| `-PservicePort` | `8000` | Puerto gRPC del nodo de servicios. |
| `-PnodeName` | `test` | Nombre identificador del nodo al registrarse. |
| `-PregistryHost` | `localhost` | Host del servidor Registry. |
| `-PgrpcPort` | `9002` | Puerto gRPC del servidor Registry. |
| `-Pmessage` | `Hello you` | Mensaje por defecto usado por el servicio `Echo`. |

---

## 6. Guía de uso del menú interactivo (`JUSTICIA gRPC`)

Al ejecutar `runClient` con `-Pauto=0` (por defecto), se despliega el menú principal con recuadros ASCII y etiquetas estructuradas (`[OK]`, `[Round-Robin]`, `[Failover]`, `[Registry]`, `[ERROR]`):

```text
+------------------------------------------------------+
|                JUSTICIA gRPC - CLIENTE               |
+------------------------------------------------------+
| [1] Echo                                             |
| [2] Chistes                                          |
| [3] Piedra, Papel o Tijera                           |
| [4] Temporizador                                     |
| [5] JusticiaTasks (Gestor de Tareas)                 |
| [6] Balanceo Round-Robin y Tolerancia a Fallos       |
| [0] Salir                                            |
+------------------------------------------------------+
```

- **`[1] Echo`**: solicita un texto y lo envía a `services.Echo/parrot`.
- **`[2] Chistes`**: permite pedir `N` chistes en español (`getJoke`) o agregar un chiste nuevo (`setJoke`).
- **`[3] Piedra, Papel o Tijera`**: permite jugar una ronda indicando nombre y jugada (`Piedra`, `Papel` o `Tijera`) o consultar la tabla de posiciones (`leaderboard`).
- **`[4] Temporizador`**: permite iniciar (`start`), consultar tiempo transcurrido (`check`), cerrar (`close`) o listar (`list`) temporizadores activos.
- **`[5] JusticiaTasks (Gestor de Tareas)`**:
  - `[1]` Agregar tarea indicando título, categoría y prioridad (`ALTA`, `MEDIA`, `BAJA`).
  - `[2]` Listar tareas usando filtros: `ALL`, `PENDING`, `DONE` o una categoría específica (ej. `Gaming`, `Mascota`, `Universidad`).
  - `[3]` Marcar una tarea como completada por su ID.
- **`[6] Balanceo Round-Robin y Tolerancia a Fallos`**:
  - `[1]` **Ráfaga Round-Robin**: envía 6 peticiones seguidas a `Echo/parrot` mostrando la alternancia entre todos los nodos activos (`8000 -> 8001 -> ...`).
  - `[2]` **Prueba guiada de Failover**: descubre los nodos activos, pausa para que detengas un nodo con `Ctrl+C`, y al presionar `Enter` demuestra el reintento automático `[Failover]` en el nodo sobreviviente y la actualización posterior del `Registry`.
  - `[3]` **Consultar Registry**: imprime todos los métodos gRPC registrados actualmente.
- **`[0] Salir`**: cierra ordenadamente el pool de canales `ManagedChannel` y finaliza el cliente.

---

## 7. Estructura principal del proyecto

```text
ProyectoJusticia/
├── build.gradle
├── settings.gradle
├── gradlew / gradlew.bat
├── lib/
│   └── Registry.jar
├── media/
│   └── video_link.txt
└── src/main/
    ├── proto/
    │   ├── request.proto                  (original intacto)
    │   ├── response.proto                 (original intacto)
    │   └── services/
    │       ├── echomessage.proto          (original intacto)
    │       ├── hometowns.proto            (original intacto)
    │       ├── joke.proto                 (original intacto)
    │       ├── registry.proto             (original intacto)
    │       ├── rockpaperscissors.proto    (original intacto)
    │       ├── timer.proto                (original intacto)
    │       ├── weather.proto              (original intacto)
    │       └── taskmanager.proto          (servicio propio JusticiaTasks)
    └── java/examples/grpcClient/
        ├── Node.java
        ├── Register.java
        ├── RegistryAnswerImpl.java
        ├── EchoImpl.java
        ├── JokeImpl.java
        ├── RockPaperScissorsImpl.java
        ├── TimerImpl.java
        ├── TaskManagerImpl.java
        └── EchoClient.java
```

---

## 8. Video Demostrativo (Screencast)

Enlace al video demostrativo en YouTube (arquitectura, servicios implementados, descubrimiento dinámico con Registry, balanceo Round-Robin y tolerancia a fallos en vivo):

- **YouTube**: [https://youtu.be/ex93CKD3JMQ]
- También referenciado en `media/video_link.txt`.
