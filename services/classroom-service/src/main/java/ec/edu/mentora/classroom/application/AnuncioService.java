package ec.edu.mentora.classroom.application;

import ec.edu.mentora.classroom.application.port.in.PublicarAnuncioCommand;
import ec.edu.mentora.classroom.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.classroom.application.port.out.AnuncioRepository;
import ec.edu.mentora.classroom.application.port.out.CacheAulaPort;
import ec.edu.mentora.classroom.application.port.out.EventoOutboxPort;
import ec.edu.mentora.classroom.application.port.out.IdempotenciaRepository;
import ec.edu.mentora.classroom.domain.Anuncio;
import ec.edu.mentora.platform.error.ConflictException;
import ec.edu.mentora.platform.id.IdGenerator;
import ec.edu.mentora.platform.time.ClockProvider;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Use cases that publish and list the announcements of a classroom. */
@SuppressWarnings({"checkstyle:ClassFanOutComplexity", "checkstyle:ParameterNumber"})
@Service
public class AnuncioService {

  private static final String OPERACION = "publicar-anuncio";

  private final AccesoAula acceso;
  private final AnuncioRepository anuncios;
  private final IdempotenciaRepository idempotencia;
  private final EventoOutboxPort outbox;
  private final EventosContenido eventos;
  private final CacheAulaPort cache;
  private final ClockProvider reloj;
  private final IdGenerator ids;

  public AnuncioService(
      AccesoAula acceso,
      AnuncioRepository anuncios,
      IdempotenciaRepository idempotencia,
      EventoOutboxPort outbox,
      EventosContenido eventos,
      CacheAulaPort cache,
      ClockProvider reloj,
      IdGenerator ids) {
    this.acceso = acceso;
    this.anuncios = anuncios;
    this.idempotencia = idempotencia;
    this.outbox = outbox;
    this.eventos = eventos;
    this.cache = cache;
    this.reloj = reloj;
    this.ids = ids;
  }

  /** Publishes the announcement, or returns the one of an earlier request with the same key. */
  @Transactional
  public ResultadoAnuncio publicar(
      UUID aulaId, PublicarAnuncioCommand comando, String clave, Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> {
          acceso.cargarParaEscritura(aulaId, actor);
          String claveValida = ClavesIdempotencia.validar(clave);
          UUID propuesto = ids.newId();
          Optional<UUID> previa = idempotencia.reservar(claveValida, OPERACION, propuesto);
          if (previa.isPresent()) {
            return new ResultadoAnuncio(cargar(aulaId, previa.get()), false);
          }
          return new ResultadoAnuncio(crear(aulaId, comando, propuesto, actor), true);
        });
  }

  @Transactional(readOnly = true)
  public List<Anuncio> listar(UUID aulaId, Actor actor) {
    return ContextoSolicitud.enTenant(
        actor.tenantId(),
        () -> {
          acceso.cargarYExigirMiembro(aulaId, actor);
          return anuncios.listar(aulaId);
        });
  }

  private Anuncio crear(UUID aulaId, PublicarAnuncioCommand comando, UUID id, Actor actor) {
    Instant ahora = reloj.clock().instant();
    Anuncio anuncio =
        new Anuncio(
            id,
            aulaId,
            actor.actorId(),
            comando.titulo(),
            comando.contenido(),
            comando.fijado(),
            ahora,
            ahora);
    anuncios.save(anuncio);
    outbox.guardar(eventos.anuncioPublicado(actor.tenantId(), anuncio));
    cache.invalidarAula(actor.tenantId(), aulaId);
    return anuncio;
  }

  private Anuncio cargar(UUID aulaId, UUID anuncioId) {
    return anuncios
        .find(aulaId, anuncioId)
        .orElseThrow(
            () ->
                new ConflictException(
                    "AUL-IDEMPOTENCIA-AULA",
                    "The idempotency key was used for another classroom: " + anuncioId));
  }
}
