package ec.edu.mentora.attendance.infrastructure.outbox;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.HashMap;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Topic and consumer-group names of attendance, bound from {@code att.eventos.*}. */
@ConfigurationProperties("att.eventos")
public class PropiedadesEventosAtt {

  private final Map<String, String> topicos = new HashMap<>();
  private final Map<String, String> grupos = new HashMap<>();

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP",
      justification = "The binder fills these maps in place during startup.")
  public Map<String, String> getTopicos() {
    return topicos;
  }

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP",
      justification = "The binder fills these maps in place during startup.")
  public Map<String, String> getGrupos() {
    return grupos;
  }

  public String topicoAsistencia() {
    return requerido(topicos, "asistencia", "att.eventos.topicos.");
  }

  public String topicoJustificacion() {
    return requerido(topicos, "justificacion", "att.eventos.topicos.");
  }

  public String topico(String clave) {
    return requerido(topicos, clave, "att.eventos.topicos.");
  }

  public String grupo(String clave) {
    return requerido(grupos, clave, "att.eventos.grupos.");
  }

  private static String requerido(Map<String, String> valores, String clave, String prefijo) {
    String valor = valores.get(clave);
    if (valor == null || valor.isBlank()) {
      throw new IllegalStateException("Missing configuration " + prefijo + clave);
    }
    return valor;
  }
}
