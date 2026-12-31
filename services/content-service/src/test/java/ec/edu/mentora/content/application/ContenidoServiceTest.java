package ec.edu.mentora.content.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ec.edu.mentora.content.application.port.out.ActorProvider.Actor;
import ec.edu.mentora.content.application.port.out.ActorProvider.Rol;
import ec.edu.mentora.content.domain.Contenido;
import ec.edu.mentora.content.domain.EstadoArchivo;
import ec.edu.mentora.content.domain.EstadoContenido;
import ec.edu.mentora.content.domain.TipoContenido;
import ec.edu.mentora.platform.error.ConflictException;
import ec.edu.mentora.platform.error.NotFoundException;
import ec.edu.mentora.platform.error.ValidationException;
import ec.edu.mentora.testing.FixedClockProvider;
import ec.edu.mentora.testing.SequentialIdGenerator;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

/** Create, read, list and edit of the working copy of contents. */
@SuppressWarnings("NullAway")
class ContenidoServiceTest {

  private static final UUID TENANT = id(1);
  private static final UUID AULA = id(10);
  private static final UUID OTRA_AULA = id(11);
  private static final UUID UNIDAD = id(20);
  private static final UUID OTRA_UNIDAD = id(21);
  private static final UUID DOCENTE = id(30);
  private static final UUID OTRO_DOCENTE = id(31);
  private static final UUID ESTUDIANTE = id(32);
  private static final UUID ADMINISTRADOR = id(33);
  private static final UUID ARCHIVO = id(40);
  private static final UUID OTRO_ARCHIVO = id(41);
  private static final Instant ANTES = Instant.parse("2026-09-01T12:00:00Z");
  private static final Instant AHORA = Instant.parse("2026-09-01T12:05:00Z");

  private final ContenidoEnMemoria contenidos = new ContenidoEnMemoria();
  private final ProyeccionesEnMemoria proyecciones = new ProyeccionesEnMemoria();
  private final ArchivosEnMemoria archivos = new ArchivosEnMemoria();
  private final IdempotenciaEnMemoria idempotencia = new IdempotenciaEnMemoria();
  private final FixedClockProvider reloj = new FixedClockProvider(ANTES);
  private final AccesoContenido acceso = new AccesoContenido(proyecciones, archivos);
  private final CacheContenidoEnMemoria cache = new CacheContenidoEnMemoria();
  private final MetricasCacheContenido metricasCache =
      new MetricasCacheContenido(new SimpleMeterRegistry());
  private final CacheContenidoAplicacion cacheContenido =
      new CacheContenidoAplicacion(contenidos, cache, metricasCache);
  private final ContenidoService servicio =
      new ContenidoService(
          contenidos, idempotencia, acceso, reloj, new SequentialIdGenerator(), cacheContenido);

  @BeforeEach
  void preparar() {
    proyecciones.aulaConTitular(AULA, DOCENTE);
    proyecciones.unidadEnAula(UNIDAD, AULA, ANTES);
  }

  @Test
  void aTeacherCreatesADraftAndAReplayReturnsTheSameContent() {
    ResultadoContenido primero = servicio.crear(cmdTexto("Guia 1"), "clave-1", docente());

    assertThat(primero.creado()).isTrue();
    assertThat(primero.contenido().estado()).isEqualTo(EstadoContenido.BORRADOR);
    assertThat(primero.contenido().tenantId()).isEqualTo(TENANT);
    assertThat(primero.contenido().autorId()).isEqualTo(DOCENTE);
    assertThat(primero.contenido().creadoEn()).isEqualTo(ANTES);
    assertThat(contenidos.guardados).hasSize(1);

    ResultadoContenido repetido = servicio.crear(cmdTexto("Otro titulo"), "clave-1", docente());

    assertThat(repetido.creado()).isFalse();
    assertThat(repetido.contenido()).isEqualTo(primero.contenido());
    assertThat(contenidos.guardados).hasSize(1);
  }

  @Test
  void twoTeachersNeverShareAnIdempotencyReservation() {
    proyecciones.aulaConTitular(OTRA_AULA, OTRO_DOCENTE);
    proyecciones.unidadEnAula(OTRA_UNIDAD, OTRA_AULA, ANTES);

    ResultadoContenido primero = servicio.crear(cmdTexto("A"), "misma-clave", docente());
    ResultadoContenido segundo =
        servicio.crear(
            new CrearContenidoCommand(
                OTRA_AULA, OTRA_UNIDAD, "B", null, TipoContenido.TEXTO, "Contenido", null, null),
            "misma-clave",
            actor(OTRO_DOCENTE, Rol.DOCENTE));

    assertThat(primero.creado()).isTrue();
    assertThat(segundo.creado()).isTrue();
    assertThat(segundo.contenido().id()).isNotEqualTo(primero.contenido().id());
    assertThat(contenidos.guardados).hasSize(2);
  }

