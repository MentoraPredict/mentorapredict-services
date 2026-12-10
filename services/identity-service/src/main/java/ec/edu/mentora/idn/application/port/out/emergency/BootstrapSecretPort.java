package ec.edu.mentora.idn.application.port.out.emergency;

/** The secret set at installation to create the first emergency administrator. */
public interface BootstrapSecretPort {
  /** False when the installation set no secret or the given one is not it. */
  boolean matches(String secret);
}
