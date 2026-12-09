package example.grpcclient;

import com.google.protobuf.Empty;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import service.*;

public class EchoClient {

  private static final long RPC_TIMEOUT_SECONDS = 3L;

  // Constantes vacias para mantener salida limpia en PowerShell clasico de Windows 10
  private static final String RESET = "";
  private static final String BOLD = "";
  private static final String RED = "";
  private static final String GREEN = "";
  private static final String YELLOW = "";
  private static final String CYAN = "";

  private static final int BOX_WIDTH = 54;

  private final boolean regOn;
  private final String directTarget;
  private final ManagedChannel regChannel;
  private final RegistryGrpc.RegistryBlockingStub registryStub;

  // Pool de canales reutilizables por destino "host:port" para evitar fugas de hilos
  private final Map<String, ManagedChannel> channelPool = new ConcurrentHashMap<>();
  // Respaldo de ultimos nodos conocidos por metodo en caso de fallo temporal del Registry
  private final Map<String, List<String>> lastKnownNodes = new ConcurrentHashMap<>();
  // Indice circular para el balanceo de carga Round-Robin
  private final AtomicInteger roundRobinIndex = new AtomicInteger(0);

  @FunctionalInterface
  private interface RpcCall<T> {
    T execute(ManagedChannel channel) throws StatusRuntimeException;
  }

  private static class RpcResult<T> {
    final String node;
    final T response;

    RpcResult(String node, T response) {
      this.node = node;
      this.response = response;
    }
  }

  public EchoClient(String host, int port, String regHost, int regPort, boolean regOn) {
    this.regOn = regOn;
    this.directTarget = host + ":" + port;
    if (regOn) {
      this.regChannel = ManagedChannelBuilder.forTarget(regHost + ":" + regPort)
          .usePlaintext()
          .build();
      this.registryStub = RegistryGrpc.newBlockingStub(regChannel);
    } else {
      this.regChannel = null;
      this.registryStub = null;
    }
  }

  private void printOk(String text) {
    System.out.println(GREEN + "[OK]" + RESET + " " + text);
  }

  private void printError(String text) {
    System.out.println(RED + "[ERROR]" + RESET + " " + text);
  }

  private void printRoundRobin(String text) {
    System.out.println(YELLOW + "[Round-Robin]" + RESET + " " + text);
  }

  private void printFailover(String text) {
    System.out.println(YELLOW + BOLD + "[Failover]" + RESET + " " + text);
  }

  private void printRegistry(String text) {
    System.out.println(CYAN + "[Registry]" + RESET + " " + text);
  }

  private void printRpc(String text) {
    System.out.println(CYAN + "[RPC]" + RESET + " " + text);
  }

  private void printBox(String title, String... lines) {
    String border = "+" + "-".repeat(BOX_WIDTH) + "+";
    System.out.println();
    System.out.println(CYAN + border + RESET);
    System.out.println(CYAN + "|" + RESET + BOLD + CYAN + centerText(title, BOX_WIDTH) + RESET + CYAN + "|" + RESET);
    System.out.println(CYAN + border + RESET);
    for (String line : lines) {
      System.out.println(CYAN + "|" + RESET + " " + padRight(line, BOX_WIDTH - 2) + " " + CYAN + "|" + RESET);
    }
    System.out.println(CYAN + border + RESET);
  }

  private void printSection(String title) {
    System.out.println("\n" + CYAN + BOLD + "--- " + title + " ---" + RESET);
  }

  private String centerText(String text, int width) {
    if (text.length() >= width) {
      return text.substring(0, width);
    }
    int left = (width - text.length()) / 2;
    int right = width - text.length() - left;
    return " ".repeat(left) + text + " ".repeat(right);
  }

  private String padRight(String text, int width) {
    if (text.length() >= width) {
      return text.substring(0, width);
    }
    return text + " ".repeat(width - text.length());
  }

  private ManagedChannel getOrCreateChannel(String target) {
    return channelPool.computeIfAbsent(target, t ->
        ManagedChannelBuilder.forTarget(t).usePlaintext().build());
  }

