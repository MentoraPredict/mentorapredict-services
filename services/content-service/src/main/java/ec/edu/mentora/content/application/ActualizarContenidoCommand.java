package ec.edu.mentora.content.application;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Input of the metadata PATCH use case; null values keep the current field. */
public record ActualizarContenidoCommand(
    @Nullable String titulo,
    @Nullable String descripcion,
    @Nullable String contenidoTexto,
    @Nullable String url,
    @Nullable UUID archivoId) {}
