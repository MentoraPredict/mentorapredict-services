package ec.edu.mentora.assignment.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Aggregate root of an assignment.
 *
 * <p>The aggregate belongs to a classroom and optionally to a published unit. Its due date is
 * stored as a UTC instant; the institution time zone is applied when displaying and evaluating it.
 * The lifecycle is BORRADOR -> PUBLICADA: only a draft is hidden from students and only the
 * publication step emits {@code TareaPublicada}.
 */
@SuppressWarnings({
  "checkstyle:ParameterNumber",
  "checkstyle:CyclomaticComplexity",
  "checkstyle:ClassFanOutComplexity"
})
public record Tarea(
    UUID id,
    UUID tenantId,
    UUID aulaId,
    @Nullable UUID unidadId,
    String titulo,
    @Nullable String descripcion,
    BigDecimal puntajeMaximo,
    Instant venceEn,
    boolean permiteEntregaTardia,
    EstadoTarea estado,
    @Nullable Instant publicadaEn,
    @Nullable UUID publicadaPor,
    UUID creadaPor,
    @Nullable Rubrica rubrica,
    long version,
    Instant creadaEn,
    Instant actualizadaEn) {

  private static final int MAX_TITULO = 200;
  private static final int MAX_DESCRIPCION = 20_000;
  private static final BigDecimal CIEN = new BigDecimal("100.00");

  public Tarea {
    if (id == null
        || tenantId == null
        || aulaId == null
        || titulo == null
        || venceEn == null
        || estado == null
        || creadaPor == null
        || creadaEn == null
        || actualizadaEn == null) {
      throw new IllegalArgumentException("Una tarea requiere identidad, aula, vencimiento y autor");
    }
    titulo = validarTitulo(titulo);
    if (descripcion != null && descripcion.length() > MAX_DESCRIPCION) {
      throw new IllegalArgumentException(
          "La descripción de la tarea admite hasta " + MAX_DESCRIPCION + " caracteres");
    }
    puntajeMaximo = EscalaDecimal.dosDecimales(puntajeMaximo, "puntajeMaximo");
    if (puntajeMaximo.compareTo(BigDecimal.ZERO) <= 0 || puntajeMaximo.compareTo(CIEN) > 0) {
      throw new IllegalArgumentException("El puntaje máximo debe estar entre 0.01 y 100.00");
    }
    if (version < 0) {
      throw new IllegalArgumentException("La versión de la tarea no puede ser negativa");
    }
    if (estado == EstadoTarea.BORRADOR && (publicadaEn != null || publicadaPor != null)) {
      throw new IllegalArgumentException("Una tarea en borrador no tiene datos de publicación");
    }
    if (estado == EstadoTarea.PUBLICADA && (publicadaEn == null || publicadaPor == null)) {
      throw new IllegalArgumentException(
          "Una tarea publicada requiere fecha y autor de publicación");
    }
  }

  /** Creates a new draft assignment with version zero and no publication data. */
  public static Tarea nuevaBorrador(
      UUID id,
      UUID tenantId,
      UUID aulaId,
      @Nullable UUID unidadId,
      String titulo,
      @Nullable String descripcion,
      BigDecimal puntajeMaximo,
      Instant venceEn,
      boolean permiteEntregaTardia,
      UUID creadaPor,
      @Nullable Rubrica rubrica,
      Instant ahora) {
    return new Tarea(
        id,
        tenantId,
        aulaId,
        unidadId,
        titulo,
        descripcion,
        puntajeMaximo,
        venceEn,
        permiteEntregaTardia,
        EstadoTarea.BORRADOR,
        null,
        null,
        creadaPor,
        rubrica,
        0L,
        ahora,
        ahora);
  }

  /**
   * Publishes a draft. The publication timestamp is the moment recorded for the event; the audit
   * update timestamp is always the server clock read by the use case.
   */
  public Tarea publicar(UUID publicador, Instant momentoPublicacion, Instant ahora) {
    if (estado != EstadoTarea.BORRADOR) {
      throw new IllegalStateException("Solo una tarea en borrador puede publicarse");
    }
    if (publicador == null || momentoPublicacion == null || ahora == null) {
      throw new IllegalArgumentException("La publicación requiere docente, fecha y reloj");
    }
    return new Tarea(
        id,
        tenantId,
        aulaId,
        unidadId,
        titulo,
        descripcion,
        puntajeMaximo,
        venceEn,
        permiteEntregaTardia,
        EstadoTarea.PUBLICADA,
        momentoPublicacion,
        publicador,
        creadaPor,
        rubrica,
        version + 1,
        creadaEn,
        ahora);
  }

  /**
   * Edits the assignment. Null arguments keep the current value of the field, so a PATCH only
   * changes what the client sent; a non-null rubric replaces the current draft rubric.
   */
  public Tarea conCambios(
      @Nullable String nuevoTitulo,
      @Nullable String nuevaDescripcion,
      @Nullable BigDecimal nuevoPuntaje,
      @Nullable Instant nuevoVence,
      @Nullable Boolean nuevasPermiteTardia,
      @Nullable Rubrica nuevaRubrica,
      Instant ahora) {
    if (ahora == null) {
      throw new IllegalArgumentException("El momento de actualización es obligatorio");
    }
    return new Tarea(
        id,
        tenantId,
        aulaId,
        unidadId,
        nuevoTitulo == null ? titulo : nuevoTitulo,
        nuevaDescripcion == null ? descripcion : nuevaDescripcion,
        nuevoPuntaje == null ? puntajeMaximo : nuevoPuntaje,
        nuevoVence == null ? venceEn : nuevoVence,
        nuevasPermiteTardia == null ? permiteEntregaTardia : nuevasPermiteTardia,
        estado,
        publicadaEn,
        publicadaPor,
        creadaPor,
        nuevaRubrica == null ? rubrica : nuevaRubrica,
        version + 1,
        creadaEn,
        ahora);
  }

  /** True when a non-owner (student, representative or another actor) may see the assignment. */
  public boolean visibleParaNoGestor() {
    return estado == EstadoTarea.PUBLICADA;
  }

  /** Due date displayed with the institution offset; the underlying instant stays in UTC. */
  public OffsetDateTime venceEnInstitucion(ZonaHorariaInstitucion zona) {
    return zona.mostrar(venceEn);
  }

  /** Evaluates whether the assignment is overdue using the institution time zone. */
  public boolean estaVencida(Instant ahora, ZonaHorariaInstitucion zona) {
    return zona.estaVencida(venceEn, ahora);
  }

  private static String validarTitulo(String valor) {
    String limpio = valor.trim();
    if (limpio.isEmpty() || limpio.length() > MAX_TITULO) {
      throw new IllegalArgumentException(
          "El título de la tarea es obligatorio y admite hasta " + MAX_TITULO + " caracteres");
    }
    return limpio;
  }
}
