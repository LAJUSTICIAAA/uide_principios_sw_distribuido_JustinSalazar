package example.grpcclient;

import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import java.util.concurrent.TimeUnit;
import service.Connection;
import service.RegisterReq;
import service.RegistryGrpc;
import service.ServicesListRes;

public class Register extends Thread {

  private final String registryHost;
  private final int registryPort;
  private final String serviceHost;
  private final int servicePort;
  private final String name;

  public Register(String registryHost, int registryPort, String serviceHost, int servicePort, String name) {
    this.registryHost = registryHost;
    this.registryPort = registryPort;
    this.serviceHost = serviceHost;
    this.servicePort = servicePort;
    this.name = name;
  }

  @Override
  public void run() {
    ManagedChannel channel = null;
    try {
      // Pequeña pausa para asegurar que el servidor gRPC del nodo ya acepte conexiones
      Thread.sleep(500);
      System.out.println("[Registry] Registrando nodo '" + name + "' (" + serviceHost + ":" + servicePort
          + ") en " + registryHost + ":" + registryPort + "...");

      channel = ManagedChannelBuilder.forAddress(registryHost, registryPort)
          .usePlaintext()
          .build();

      RegistryGrpc.RegistryBlockingStub blockingStub = RegistryGrpc.newBlockingStub(channel)
          .withDeadlineAfter(5, TimeUnit.SECONDS);

      Connection oneConn = Connection.newBuilder()
          .setProtocol("Grpc")
          .setUri(serviceHost)
          .setPort(servicePort)
          .setDiscoveryPort(servicePort)
          .setName(name)
          .build();

      ServicesListRes res = blockingStub.register(
          RegisterReq.newBuilder().setConnection(oneConn).build());

      if (res.getIsSuccess()) {
        System.out.println("[OK] Nodo '" + name + "' registrado en Registry ("
            + res.getServicesCount() + " metodos reportados).");
      } else {
        System.err.println("[ERROR] El Registry rechazo el registro: " + res.getError());
      }
    } catch (Exception e) {
      System.err.println("[ERROR] No se pudo registrar el nodo '" + name + "' en el Registry: " + e.getMessage());
    } finally {
      if (channel != null) {
        try {
          channel.shutdownNow().awaitTermination(3, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
          Thread.currentThread().interrupt();
        }
      }
    }
  }
}
