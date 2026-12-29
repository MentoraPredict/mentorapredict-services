package ec.edu.mentora.content.application;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

/**
 * Hit and miss counters of the published content cache.
 *
 * <p>Exposes {@code mp_cache_contenido_hits} and {@code mp_cache_contenido_misses} through
 * Micrometer so repeated reads can be checked against the 80% hit target.
 */
@Component
public class MetricasCacheContenido {

  public static final String ACIERTOS = "mp_cache_contenido_hits";
  public static final String FALLOS = "mp_cache_contenido_misses";

  private final Counter aciertos;
  private final Counter fallos;

  public MetricasCacheContenido(MeterRegistry registry) {
    this.aciertos =
        Counter.builder(ACIERTOS)
            .description("Published content cache hits of CNT")
            .register(registry);
    this.fallos =
        Counter.builder(FALLOS)
            .description("Published content cache misses of CNT")
            .register(registry);
  }

  /** Records a read served from the published content cache. */
  public void registrarAcierto() {
    aciertos.increment();
  }

  /** Records a read that had to load from the repository. */
  public void registrarFallo() {
    fallos.increment();
  }

  /** Current number of cache hits. */
  public double aciertos() {
    return aciertos.count();
  }

  /** Current number of cache misses. */
  public double fallos() {
    return fallos.count();
  }
}
