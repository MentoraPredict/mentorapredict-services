package ec.edu.mentora.peo;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ContratoEventosPeoTest {
  @Test
  void consumidorSimuladoIgnoraDuplicadosPorIdentificadorEstable() {
    UUID eventoId = UUID.randomUUID();
    Set<UUID> procesados = new HashSet<>();
    int[] aplicaciones = {0};

    procesar(eventoId, procesados, aplicaciones);
    procesar(eventoId, procesados, aplicaciones);

    assertThat(aplicaciones[0]).isEqualTo(1);
  }

  private void procesar(UUID eventoId, Set<UUID> procesados, int[] aplicaciones) {
    if (procesados.add(eventoId)) {
      aplicaciones[0]++;
    }
  }
}
