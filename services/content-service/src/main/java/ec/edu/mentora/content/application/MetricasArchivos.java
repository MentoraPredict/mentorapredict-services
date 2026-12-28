package ec.edu.mentora.content.application;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;

/**
 * Registry of files quarantined by this service instance.
 *
 * <p>Exposes the {@code mp_archivos_en_cuarentena} gauge for monitoring. The same file counted more
 * than once stays counted once.
 */
@Component
public class MetricasArchivos {

  public static final String ARCHIVOS_EN_CUARENTENA = "mp_archivos_en_cuarentena";

  private final Set<UUID> archivos = ConcurrentHashMap.newKeySet();
  private final AtomicInteger total = new AtomicInteger();

  public MetricasArchivos(MeterRegistry registry) {
    Gauge.builder(ARCHIVOS_EN_CUARENTENA, total, AtomicInteger::get)
        .description("Files quarantined by the antivirus verdict or timeout of CNT")
        .register(registry);
  }

  /** Records that a file entered quarantine; repeated calls for the same file do not add up. */
  public void marcarEnCuarentena(UUID archivoId) {
    if (archivoId != null && archivos.add(archivoId)) {
      total.incrementAndGet();
    }
  }

  /** Current value of the gauge. */
  public int enCuarentena() {
    return total.get();
  }
}
