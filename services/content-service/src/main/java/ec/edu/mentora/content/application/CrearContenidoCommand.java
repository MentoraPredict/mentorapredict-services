package ec.edu.mentora.content.application;

import ec.edu.mentora.content.domain.TipoContenido;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Input of the create-content use case. */
public record CrearContenidoCommand(
    UUID aulaId,
    UUID unidadId,
    String titulo,
    @Nullable String descripcion,
    TipoContenido tipo,
    @Nullable String contenidoTexto,
    @Nullable String url,
    @Nullable UUID archivoId) {}
