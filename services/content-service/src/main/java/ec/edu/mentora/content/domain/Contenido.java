package ec.edu.mentora.content.domain;

import java.net.URI;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Aggregate root of a content record.
 *
 * <p>The aggregate stores metadata, a short text body, a link or an opaque file identifier. It
 * never stores binary bytes, bucket names or physical paths: those belong to file-service. The
 * lifecycle moves BORRADOR -> EN_CUARENTENA -> PUBLICADO, and a published content returns to
 * EN_CUARENTENA when its file stops being released or before a new version is reviewed.
 */
@SuppressWarnings({
  "checkstyle:ParameterNumber",
  "checkstyle:CyclomaticComplexity",
  "checkstyle:ClassFanOutComplexity"
})
public record Contenido(
    UUID id,
    UUID tenantId,
    UUID aulaId,
    UUID unidadId,
    String titulo,
    @Nullable String descripcion,
    TipoContenido tipo,
    @Nullable String contenidoTexto,
    @Nullable String url,
    @Nullable UUID archivoId,
    EstadoContenido estado,
    long version,
    int ultimaVersion,
    UUID autorId,
    Instant creadoEn,
    Instant actualizadoEn) {

  private static final int MAX_TITULO = 200;
  private static final int MAX_DESCRIPCION = 2000;
  private static final int MAX_TEXTO = 20_000;
  private static final int MAX_URL = 2000;

  public Contenido {
    if (id == null
        || tenantId == null
        || aulaId == null
        || unidadId == null
        || titulo == null
        || tipo == null
        || estado == null
        || autorId == null
        || creadoEn == null
        || actualizadoEn == null) {
      throw new IllegalArgumentException("A content requires its identity, owner and timestamps");
    }
    validarTexto(titulo, "titulo", MAX_TITULO, false);
    if (descripcion != null) {
      validarTexto(descripcion, "descripcion", MAX_DESCRIPCION, true);
    }
    if (version < 0 || ultimaVersion < 0) {
      throw new IllegalArgumentException("Content versions cannot be negative");
    }
    validarCuerpo(tipo, contenidoTexto, url, archivoId);
  }

  /** Creates a new draft content with version zero and no published versions. */
  public static Contenido nuevo(
      UUID id,
      UUID tenantId,
      UUID aulaId,
      UUID unidadId,
      String titulo,
      @Nullable String descripcion,
      TipoContenido tipo,
      @Nullable String contenidoTexto,
      @Nullable String url,
      @Nullable UUID archivoId,
      UUID autorId,
      Instant ahora) {
    return new Contenido(
        id,
        tenantId,
        aulaId,
        unidadId,
        titulo,
        descripcion,
        tipo,
        contenidoTexto,
        url,
        archivoId,
        EstadoContenido.BORRADOR,
        0L,
        0,
        autorId,
        ahora,
        ahora);
  }

  /**
   * Edits the working copy without touching any published version. Null arguments keep the current
   * value of the field, so a PATCH only changes what the client sent.
   */
  public Contenido conCambios(
      @Nullable String nuevoTitulo,
      @Nullable String nuevaDescripcion,
      @Nullable String nuevoTexto,
      @Nullable String nuevaUrl,
      @Nullable UUID nuevoArchivo,
      Instant ahora) {
    String tituloFinal = nuevoTitulo == null ? titulo : nuevoTitulo;
    String descripcionFinal = nuevaDescripcion == null ? descripcion : nuevaDescripcion;
    String textoFinal =
        tipo == TipoContenido.TEXTO && nuevoTexto != null ? nuevoTexto : contenidoTexto;
    String urlFinal = tipo == TipoContenido.ENLACE && nuevaUrl != null ? nuevaUrl : url;
    UUID archivoFinal =
        tipo == TipoContenido.ARCHIVO && nuevoArchivo != null ? nuevoArchivo : archivoId;
    return new Contenido(
        id,
        tenantId,
        aulaId,
        unidadId,
        tituloFinal,
        descripcionFinal,
        tipo,
        textoFinal,
        urlFinal,
        archivoFinal,
        estado,
        version + 1,
        ultimaVersion,
        autorId,
        creadoEn,
        ahora);
  }

  /**
   * Moves BORRADOR or PUBLICADO into review (EN_CUARENTENA); an already quarantined content stays
   * there. The domain counts this as a state change so optimistic locks notice it.
   */
  public Contenido enviarARevision(Instant ahora) {
    if (estado == EstadoContenido.EN_CUARENTENA) {
      return this;
    }
    return conEstado(EstadoContenido.EN_CUARENTENA, ultimaVersion, ahora);
  }

  /** Moves a content under review to PUBLICADO and records the published version number. */
  public Contenido publicar(int numeroVersion, Instant ahora) {
    if (estado != EstadoContenido.EN_CUARENTENA) {
      throw new IllegalStateException(
          "Only a content under review can be published, current state: " + estado);
    }
    if (numeroVersion != ultimaVersion + 1) {
      throw new IllegalArgumentException(
          "The published version must be the next sequential number");
    }
    return conEstado(EstadoContenido.PUBLICADO, numeroVersion, ahora);
  }

  /** Moves a draft, published or already quarantined content into EN_CUARENTENA. */
  public Contenido enCuarentena(Instant ahora) {
    if (estado == EstadoContenido.EN_CUARENTENA) {
      return this;
    }
    return conEstado(EstadoContenido.EN_CUARENTENA, ultimaVersion, ahora);
  }

  /**
   * True when a non-owner (student, representative or other actor) may see the content. Drafts and
   * quarantined contents are never visible, and a file content requires a released file.
   */
  public boolean visibleParaNoGestor(@Nullable EstadoArchivo archivo) {
    if (estado != EstadoContenido.PUBLICADO) {
      return false;
    }
    return tipo != TipoContenido.ARCHIVO || (archivo != null && archivo.liberado());
  }

  private Contenido conEstado(EstadoContenido nuevoEstado, int nuevaUltimaVersion, Instant ahora) {
    return new Contenido(
        id,
        tenantId,
        aulaId,
        unidadId,
        titulo,
        descripcion,
        tipo,
        contenidoTexto,
        url,
        archivoId,
        nuevoEstado,
        version + 1,
        nuevaUltimaVersion,
        autorId,
        creadoEn,
        ahora);
  }

  private static void validarCuerpo(
      TipoContenido tipo,
      @Nullable String contenidoTexto,
      @Nullable String url,
      @Nullable UUID archivoId) {
    switch (tipo) {
      case TEXTO -> {
        if (url != null || archivoId != null) {
          throw new IllegalArgumentException("A text content cannot carry a link or a file");
        }
        if (contenidoTexto == null) {
          throw new IllegalArgumentException("A text content requires contenidoTexto");
        }
        validarTexto(contenidoTexto, "contenidoTexto", MAX_TEXTO, false);
      }
      case ENLACE -> {
        if (contenidoTexto != null || archivoId != null) {
          throw new IllegalArgumentException("A link content cannot carry text or a file");
        }
        if (url == null) {
          throw new IllegalArgumentException("A link content requires url");
        }
        validarTexto(url, "url", MAX_URL, false);
        validarUrl(url);
      }
      case ARCHIVO -> {
        if (contenidoTexto != null || url != null) {
          throw new IllegalArgumentException("A file content cannot carry text or a link");
        }
        if (archivoId == null) {
          throw new IllegalArgumentException("A file content requires archivoId");
        }
      }
      default -> throw new IllegalArgumentException("Unsupported content type: " + tipo);
    }
  }

  private static void validarUrl(String url) {
    try {
      URI uri = URI.create(url);
      String scheme = uri.getScheme();
      if (scheme == null
          || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
          || uri.getHost() == null) {
        throw new IllegalArgumentException("The content link must be an absolute http(s) URL");
      }
    } catch (IllegalArgumentException exception) {
      if (exception.getMessage() != null && exception.getMessage().startsWith("The content link")) {
        throw exception;
      }
      throw new IllegalArgumentException("The content link is not a valid URL", exception);
    }
  }

  private static void validarTexto(String valor, String campo, int maximo, boolean permitirVacio) {
    if ((!permitirVacio && valor.isBlank()) || valor.length() > maximo) {
      throw new IllegalArgumentException(
          "The "
              + campo
              + " must be "
              + (permitirVacio ? "" : "non-blank and ")
              + "at most "
              + maximo
              + " characters");
    }
  }
}
