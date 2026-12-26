package ec.edu.mentora.content.application;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Optional overrides applied to the working copy when publishing a new version. */
public record PublicarVersionCommand(
    @Nullable String contenidoTexto, @Nullable String url, @Nullable UUID archivoId) {}
