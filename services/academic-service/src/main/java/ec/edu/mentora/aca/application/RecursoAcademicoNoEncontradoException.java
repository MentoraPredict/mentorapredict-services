package ec.edu.mentora.aca.application;

/** Requested resource is absent from the current institution's structure. */
public class RecursoAcademicoNoEncontradoException extends RuntimeException {
  private static final long serialVersionUID = 1L;

  public RecursoAcademicoNoEncontradoException(String recurso) {
    super("Academic resource not found: " + recurso);
  }
}
