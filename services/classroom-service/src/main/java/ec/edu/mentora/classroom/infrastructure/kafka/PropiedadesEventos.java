package ec.edu.mentora.classroom.infrastructure.kafka;

import ec.edu.mentora.classroom.application.evento.TopicoAul;
import java.util.HashMap;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Topic and consumer-group names, bound from {@code aul.eventos.*}. */
@ConfigurationProperties("aul.eventos")
public class PropiedadesEventos {

  private final Map<String, String> topicos = new HashMap<>();
  private final Map<String, String> grupos = new HashMap<>();

  public Map<String, String> getTopicos() {
    return topicos;
  }

  public Map<String, String> getGrupos() {
    return grupos;
  }

  public String topico(TopicoAul topico) {
    return requerido(topicos, topico.clave(), "aul.eventos.topicos.");
  }

  public String grupo(TopicoAul topico) {
    return requerido(grupos, topico.clave(), "aul.eventos.grupos.");
  }

  private static String requerido(Map<String, String> valores, String clave, String prefijo) {
    String valor = valores.get(clave);
    if (valor == null || valor.isBlank()) {
      throw new IllegalStateException("Missing configuration " + prefijo + clave);
    }
    return valor;
  }
}
