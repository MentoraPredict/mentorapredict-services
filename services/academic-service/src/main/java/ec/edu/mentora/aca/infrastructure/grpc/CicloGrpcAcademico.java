package ec.edu.mentora.aca.infrastructure.grpc;

import io.grpc.Server;
import io.grpc.protobuf.services.HealthStatusManager;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import org.springframework.context.SmartLifecycle;

final class CicloGrpcAcademico implements SmartLifecycle {
  private final Server server;
  private final HealthStatusManager health;
  private volatile boolean running;

  CicloGrpcAcademico(Server server, HealthStatusManager health) {
    this.server = server;
    this.health = health;
  }

  @Override
  public void start() {
    if (running) {
      return;
    }
    try {
      server.start();
      running = true;
    } catch (IOException error) {
      throw new IllegalStateException("ACA gRPC server failed to start", error);
    }
  }

  @Override
  public void stop() {
    if (!running) {
      return;
    }
    health.enterTerminalState();
    server.shutdown();
    try {
      if (!server.awaitTermination(5, TimeUnit.SECONDS)) {
        server.shutdownNow();
      }
    } catch (InterruptedException error) {
      server.shutdownNow();
      Thread.currentThread().interrupt();
    } finally {
      running = false;
    }
  }

  @Override
  public boolean isRunning() {
    return running;
  }
}