  public void shutdown() {
    for (ManagedChannel ch : channelPool.values()) {
      shutdownChannel(ch);
    }
    channelPool.clear();
    if (regChannel != null) {
      shutdownChannel(regChannel);
    }
  }

  private void shutdownChannel(ManagedChannel ch) {
    try {
      ch.shutdownNow().awaitTermination(5, TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  // Consulta dinamicamente al Registry y devuelve una lista ordenada de nodos "host:port"
  private List<String> discoverNodes(String fullMethodName) {
    FindServersReq req = FindServersReq.newBuilder().setServiceName(fullMethodName).build();
    ServerListRes response = null;
    StatusRuntimeException lastException = null;

    // Se permiten hasta 2 intentos porque Registry.jar puede lanzar UNKNOWN al depurar un nodo caido en checkAlive()
    for (int attempt = 1; attempt <= 2; attempt++) {
      try {
        response = registryStub
            .withDeadlineAfter(RPC_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .findServers(req);
        lastException = null;
        break;
      } catch (StatusRuntimeException e) {
        lastException = e;
        if (attempt == 1 && e.getStatus().getCode() == Status.Code.UNKNOWN) {
          printRegistry("Cambio detectado en nodos activos, reconsultando Registry...");
          continue;
        }
        break;
      }
    }

    if (lastException != null) {
      List<String> cached = lastKnownNodes.get(fullMethodName);
      if (cached != null && !cached.isEmpty()) {
        printRegistry("No se pudo contactar al Registry ("
            + lastException.getStatus().getCode() + "). Usando ultima lista conocida: " + cached);
        return cached;
      }
      printError("Registry no disponible ("
          + lastException.getStatus().getCode() + "): " + lastException.getMessage());
      return Collections.emptyList();
    }

    if (response == null || !response.getIsSuccess() || response.getConnectionsCount() == 0) {
      String detail = (response != null && !response.getError().isEmpty())
          ? response.getError()
          : "sin nodos registrados";
      printRegistry("Sin nodos disponibles para " + fullMethodName + " (" + detail + ").");
      return Collections.emptyList();
    }

    // TreeSet elimina duplicados y ordena de forma determinista para que Round-Robin sea predecible
    Set<String> sortedTargets = new TreeSet<>();
    for (Connection conn : response.getConnectionsList()) {
      sortedTargets.add(conn.getUri() + ":" + conn.getPort());
    }

    List<String> nodes = new ArrayList<>(sortedTargets);
    lastKnownNodes.put(fullMethodName, nodes);
    return nodes;
  }

  private <T> RpcResult<T> executeWithLoadBalancing(String fullMethodName, RpcCall<T> call) {
    if (!regOn) {
      return executeDirect(fullMethodName, call);
    }

    List<String> candidates = discoverNodes(fullMethodName);
    if (candidates.isEmpty()) {
      return null;
    }
    return executeOnCandidates(fullMethodName, candidates, call);
  }

  private <T> RpcResult<T> executeDirect(String fullMethodName, RpcCall<T> call) {
    try {
      T response = call.execute(getOrCreateChannel(directTarget));
      return new RpcResult<>(directTarget, response);
    } catch (StatusRuntimeException e) {
      printError("El nodo " + directTarget + " no respondio en "
          + fullMethodName + " (" + e.getStatus().getCode() + ").");
      return null;
    } catch (Exception e) {
      printError("Fallo en " + fullMethodName + ": " + e.getMessage());
      return null;
    }
  }

  // Selecciona el nodo por Round-Robin y reintenta en los demas si alguno falla (Failover)
  private <T> RpcResult<T> executeOnCandidates(String fullMethodName, List<String> candidates, RpcCall<T> call) {
    int count = candidates.size();
    int startIdx = Math.floorMod(roundRobinIndex.getAndIncrement(), count);
    String primary = candidates.get(startIdx);

    printRoundRobin("Nodos disponibles: " + candidates + " -> Seleccionado: " + primary);

    for (int attempt = 0; attempt < count; attempt++) {
      int idx = (startIdx + attempt) % count;
      String target = candidates.get(idx);
      try {
        T response = call.execute(getOrCreateChannel(target));
        return new RpcResult<>(target, response);
      } catch (StatusRuntimeException e) {
        Status.Code code = e.getStatus().getCode();
        if (attempt + 1 < count) {
          String nextTarget = candidates.get((startIdx + attempt + 1) % count);
          printFailover("El nodo " + target + " no respondio (" + code
              + "). Reintentando automaticamente en " + nextTarget + "...");
        } else {
          printError("El nodo " + target + " no respondio (" + code
              + "). Todos los nodos fallaron para " + fullMethodName + ".");
        }
      } catch (Exception e) {
        printError("Error inesperado en " + target + ": " + e.getMessage());
        break;
      }
    }
    return null;
  }

  public void askServerToParrot(String message) {
    printRpc("services.Echo/parrot | Enviado: message=\"" + message + "\"");
    ClientRequest request = ClientRequest.newBuilder().setMessage(message).build();
    RpcResult<ServerResponse> result = executeWithLoadBalancing("services.Echo/parrot", ch ->
        EchoGrpc.newBlockingStub(ch)
            .withDeadlineAfter(RPC_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .parrot(request));
    if (result != null) {
      printOk("Respuesta (desde " + result.node + "): " + result.response.getMessage());
    }
  }

  public void askForJokes(int num) {
    printRpc("services.Joke/getJoke | Enviado: number=" + num);
    JokeReq request = JokeReq.newBuilder().setNumber(num).build();
    RpcResult<JokeRes> result = executeWithLoadBalancing("services.Joke/getJoke", ch ->
        JokeGrpc.newBlockingStub(ch)
            .withDeadlineAfter(RPC_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .getJoke(request));
    if (result != null) {
      printOk("Chistes recibidos desde " + result.node + " (" + result.response.getJokeCount() + "):");
      for (String joke : result.response.getJokeList()) {
        System.out.println("  - " + joke);
      }
    }
  }

  public void setJoke(String joke) {
    printRpc("services.Joke/setJoke | Enviado: joke=\"" + joke + "\"");
    JokeSetReq request = JokeSetReq.newBuilder().setJoke(joke).build();
    RpcResult<JokeSetRes> result = executeWithLoadBalancing("services.Joke/setJoke", ch ->
        JokeGrpc.newBlockingStub(ch)
            .withDeadlineAfter(RPC_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .setJoke(request));
    if (result != null) {
      if (result.response.getOk()) {
        printOk("Chiste guardado en " + result.node + ".");
      } else {
        printError("No se pudo guardar el chiste: " + result.response.getMessage());
      }
    }
  }

  public void playRps(String playerName, PlayReq.Played move) {
    printRpc("services.RockPaperScissors/play | Enviado: name=\"" + playerName + "\", play=" + move);
    PlayReq request = PlayReq.newBuilder().setName(playerName).setPlay(move).build();
    RpcResult<PlayRes> result = executeWithLoadBalancing("services.RockPaperScissors/play", ch ->
        RockPaperScissorsGrpc.newBlockingStub(ch)
            .withDeadlineAfter(RPC_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .play(request));
    if (result != null) {
      if (result.response.getIsSuccess()) {
        printOk("Resultado desde " + result.node + " (win=" + result.response.getWin() + "): "
            + result.response.getMessage());
      } else {
        printError(result.response.getError());
      }
    }
  }

  public void showLeaderboard() {
    printRpc("services.RockPaperScissors/leaderboard | Enviado: Empty");
    RpcResult<LeaderboardRes> result = executeWithLoadBalancing("services.RockPaperScissors/leaderboard", ch ->
        RockPaperScissorsGrpc.newBlockingStub(ch)
            .withDeadlineAfter(RPC_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .leaderboard(Empty.getDefaultInstance()));
    if (result != null) {
      if (!result.response.getIsSuccess()) {
        printError(result.response.getError());
        return;
      }
      if (result.response.getLeaderboardCount() == 0) {
        printOk("Tabla de posiciones vacia en " + result.node + ".");
        return;
      }
      printOk("Tabla de posiciones (desde " + result.node + "):");
      for (LeaderboardEntry entry : result.response.getLeaderboardList()) {
        System.out.printf("  #%d %s | Ganadas: %d | Perdidas: %d%n",
            entry.getRank(), entry.getName(), entry.getWins(), entry.getLost());
      }
    }
  }

  public void startTimer(String name) {
    printRpc("services.Timer/start | Enviado: name=\"" + name + "\"");
    TimerRequest request = TimerRequest.newBuilder().setName(name).build();
    RpcResult<TimerResponse> result = executeWithLoadBalancing("services.Timer/start", ch ->
        TimerGrpc.newBlockingStub(ch)
            .withDeadlineAfter(RPC_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .start(request));
    if (result != null) {
      if (result.response.getIsSuccess()) {
        printOk(String.format("Temporizador '%s' iniciado en %s (%.2fs)",
            result.response.getTimer().getName(), result.node, result.response.getTimer().getSecondsPassed()));
      } else {
        printError(result.response.getError());
      }
    }
  }

  public void checkTimer(String name) {
    printRpc("services.Timer/check | Enviado: name=\"" + name + "\"");
    TimerRequest request = TimerRequest.newBuilder().setName(name).build();
    RpcResult<TimerResponse> result = executeWithLoadBalancing("services.Timer/check", ch ->
        TimerGrpc.newBlockingStub(ch)
            .withDeadlineAfter(RPC_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .check(request));
    if (result != null) {
      if (result.response.getIsSuccess()) {
        printOk(String.format("Temporizador '%s' (en %s): %.2f segundos transcurridos",
            result.response.getTimer().getName(), result.node, result.response.getTimer().getSecondsPassed()));
      } else {
        printError(result.response.getError());
      }
    }
  }

  public void closeTimer(String name) {
    printRpc("services.Timer/close | Enviado: name=\"" + name + "\"");
    TimerRequest request = TimerRequest.newBuilder().setName(name).build();
    RpcResult<TimerResponse> result = executeWithLoadBalancing("services.Timer/close", ch ->
        TimerGrpc.newBlockingStub(ch)
            .withDeadlineAfter(RPC_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .close(request));
    if (result != null) {
      if (result.response.getIsSuccess()) {
        printOk(String.format("Temporizador '%s' cerrado en %s (%.2f segundos)",
            result.response.getTimer().getName(), result.node, result.response.getTimer().getSecondsPassed()));
      } else {
        printError(result.response.getError());
      }
    }
  }

  public void listTimers() {
    printRpc("services.Timer/list | Enviado: Empty");
    RpcResult<TimerList> result = executeWithLoadBalancing("services.Timer/list", ch ->
        TimerGrpc.newBlockingStub(ch)
            .withDeadlineAfter(RPC_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .list(Empty.getDefaultInstance()));
    if (result != null) {
      if (result.response.getTimersCount() == 0) {
        printOk("No hay temporizadores activos en " + result.node + ".");
        return;
      }
      printOk("Temporizadores activos en " + result.node + " (" + result.response.getTimersCount() + "):");
      for (Time t : result.response.getTimersList()) {
        System.out.printf("  - %s: %.2fs%n", t.getName(), t.getSecondsPassed());
      }
    }
  }

  public int addTask(String title, String category, String priority) {
    printRpc("services.TaskManager/addTask | Enviado: title=\"" + title
        + "\", category=\"" + category + "\", priority=\"" + priority + "\"");
    AddTaskReq request = AddTaskReq.newBuilder()
        .setTitle(title)
        .setCategory(category)
        .setPriority(priority)
        .build();
    RpcResult<AddTaskRes> result = executeWithLoadBalancing("services.TaskManager/addTask", ch ->
        TaskManagerGrpc.newBlockingStub(ch)
            .withDeadlineAfter(RPC_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .addTask(request));
    if (result != null) {
      if (result.response.getIsSuccess()) {
        printOk("ID=" + result.response.getId() + " (en " + result.node + ") | "
            + result.response.getMessage());
        return result.response.getId();
      } else {
        printError(result.response.getError());
      }
    }
    return -1;
  }

  public void listTasks(String filter) {
    printRpc("services.TaskManager/listTasks | Enviado: filter=\"" + filter + "\"");
    ListTasksReq request = ListTasksReq.newBuilder().setFilter(filter).build();
    RpcResult<ListTasksRes> result = executeWithLoadBalancing("services.TaskManager/listTasks", ch ->
        TaskManagerGrpc.newBlockingStub(ch)
            .withDeadlineAfter(RPC_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .listTasks(request));
    if (result != null) {
      if (!result.response.getIsSuccess()) {
        printError(result.response.getError());
        return;
      }
      if (result.response.getTasksCount() == 0) {
        printOk("Sin tareas en " + result.node + " para el filtro '" + filter + "'.");
        return;
      }
      printOk("Tareas encontradas en " + result.node + " (" + result.response.getTasksCount() + "):");
      for (TaskItem task : result.response.getTasksList()) {
        String estado = task.getCompleted()
            ? GREEN + "COMPLETADA" + RESET
            : YELLOW + "PENDIENTE" + RESET;
        System.out.printf("  [#%d] [%s] %s (Categoria: %s | Prioridad: %s)%n",
            task.getId(), estado, task.getTitle(), task.getCategory(), task.getPriority());
      }
    }
  }

  public void completeTask(int id) {
    printRpc("services.TaskManager/completeTask | Enviado: id=" + id);
    CompleteTaskReq request = CompleteTaskReq.newBuilder().setId(id).build();
    RpcResult<CompleteTaskRes> result = executeWithLoadBalancing("services.TaskManager/completeTask", ch ->
        TaskManagerGrpc.newBlockingStub(ch)
            .withDeadlineAfter(RPC_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .completeTask(request));
    if (result != null) {
      if (result.response.getIsSuccess()) {
        printOk(result.response.getMessage() + " (en " + result.node
            + ") -> \"" + result.response.getTask().getTitle() + "\"");
      } else {
        printError(result.response.getError());
      }
    }
  }

  public void getServices() {
    if (!regOn) {
      printRegistry("Modo sin Registry (-PregOn=false).");
      return;
    }
    printRegistry("Consultando servicios registrados...");
    GetServicesReq request = GetServicesReq.newBuilder().build();
    for (int attempt = 1; attempt <= 2; attempt++) {
      try {
        ServicesListRes response = registryStub
            .withDeadlineAfter(RPC_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .getServices(request);
        if (response.getIsSuccess()) {
          Set<String> unique = new TreeSet<>(response.getServicesList());
          printOk("Metodos registrados en Registry (" + unique.size() + "):");
          for (String s : unique) {
            System.out.println("  - " + s);
          }
        } else {
          printError(response.getError());
        }
        return;
      } catch (StatusRuntimeException e) {
        if (attempt == 1 && e.getStatus().getCode() == Status.Code.UNKNOWN) {
          continue;
        }
        printError("No se pudo consultar Registry/getServices ("
            + e.getStatus().getCode() + "): " + e.getMessage());
        return;
      }
    }
  }

  public void runRoundRobinBurst(int requests) {
    printSection("Rafaga Round-Robin (" + requests + " peticiones a Echo/parrot)");
    for (int i = 1; i <= requests; i++) {
      askServerToParrot("Solicitud Round-Robin #" + i);
    }
  }

  // Demostracion guiada de Failover: descubre nodos primero, pausa para apagar uno y envia peticiones con reintento
  private void runGuidedFailoverDemo(BufferedReader reader) throws IOException {
    if (!regOn) {
      printError("Esta prueba requiere ejecutar el cliente con -PregOn=true y al menos 2 nodos.");
      return;
    }

    List<String> discovered = discoverNodes("services.Echo/parrot");
    if (discovered.size() < 2) {
      printError("Se necesitan al menos 2 nodos activos para demostrar Failover. Actuales: " + discovered);
      return;
    }

    System.out.println();
    printRegistry("Nodos descubiertos antes de la caida: " + discovered);
    System.out.println(YELLOW + "Apaga uno de los nodos ahora (por ejemplo "
        + discovered.get(0) + " con Ctrl+C)" + RESET);
    String enter = readLineSafe(reader, "Presiona Enter cuando el nodo este apagado para probar el Failover...");
    if (enter == null) {
      return;
    }

    // Enviamos tantas peticiones como nodos habia para garantizar que se intente el nodo caido y ocurra el failover
    for (int i = 1; i <= discovered.size(); i++) {
      final int reqNum = i;
      System.out.println();
      printRpc("services.Echo/parrot (Failover #" + reqNum + ")");
      ClientRequest request = ClientRequest.newBuilder()
          .setMessage("Prueba Failover #" + reqNum)
          .build();
      RpcResult<ServerResponse> result = executeOnCandidates("services.Echo/parrot", discovered, ch ->
          EchoGrpc.newBlockingStub(ch)
              .withDeadlineAfter(RPC_TIMEOUT_SECONDS, TimeUnit.SECONDS)
              .parrot(request));
      if (result != null) {
        printOk("Respuesta recibida desde " + result.node + ": " + result.response.getMessage());
      }
    }

    System.out.println();
    printRegistry("Reconsultando Registry para confirmar actualizacion de nodos vivos...");
    List<String> remaining = discoverNodes("services.Echo/parrot");
    printRegistry("Nodos activos restantes: " + remaining);
  }

  public void runAutoMode(String message) {
    printBox("JUSTICIA gRPC - MODO AUTOMATICO (-Pauto=1)",
        "Modo Registry: " + (regOn ? "ACTIVO (Round-Robin + Failover)" : "DESACTIVADO (Directo)"));

    if (regOn) {
      getServices();
      runRoundRobinBurst(6);
    } else {
      printSection("[1] Servicio Echo");
      askServerToParrot(message);
    }

    printSection("[2] Servicio Joke");
    askForJokes(2);
    setJoke("Por que los programadores prefieren el modo oscuro? Porque la luz atrae bugs.");
    askForJokes(2);

    printSection("[3] Servicio RockPaperScissors");
    playRps("Justin", PlayReq.Played.ROCK);
    playRps("Justin", PlayReq.Played.PAPER);
    playRps("Justin", PlayReq.Played.SCISSORS);
    showLeaderboard();

    printSection("[4] Servicio Timer");
    startTimer("partida_valorant");
    startTimer("entrenamiento");
    if (!regOn) {
      startTimer("partida_valorant");
    }
    try {
      Thread.sleep(500);
    } catch (InterruptedException ignored) {
      Thread.currentThread().interrupt();
    }
    checkTimer("partida_valorant");
    listTimers();
    closeTimer("entrenamiento");
    if (!regOn) {
      checkTimer("entrenamiento");
    }

    printSection("[5] Servicio JusticiaTasks (TaskManager)");
    listTasks("ALL");
    addTask("Grabar video demostrativo de Distribuidos", "Universidad", "ALTA");
    listTasks("Gaming");
    completeTask(3);
    completeTask(999);
    listTasks("ALL");
    listTasks("DONE");

    System.out.println();
    printBox("BATERIA AUTOMATICA FINALIZADA",
        "[OK] Todas las pruebas se ejecutaron correctamente.");
  }

  public void runInteractiveMenu() throws IOException {
    BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));

    if (regOn) {
      printRegistry("Modo con Registry activo (Round-Robin + Failover habilitados).");
      getServices();
    }

    boolean running = true;
    while (running) {
      printBox("JUSTICIA gRPC - CLIENTE",
          "[1] Echo",
          "[2] Chistes",
          "[3] Piedra, Papel o Tijera",
          "[4] Temporizador",
          "[5] JusticiaTasks (Gestor de Tareas)",
          "[6] Balanceo Round-Robin y Tolerancia a Fallos",
          "[0] Salir");

      String option = readLineSafe(reader, "Selecciona una opcion: ");
      if (option == null) {
        break;
      }

      switch (option) {
        case "1":
          handleEchoMenu(reader);
          break;
        case "2":
          handleJokeMenu(reader);
          break;
        case "3":
          handleRpsMenu(reader);
          break;
        case "4":
          handleTimerMenu(reader);
          break;
        case "5":
          handleTaskMenu(reader);
          break;
        case "6":
          handleLoadBalancingMenu(reader);
          break;
        case "0":
          printOk("Cerrando cliente JUSTICIA gRPC.");
          running = false;
          break;
        default:
          printError("Opcion invalida. Elige un numero del 0 al 6.");
          break;
      }
    }
  }

  private void handleLoadBalancingMenu(BufferedReader reader) throws IOException {
    printBox("ROUND-ROBIN Y TOLERANCIA A FALLOS",
        "[1] Enviar rafaga de 6 peticiones Echo (Round-Robin)",
        "[2] Prueba guiada de Failover (caida en vivo)",
        "[3] Consultar servicios registrados en Registry");
    String sub = readLineSafe(reader, "Opcion: ");
    if ("1".equals(sub)) {
      runRoundRobinBurst(6);
    } else if ("2".equals(sub)) {
      runGuidedFailoverDemo(reader);
    } else if ("3".equals(sub)) {
      getServices();
    } else {
      printError("Subopcion invalida.");
    }
  }

  private void handleEchoMenu(BufferedReader reader) throws IOException {
    printBox("SERVICIO ECHO",
        "Envia un mensaje para recibir eco del nodo.");
    String msg = readLineSafe(reader, "Mensaje a enviar: ");
    if (msg == null || msg.isEmpty()) {
      printError("El mensaje no puede estar vacio.");
      return;
    }
    askServerToParrot(msg);
  }

  private void handleJokeMenu(BufferedReader reader) throws IOException {
    printBox("SERVICIO CHISTES",
        "[1] Pedir chistes",
        "[2] Agregar un chiste nuevo");
    String sub = readLineSafe(reader, "Opcion: ");
    if ("1".equals(sub)) {
      Integer num = readPositiveInt(reader, "Cuantos chistes quieres? ");
      if (num != null) {
        askForJokes(num);
      }
    } else if ("2".equals(sub)) {
      String joke = readLineSafe(reader, "Escribe el chiste: ");
      if (joke == null || joke.isEmpty()) {
        printError("El chiste no puede estar vacio.");
      } else {
        setJoke(joke);
      }
    } else {
      printError("Subopcion invalida.");
    }
  }

  private void handleRpsMenu(BufferedReader reader) throws IOException {
    printBox("PIEDRA, PAPEL O TIJERA",
        "[1] Jugar una ronda contra el servidor",
        "[2] Ver tabla de posiciones");
    String sub = readLineSafe(reader, "Opcion: ");
    if ("1".equals(sub)) {
      String name = readLineSafe(reader, "Nombre del jugador: ");
      if (name == null || name.isEmpty()) {
        printError("Debes ingresar un nombre.");
        return;
      }
      System.out.println("Elige jugada: [1] Piedra  [2] Papel  [3] Tijera");
      String moveOpt = readLineSafe(reader, "Jugada: ");
      PlayReq.Played move;
      if ("1".equals(moveOpt)) {
        move = PlayReq.Played.ROCK;
      } else if ("2".equals(moveOpt)) {
        move = PlayReq.Played.PAPER;
      } else if ("3".equals(moveOpt)) {
        move = PlayReq.Played.SCISSORS;
      } else {
        printError("Jugada invalida. Usa 1, 2 o 3.");
        return;
      }
      playRps(name, move);
    } else if ("2".equals(sub)) {
      showLeaderboard();
    } else {
      printError("Subopcion invalida.");
    }
  }

  private void handleTimerMenu(BufferedReader reader) throws IOException {
    printBox("SERVICIO TEMPORIZADOR",
        "[1] Iniciar temporizador",
        "[2] Consultar temporizador",
        "[3] Cerrar temporizador",
        "[4] Listar temporizadores activos");
    String sub = readLineSafe(reader, "Opcion: ");
    if ("1".equals(sub)) {
      String name = readLineSafe(reader, "Nombre del temporizador: ");
      if (name != null) {
        startTimer(name);
      }
    } else if ("2".equals(sub)) {
      String name = readLineSafe(reader, "Nombre del temporizador: ");
      if (name != null) {
        checkTimer(name);
      }
    } else if ("3".equals(sub)) {
      String name = readLineSafe(reader, "Nombre del temporizador: ");
      if (name != null) {
        closeTimer(name);
      }
    } else if ("4".equals(sub)) {
      listTimers();
    } else {
      printError("Subopcion invalida.");
    }
  }

  private void handleTaskMenu(BufferedReader reader) throws IOException {
    printBox("JUSTICIATASKS - GESTOR DE TAREAS",
        "[1] Agregar tarea",
        "[2] Listar tareas (ALL, PENDING, DONE o categoria)",
        "[3] Completar tarea por ID");
    String sub = readLineSafe(reader, "Opcion: ");
    if ("1".equals(sub)) {
      String title = readLineSafe(reader, "Titulo de la tarea: ");
      String category = readLineSafe(reader, "Categoria (ej. Gaming, Universidad, Mascota): ");
      String priority = readLineSafe(reader, "Prioridad (ALTA, MEDIA, BAJA): ");
      if (title != null && category != null && priority != null) {
        addTask(title, category, priority);
      }
    } else if ("2".equals(sub)) {
      String filter = readLineSafe(reader, "Filtro (ALL, PENDING, DONE o nombre de categoria): ");
      if (filter != null) {
        listTasks(filter.isEmpty() ? "ALL" : filter);
      }
    } else if ("3".equals(sub)) {
      Integer id = readPositiveInt(reader, "ID de la tarea a completar: ");
      if (id != null) {
        completeTask(id);
      }
    } else {
      printError("Subopcion invalida.");
    }
  }

  private String readLineSafe(BufferedReader reader, String prompt) throws IOException {
    System.out.print(BOLD + prompt + RESET);
    String line = reader.readLine();
    return line == null ? null : line.trim();
  }

  private Integer readPositiveInt(BufferedReader reader, String prompt) throws IOException {
    String raw = readLineSafe(reader, prompt);
    if (raw == null || raw.isEmpty()) {
      printError("Entrada vacia.");
      return null;
    }
    try {
      int value = Integer.parseInt(raw);
      if (value <= 0) {
        printError("Ingresa un numero entero mayor a 0.");
        return null;
      }
      return value;
    } catch (NumberFormatException e) {
      printError("Debes ingresar un numero entero valido.");
      return null;
    }
  }

  public static void main(String[] args) throws Exception {
    if (args.length != 6 && args.length != 7) {
      System.out.println(
          "Argumentos esperados: <host> <port> <regHost> <regPort> <message> <regOn> [auto]");
      System.exit(1);
    }

    int port = 8000;
    int regPort = 9002;
    String host = args[0];
    String regHost = args[2];
    String message = args[4];
    boolean regOn = "true".equalsIgnoreCase(args[5]);
    boolean autoMode = args.length == 7
        && ("1".equals(args[6]) || "true".equalsIgnoreCase(args[6]));

    try {
      port = Integer.parseInt(args[1]);
      regPort = Integer.parseInt(args[3]);
    } catch (NumberFormatException nfe) {
      System.out.println(RED + "[ERROR]" + RESET + " Los puertos deben ser numeros enteros.");
      System.exit(2);
    }

    EchoClient client = new EchoClient(host, port, regHost, regPort, regOn);
    try {
      if (autoMode) {
        client.runAutoMode(message);
      } else {
        client.runInteractiveMenu();
      }
    } finally {
      client.shutdown();
    }
  }
}
