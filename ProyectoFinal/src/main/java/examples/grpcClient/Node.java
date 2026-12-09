package example.grpcclient;

import io.grpc.Server;
import io.grpc.ServerBuilder;
import io.grpc.ServerMethodDefinition;
import java.io.IOException;
import java.util.ArrayList;
import java.util.concurrent.TimeUnit;

public class Node {
  private Server server;
  private final String host;
  private final int port;
  private final String name;

  Node(String host, int port, String name) {
    this.host = host;
    this.port = port;
    this.name = name;
  }

  private void start() throws IOException {
    ArrayList<String> services = new ArrayList<>();
    String nodeTag = name + "@" + host + ":" + port;

    server = ServerBuilder.forPort(port)
        .addService(new EchoImpl(nodeTag))
        .addService(new JokeImpl(nodeTag))
        .addService(new RockPaperScissorsImpl(nodeTag))
        .addService(new TimerImpl(nodeTag))
        .addService(new TaskManagerImpl(nodeTag))
        .addService(new RegistryAnswerImpl(services))
        .build()
        .start();

    // Llenamos la lista de metodos que RegistryAnswerImpl reporta al Registry
    for (var service : server.getServices()) {
      for (ServerMethodDefinition<?, ?> method : service.getMethods()) {
        services.add(method.getMethodDescriptor().getFullMethodName());
      }
    }

    System.out.println("[Node] Nodo '" + name + "' activo en " + host + ":" + port
        + " (" + services.size() + " metodos gRPC expuestos)");

    Runtime.getRuntime().addShutdownHook(new Thread(() -> {
      System.err.println("[Node] Deteniendo nodo '" + name + "' en puerto " + port + "...");
      try {
        Node.this.stop();
      } catch (InterruptedException e) {
        e.printStackTrace(System.err);
      }
      System.err.println("[Node] Nodo '" + name + "' detenido.");
    }));
  }

  private void stop() throws InterruptedException {
    if (server != null) {
      server.shutdown().awaitTermination(30, TimeUnit.SECONDS);
    }
  }

  private void blockUntilShutdown() throws InterruptedException {
    if (server != null) {
      server.awaitTermination();
    }
  }

  public static void main(String[] args) throws IOException, InterruptedException {
    if (args.length != 6) {
      System.out.println(
          "Argumentos esperados: <regAddr> <regPort> <nodeAddr> <nodePort> <name> <registerOn>");
      System.exit(1);
    }

    String regHost = args[0];
    String nodeHost = args[2];
    String nodeName = args[4];
    boolean regOn = "true".equalsIgnoreCase(args[5]);

    int regPort = 9002;
    int nodePort = 8000;
    try {
      regPort = Integer.parseInt(args[1]);
      nodePort = Integer.parseInt(args[3]);
    } catch (NumberFormatException nfe) {
      System.out.println("[ERROR] Los puertos deben ser numeros enteros.");
      System.exit(2);
    }

    final Node node = new Node(nodeHost, nodePort, nodeName);
    node.start();

    if (regOn) {
      Register regThread = new Register(regHost, regPort, nodeHost, nodePort, nodeName);
      regThread.start();
    } else {
      System.out.println("[Node] Modo sin Registry (-PregOn=false).");
    }

    node.blockUntilShutdown();
  }
}
