package ec.edu.mentora.attendance.infrastructure.grpc;

import io.grpc.Server;
import java.io.IOException;
import org.springframework.context.SmartLifecycle;

/** Starts and stops the internal gRPC listener with the application context. */
final class GrpcServerLifecycle implements SmartLifecycle {

  private final Server server;
  private final boolean enabled;
  private volatile boolean running;

  GrpcServerLifecycle(Server server, boolean enabled) {
    this.server = server;
    this.enabled = enabled;
  }

  @Override
  public void start() {
    if (!enabled || running) {
      return;
    }
    try {
      server.start();
      running = true;
    } catch (IOException exception) {
      throw new IllegalStateException("The attendance gRPC server could not start", exception);
    }
  }

  @Override
  public void stop() {
    if (!running) {
      return;
    }
    server.shutdown();
    running = false;
  }

  @Override
  public boolean isRunning() {
    return running;
  }
}
