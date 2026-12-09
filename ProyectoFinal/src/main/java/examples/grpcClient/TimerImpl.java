package example.grpcclient;

import com.google.protobuf.Empty;
import io.grpc.stub.StreamObserver;
import java.util.Comparator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import service.Time;
import service.TimerGrpc;
import service.TimerList;
import service.TimerRequest;
import service.TimerResponse;

class TimerImpl extends TimerGrpc.TimerImplBase {

  private final String nodeTag;
  private final Map<String, Long> timers = new ConcurrentHashMap<>();

  TimerImpl() {
    this("node");
  }

  TimerImpl(String nodeTag) {
    this.nodeTag = nodeTag;
  }

  @Override
  public void start(TimerRequest req, StreamObserver<TimerResponse> responseObserver) {
    String name = req.getName() == null ? "" : req.getName().trim();
    if (name.isEmpty()) {
      sendError(responseObserver, "El nombre del temporizador no puede estar vacio.");
      return;
    }

    // putIfAbsent garantiza que no se sobrescriba un temporizador activo
    Long existing = timers.putIfAbsent(name, System.nanoTime());
    if (existing != null) {
      sendError(responseObserver, "Ya existe un temporizador activo con el nombre '" + name + "'.");
      return;
    }

    System.out.println("[" + nodeTag + "] [Timer/start] Iniciado: " + name);
    Time time = Time.newBuilder().setName(name).setSecondsPassed(0.0).build();
    TimerResponse response = TimerResponse.newBuilder()
        .setIsSuccess(true)
        .setTimer(time)
        .build();
    responseObserver.onNext(response);
    responseObserver.onCompleted();
  }

  @Override
  public void check(TimerRequest req, StreamObserver<TimerResponse> responseObserver) {
    String name = req.getName() == null ? "" : req.getName().trim();
    if (name.isEmpty()) {
      sendError(responseObserver, "Debes indicar el nombre del temporizador.");
      return;
    }

    Long startNanos = timers.get(name);
    if (startNanos == null) {
      sendError(responseObserver, "No existe un temporizador activo llamado '" + name + "'.");
      return;
    }

    double elapsed = elapsedSeconds(startNanos);
    System.out.printf("[%s] [Timer/check] Consultado: %s (%.2fs)%n", nodeTag, name, elapsed);

    Time time = Time.newBuilder().setName(name).setSecondsPassed(elapsed).build();
    TimerResponse response = TimerResponse.newBuilder()
        .setIsSuccess(true)
        .setTimer(time)
        .build();
    responseObserver.onNext(response);
    responseObserver.onCompleted();
  }

  @Override
  public void close(TimerRequest req, StreamObserver<TimerResponse> responseObserver) {
    String name = req.getName() == null ? "" : req.getName().trim();
    if (name.isEmpty()) {
      sendError(responseObserver, "Debes indicar el nombre del temporizador a cerrar.");
      return;
    }

    Long startNanos = timers.remove(name);
    if (startNanos == null) {
      sendError(responseObserver, "No se puede cerrar: no existe el temporizador '" + name + "'.");
      return;
    }

    double elapsed = elapsedSeconds(startNanos);
    System.out.printf("[%s] [Timer/close] Cerrado: %s (%.2fs)%n", nodeTag, name, elapsed);

    Time time = Time.newBuilder().setName(name).setSecondsPassed(elapsed).build();
    TimerResponse response = TimerResponse.newBuilder()
        .setIsSuccess(true)
        .setTimer(time)
        .build();
    responseObserver.onNext(response);
    responseObserver.onCompleted();
  }

  @Override
  public void list(Empty req, StreamObserver<TimerList> responseObserver) {
    TimerList.Builder builder = TimerList.newBuilder();
    timers.entrySet().stream()
        .sorted(Comparator.comparing(Map.Entry::getKey))
        .forEach(entry -> builder.addTimers(
            Time.newBuilder()
                .setName(entry.getKey())
                .setSecondsPassed(elapsedSeconds(entry.getValue()))
                .build()));

    System.out.println("[" + nodeTag + "] [Timer/list] Activos: " + timers.size());
    responseObserver.onNext(builder.build());
    responseObserver.onCompleted();
  }

  private double elapsedSeconds(long startNanos) {
    return (System.nanoTime() - startNanos) / 1_000_000_000.0;
  }

  private void sendError(StreamObserver<TimerResponse> responseObserver, String message) {
    TimerResponse response = TimerResponse.newBuilder()
        .setIsSuccess(false)
        .setError(message)
        .build();
    responseObserver.onNext(response);
    responseObserver.onCompleted();
  }
}
