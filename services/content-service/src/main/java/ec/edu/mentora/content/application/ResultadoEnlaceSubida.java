package ec.edu.mentora.content.application;

import ec.edu.mentora.content.application.port.out.FirmadorEnlacesSubida.EnlaceFirmado;
import ec.edu.mentora.content.domain.SagaArchivo;

/** Signed upload link issued for a content file together with its saga. */
public record ResultadoEnlaceSubida(SagaArchivo saga, EnlaceFirmado enlace) {}
