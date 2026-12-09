package ec.edu.mentora.sample.infrastructure;

import ec.edu.mentora.sample.application.port.out.MuestraRepositoryPort;
import ec.edu.mentora.sample.domain.Muestra;
import ec.edu.mentora.sample.domain.event.MuestraRegistrada;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Output adapter that keeps the samples in memory. Replace it with your database adapter. */
public final class MuestraEnMemoriaRepository implements MuestraRepositoryPort {

  private final Map<String, Muestra> muestras = new ConcurrentHashMap<>();
  private final List<MuestraRegistrada> eventos = new ArrayList<>();

  @Override
  public synchronized Optional<Muestra> buscarPorId(String id) {
    return Optional.ofNullable(muestras.get(id));
  }

  @Override
  public synchronized void guardar(Muestra muestra, MuestraRegistrada evento) {
    Objects.requireNonNull(muestra);
    Objects.requireNonNull(evento);
    if (!muestra.id().equals(evento.id())
        || !muestra.nombre().equals(evento.nombre())
        || !muestra.registradaEn().equals(evento.registradaEn())) {
      throw new IllegalArgumentException("The event must describe the saved sample");
    }
    boolean nueva = !muestras.containsKey(muestra.id());
    muestras.put(muestra.id(), muestra);
    if (nueva) {
      eventos.add(evento);
    }
  }

  /** Snapshot for the example and its tests; events are not sent to a broker. */
  public synchronized List<MuestraRegistrada> eventosPendientes() {
    return List.copyOf(eventos);
  }
}
