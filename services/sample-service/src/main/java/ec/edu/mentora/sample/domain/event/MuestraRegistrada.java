package ec.edu.mentora.sample.domain.event;

import java.time.Instant;
import java.util.Objects;

/** Domain fact corresponding to the example event payload; no broker details. */
public record MuestraRegistrada(String id, String nombre, Instant registradaEn) {
  public MuestraRegistrada {
    Objects.requireNonNull(id);
    Objects.requireNonNull(nombre);
    Objects.requireNonNull(registradaEn);
  }
}
