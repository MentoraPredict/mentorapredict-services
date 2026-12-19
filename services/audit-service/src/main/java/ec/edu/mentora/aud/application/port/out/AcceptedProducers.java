package ec.edu.mentora.aud.application.port.out;

/** The services allowed to write to the audit topic. */
public interface AcceptedProducers {
  boolean accepts(String producer);
}