  @Test
  void onlyTheOwningTeacherCreatesContent() {
    Actor estudiante = actor(ESTUDIANTE, Rol.ESTUDIANTE);
    Actor otroDocente = actor(OTRO_DOCENTE, Rol.DOCENTE);
    Actor admin = actor(ADMINISTRADOR, Rol.ADMINISTRADOR);

    assertThatThrownBy(() -> servicio.crear(cmdTexto("x"), "c1", estudiante))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> servicio.crear(cmdTexto("x"), "c2", otroDocente))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> servicio.crear(cmdTexto("x"), "c3", admin))
        .isInstanceOf(AccessDeniedException.class);
    assertThat(contenidos.guardados).isEmpty();
  }

  @Test
  void contentRequiresAPublishedUnitOfTheSameClassroom() {
    assertThatThrownBy(() -> servicio.crear(cmdUnidad(OTRA_UNIDAD), "u1", docente()))
        .isInstanceOfSatisfying(
            ValidationException.class,
            error -> assertThat(error.code()).isEqualTo("CNT-UNIDAD-NO-DISPONIBLE"));

    proyecciones.unidadEnAula(OTRA_UNIDAD, OTRA_AULA, ANTES);
    assertThatThrownBy(() -> servicio.crear(cmdUnidad(OTRA_UNIDAD), "u2", docente()))
        .isInstanceOfSatisfying(
            ValidationException.class,
            error -> assertThat(error.code()).isEqualTo("CNT-UNIDAD-AULA"));
  }

  @Test
  void aFileContentRejectsQuarantinedRejectedOrRemovedFiles() {
    for (EstadoArchivo estado :
        List.of(EstadoArchivo.CUARENTENA, EstadoArchivo.RECHAZADO, EstadoArchivo.ELIMINADO)) {
      archivos.conEstado(TENANT, ARCHIVO, estado, AHORA);
      String clave = "f-" + estado;
      assertThatThrownBy(() -> servicio.crear(cmdArchivo(ARCHIVO), clave, docente()))
          .isInstanceOfSatisfying(
              ArchivoEnCuarentenaException.class,
              error -> assertThat(error.code()).isEqualTo("ARCHIVO_EN_CUARENTENA"));
    }
    assertThat(contenidos.guardados).isEmpty();

    archivos.conEstado(TENANT, ARCHIVO, EstadoArchivo.PENDIENTE, AHORA);
    ResultadoContenido borrador = servicio.crear(cmdArchivo(ARCHIVO), "f-pendiente", docente());
    assertThat(borrador.creado()).isTrue();
    assertThat(borrador.contenido().estado()).isEqualTo(EstadoContenido.BORRADOR);
  }

  @Test
  void anInvalidKeyOrBodyIsRejectedBeforePersisting() {
    assertThatThrownBy(() -> servicio.crear(cmdTexto("Guia"), "   ", docente()))
        .isInstanceOfSatisfying(
            ValidationException.class,
            error -> assertThat(error.code()).isEqualTo("CNT-IDEMPOTENCIA"));
    assertThatThrownBy(() -> servicio.crear(cmdTexto("Guia"), "x".repeat(101), docente()))
        .isInstanceOf(ValidationException.class);
    assertThatThrownBy(() -> servicio.crear(cmdTexto("   "), "clave-x", docente()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(contenidos.guardados).isEmpty();
  }

  @Test
  void listingAppliesTheVisibilityRulesOfEachActor() {
    sembrarContenidosPublicados();

    List<Contenido> delDocente = servicio.listar(null, null, null, null, docente());
    List<Contenido> delEstudiante =
        servicio.listar(null, null, null, null, actor(ESTUDIANTE, Rol.ESTUDIANTE));
    List<Contenido> deOtroDocente =
        servicio.listar(null, null, null, null, actor(OTRO_DOCENTE, Rol.DOCENTE));

    assertThat(delDocente).hasSize(5);
    assertThat(delEstudiante).extracting(Contenido::id).containsExactly(id(3), id(4));
    assertThat(deOtroDocente).extracting(Contenido::id).containsExactly(id(3), id(4));

    List<Contenido> filtrados =
        servicio.listar(
            AULA,
            UNIDAD,
            EstadoContenido.PUBLICADO,
            TipoContenido.ARCHIVO,
            actor(ESTUDIANTE, Rol.ESTUDIANTE));
    assertThat(filtrados).extracting(Contenido::id).containsExactly(id(4));

    assertThat(servicio.listar(OTRA_AULA, null, null, null, docente())).isEmpty();
    assertThat(
            servicio.listar(
                null, null, EstadoContenido.BORRADOR, null, actor(ESTUDIANTE, Rol.ESTUDIANTE)))
        .isEmpty();
  }

  @Test
  void readingHidesDraftQuarantinedOrBlockedContentFromNonOwners() {
    sembrarContenidosPublicados();
    Actor estudiante = actor(ESTUDIANTE, Rol.ESTUDIANTE);

    assertThat(servicio.obtener(id(1), docente()).estado()).isEqualTo(EstadoContenido.BORRADOR);
    assertThat(servicio.obtener(id(3), estudiante).id()).isEqualTo(id(3));
    assertThat(servicio.obtener(id(4), estudiante).id()).isEqualTo(id(4));

    for (UUID oculto : List.of(id(1), id(2), id(5), id(99))) {
      assertThatThrownBy(() -> servicio.obtener(oculto, estudiante))
          .isInstanceOfSatisfying(
              NotFoundException.class, error -> assertThat(error.code()).isEqualTo("CNT-404"));
    }
    assertThatThrownBy(() -> servicio.obtener(id(99), docente()))
        .isInstanceOfSatisfying(
            NotFoundException.class, error -> assertThat(error.code()).isEqualTo("CNT-404"));
  }

  @Test
  void theOwnerEditsTheWorkingCopyWithOptimisticConcurrency() {
    ResultadoContenido creado = servicio.crear(cmdTexto("Original"), "clave-ed", docente());
    UUID contenidoId = creado.contenido().id();
    reloj.set(AHORA);

    Contenido editado = editar(contenidoId, "Titulo nuevo", "Texto nuevo", 0, docente());

    assertThat(editado.titulo()).isEqualTo("Titulo nuevo");
    assertThat(editado.descripcion()).isEqualTo("Descripcion");
    assertThat(editado.contenidoTexto()).isEqualTo("Texto nuevo");
    assertThat(editado.version()).isEqualTo(1);
    assertThat(editado.creadoEn()).isEqualTo(ANTES);
    assertThat(editado.actualizadoEn()).isEqualTo(AHORA);
    assertThat(contenidos.buscar(contenidoId)).contains(editado);

    assertThatThrownBy(() -> editar(contenidoId, "Otro", null, 0, docente()))
        .isInstanceOfSatisfying(
            VersionDesactualizadaException.class,
            error -> {
              assertThat(error.code()).isEqualTo("VERSION_DESACTUALIZADA");
              assertThat(error.getMessage()).contains("current one is 1");
            });
  }

  @Test
  void editingRequiresOwnershipAndExistingContent() {
    ResultadoContenido creado = servicio.crear(cmdTexto("Original"), "clave-own", docente());
    UUID contenidoId = creado.contenido().id();
    reloj.set(AHORA);

    assertThatThrownBy(
            () -> editar(contenidoId, "Otro", null, 1, actor(ESTUDIANTE, Rol.ESTUDIANTE)))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> editar(contenidoId, "Otro", null, 1, actor(OTRO_DOCENTE, Rol.DOCENTE)))
        .isInstanceOf(AccessDeniedException.class);
    assertThatThrownBy(() -> editar(id(98), "Otro", null, 1, docente()))
        .isInstanceOfSatisfying(
            NotFoundException.class, error -> assertThat(error.code()).isEqualTo("CNT-404"));
  }

  @Test
  void aClosedClassroomRejectsNewContentAndEditsButStillAllowsReads() {
    ResultadoContenido creado = servicio.crear(cmdTexto("Original"), "clave-abierta", docente());
    UUID contenidoId = creado.contenido().id();
    proyecciones.marcarAulaCerrada(AULA, AHORA);

    assertThatThrownBy(() -> servicio.crear(cmdTexto("Nuevo"), "clave-cerrada", docente()))
        .isInstanceOfSatisfying(
            ConflictException.class,
            error -> assertThat(error.code()).isEqualTo("CNT-AULA-CERRADA"));
    assertThatThrownBy(() -> editar(contenidoId, "Otro", "Texto", 0, docente()))
        .isInstanceOfSatisfying(
            ConflictException.class,
            error -> assertThat(error.code()).isEqualTo("CNT-AULA-CERRADA"));

    assertThat(servicio.obtener(contenidoId, docente())).isEqualTo(creado.contenido());
    assertThat(servicio.listar(AULA, null, null, null, docente())).hasSize(1);
    assertThat(contenidos.buscar(contenidoId).orElseThrow()).isEqualTo(creado.contenido());
  }

  @Test
  void editingAFileContentToABlockedFileIsRejectedWithoutChangingTheWorkingCopy() {
    ResultadoContenido creado = servicio.crear(cmdArchivo(ARCHIVO), "clave-arch", docente());
    UUID contenidoId = creado.contenido().id();
    archivos.conEstado(TENANT, ARCHIVO, EstadoArchivo.DISPONIBLE, ANTES);
    archivos.conEstado(TENANT, OTRO_ARCHIVO, EstadoArchivo.CUARENTENA, AHORA);

    assertThatThrownBy(
            () ->
                servicio.actualizar(
                    contenidoId,
                    new ActualizarContenidoCommand(null, null, null, null, OTRO_ARCHIVO),
                    0,
                    docente()))
        .isInstanceOfSatisfying(
            ArchivoEnCuarentenaException.class,
            error -> assertThat(error.code()).isEqualTo("ARCHIVO_EN_CUARENTENA"));
    assertThat(contenidos.buscar(contenidoId).orElseThrow().version()).isZero();
    assertThat(contenidos.buscar(contenidoId).orElseThrow().archivoId()).isEqualTo(ARCHIVO);
  }

  private Contenido editar(
      UUID contenidoId, String titulo, @Nullable String texto, long version, Actor actor) {
    return servicio.actualizar(
        contenidoId,
        new ActualizarContenidoCommand(titulo, null, texto, null, null),
        version,
        actor);
  }

  private void sembrarContenidosPublicados() {
    UUID archivoOk = id(50);
    UUID archivoBloqueado = id(51);
    contenidos.crear(contenido(id(1), TipoContenido.TEXTO, EstadoContenido.BORRADOR, null));
    contenidos.crear(contenido(id(2), TipoContenido.TEXTO, EstadoContenido.EN_CUARENTENA, null));
    contenidos.crear(contenido(id(3), TipoContenido.TEXTO, EstadoContenido.PUBLICADO, null));
    contenidos.crear(contenido(id(4), TipoContenido.ARCHIVO, EstadoContenido.PUBLICADO, archivoOk));
    contenidos.crear(
        contenido(id(5), TipoContenido.ARCHIVO, EstadoContenido.PUBLICADO, archivoBloqueado));
    archivos.conEstado(TENANT, archivoOk, EstadoArchivo.DISPONIBLE, AHORA);
    archivos.conEstado(TENANT, archivoBloqueado, EstadoArchivo.CUARENTENA, AHORA);
  }

  private static Contenido contenido(
      UUID id, TipoContenido tipo, EstadoContenido estado, @Nullable UUID archivoId) {
    Contenido base =
        Contenido.nuevo(
            id,
            TENANT,
            AULA,
            UNIDAD,
            "Titulo " + id,
            null,
            tipo,
            tipo == TipoContenido.TEXTO ? "Texto" : null,
            tipo == TipoContenido.ENLACE ? "https://mentora.example/x" : null,
            tipo == TipoContenido.ARCHIVO ? archivoId : null,
            DOCENTE,
            ANTES);
    if (estado == EstadoContenido.PUBLICADO) {
      return base.enviarARevision(AHORA).publicar(1, AHORA);
    }
    if (estado == EstadoContenido.EN_CUARENTENA) {
      return base.enviarARevision(AHORA);
    }
    return base;
  }

  private static CrearContenidoCommand cmdTexto(String titulo) {
    return new CrearContenidoCommand(
        AULA, UNIDAD, titulo, "Descripcion", TipoContenido.TEXTO, "Contenido", null, null);
  }

  private static CrearContenidoCommand cmdUnidad(UUID unidadId) {
    return new CrearContenidoCommand(
        AULA, unidadId, "Titulo", null, TipoContenido.TEXTO, "Contenido", null, null);
  }

  private static CrearContenidoCommand cmdArchivo(UUID archivoId) {
    return new CrearContenidoCommand(
        AULA, UNIDAD, "Material", null, TipoContenido.ARCHIVO, null, null, archivoId);
  }

  private static Actor docente() {
    return actor(DOCENTE, Rol.DOCENTE);
  }

  private static Actor actor(UUID actorId, Rol rol) {
    return new Actor(actorId, TENANT, Set.of(rol));
  }

  private static UUID id(int suffix) {
    return UUID.fromString("0190f2b4-0000-7000-8000-%012d".formatted(suffix));
  }
}
