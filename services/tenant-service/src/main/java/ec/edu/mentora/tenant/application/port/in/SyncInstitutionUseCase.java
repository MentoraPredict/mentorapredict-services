package ec.edu.mentora.tenant.application.port.in;

/** Installs the institution when it does not exist and publishes its state to the authorizer. */
public interface SyncInstitutionUseCase {

  /**
   * Does it once; the service repeats it so the state survives a loss of Valkey.
   *
   * @throws ec.edu.mentora.tenant.application.ServiceUnavailableException when identity-service has
   *     not published the installation, or the database or Valkey cannot answer
   */
  void execute();
}
