package example.grpcclient;

import io.grpc.stub.StreamObserver;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import service.AddTaskReq;
import service.AddTaskRes;
import service.CompleteTaskReq;
import service.CompleteTaskRes;
import service.ListTasksReq;
import service.ListTasksRes;
import service.TaskItem;
import service.TaskManagerGrpc;

class TaskManagerImpl extends TaskManagerGrpc.TaskManagerImplBase {

  private final String nodeTag;
  private final Map<Integer, TaskItem> tasks = new ConcurrentHashMap<>();
  private final AtomicInteger idGenerator = new AtomicInteger(1);

  TaskManagerImpl() {
    this("node");
  }

  TaskManagerImpl(String nodeTag) {
    this.nodeTag = nodeTag;
    preloadDefaultTasks();
  }

  // Precarga de tareas iniciales para disponer de datos reales desde el arranque
  private void preloadDefaultTasks() {
    createInternal("Subir de rango en Valorant", "Gaming", "ALTA");
    createInternal("Subir de rango en Rocket League", "Gaming", "MEDIA");
    createInternal("Comprar comida y limpiar arenero de mi gata Kitty", "Mascota", "ALTA");
    createInternal("Terminar proyecto final de Distribuidos", "Universidad", "ALTA");
  }

  private TaskItem createInternal(String title, String category, String priority) {
    int id = idGenerator.getAndIncrement();
    TaskItem item = TaskItem.newBuilder()
        .setId(id)
        .setTitle(title)
        .setCategory(category)
        .setPriority(priority)
        .setCompleted(false)
        .build();
    tasks.put(id, item);
    return item;
  }

  @Override
  public void addTask(AddTaskReq req, StreamObserver<AddTaskRes> responseObserver) {
    String title = req.getTitle() == null ? "" : req.getTitle().trim();
    if (title.isEmpty()) {
      AddTaskRes errorRes = AddTaskRes.newBuilder()
          .setIsSuccess(false)
          .setError("El titulo de la tarea no puede estar vacio.")
          .build();
      responseObserver.onNext(errorRes);
      responseObserver.onCompleted();
      return;
    }

    String category = (req.getCategory() == null || req.getCategory().trim().isEmpty())
        ? "General"
        : req.getCategory().trim();
    String priority = (req.getPriority() == null || req.getPriority().trim().isEmpty())
        ? "MEDIA"
        : req.getPriority().trim().toUpperCase();

    TaskItem item = createInternal(title, category, priority);
    int id = item.getId();
    System.out.println("[" + nodeTag + "] [TaskManager/addTask] Tarea #" + id + ": " + title
        + " [" + category + " | " + priority + "]");

    AddTaskRes response = AddTaskRes.newBuilder()
        .setIsSuccess(true)
        .setId(id)
        .setMessage("Tarea creada correctamente con ID " + id + ".")
        .build();
    responseObserver.onNext(response);
    responseObserver.onCompleted();
  }

  @Override
  public void listTasks(ListTasksReq req, StreamObserver<ListTasksRes> responseObserver) {
    String filter = req.getFilter() == null ? "" : req.getFilter().trim();
    String normalized = filter.toUpperCase();

    List<TaskItem> filtered = tasks.values().stream()
        .filter(task -> matchesFilter(task, filter, normalized))
        .sorted(Comparator.comparingInt(TaskItem::getId))
        .collect(Collectors.toList());

    System.out.println("[" + nodeTag + "] [TaskManager/listTasks] Filtro='" + (filter.isEmpty() ? "ALL" : filter)
        + "' -> " + filtered.size() + " tareas");

    ListTasksRes response = ListTasksRes.newBuilder()
        .setIsSuccess(true)
        .addAllTasks(filtered)
        .build();
    responseObserver.onNext(response);
    responseObserver.onCompleted();
  }

  @Override
  public void completeTask(CompleteTaskReq req, StreamObserver<CompleteTaskRes> responseObserver) {
    int id = req.getId();
    if (id <= 0) {
      CompleteTaskRes errorRes = CompleteTaskRes.newBuilder()
          .setIsSuccess(false)
          .setError("El ID de la tarea debe ser mayor a 0.")
          .build();
      responseObserver.onNext(errorRes);
      responseObserver.onCompleted();
      return;
    }

    // computeIfPresent asegura una actualizacion atomica ante llamadas simultaneas
    TaskItem updated = tasks.computeIfPresent(id, (key, current) ->
        current.toBuilder().setCompleted(true).build());

    if (updated == null) {
      CompleteTaskRes errorRes = CompleteTaskRes.newBuilder()
          .setIsSuccess(false)
          .setError("No existe ninguna tarea con ID " + id + ".")
          .build();
      responseObserver.onNext(errorRes);
      responseObserver.onCompleted();
      return;
    }

    System.out.println("[" + nodeTag + "] [TaskManager/completeTask] Completada #" + id + ": " + updated.getTitle());

    CompleteTaskRes response = CompleteTaskRes.newBuilder()
        .setIsSuccess(true)
        .setTask(updated)
        .setMessage("Tarea #" + id + " marcada como completada.")
        .build();
    responseObserver.onNext(response);
    responseObserver.onCompleted();
  }

  private boolean matchesFilter(TaskItem task, String rawFilter, String upperFilter) {
    if (upperFilter.isEmpty() || upperFilter.equals("ALL") || upperFilter.equals("TODAS")) {
      return true;
    }
    if (upperFilter.equals("PENDING") || upperFilter.equals("PENDIENTES")) {
      return !task.getCompleted();
    }
    if (upperFilter.equals("DONE") || upperFilter.equals("COMPLETADAS")) {
      return task.getCompleted();
    }
    return task.getCategory().equalsIgnoreCase(rawFilter);
  }
}
