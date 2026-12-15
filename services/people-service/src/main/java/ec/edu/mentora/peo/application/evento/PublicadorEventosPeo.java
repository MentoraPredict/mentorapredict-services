package ec.edu.mentora.peo.application.evento;

import ec.edu.mentora.peo.application.port.out.OutboxEventPort;
import ec.edu.mentora.peo.domain.VinculoEstudianteRepresentante;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class PublicadorEventosPeo {
  private final OutboxEventPort outbox;
  private final EventosPeo eventos;

  public PublicadorEventosPeo(OutboxEventPort outbox, EventosPeo eventos) {
    this.outbox = outbox;
    this.eventos = eventos;
  }

  public void personaRegistrada(UUID id, String estado) {
    outbox.registrar(eventos.personaRegistrada(id, estado));
  }

  public void datosPersonalesActualizados(UUID id, String estado) {
    outbox.registrar(eventos.datosPersonalesActualizados(id, estado));
  }

  public void perfilEstudianteRegistrado(UUID id, String estado) {
    outbox.registrar(eventos.perfilEstudianteRegistrado(id, estado));
  }

  public void perfilDocenteRegistrado(UUID id, String estado) {
    outbox.registrar(eventos.perfilDocenteRegistrado(id, estado));
  }

  public void perfilRepresentanteRegistrado(UUID id, String estado) {
    outbox.registrar(eventos.perfilRepresentanteRegistrado(id, estado));
  }

  public void vinculoFamiliarRegistrado(VinculoEstudianteRepresentante vinculo) {
    outbox.registrar(eventos.vinculoFamiliarRegistrado(vinculo));
  }
}
