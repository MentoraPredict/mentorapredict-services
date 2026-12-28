package ec.edu.mentora.content.domain;

/** Stable reasons recorded when a file or its upload saga moves content into quarantine. */
public final class MotivosArchivo {

  /** The antivirus revision did not release the file. */
  public static final String REVISION_NO_LIBERO = "The antivirus revision did not release the file";

  /** The file was removed without a more specific reason. */
  public static final String ELIMINADO_POR_DEFECTO = "The file was removed by file-service";

  /** The quarantine decision arrived without a usable reason. */
  public static final String DECISION_POR_DEFECTO = "Quarantine decision from file-service";

  /** No antivirus verdict arrived before the deadline, even after the retry. */
  public static final String VEREDICTO_VENCIDO =
      "The antivirus verdict did not arrive before the deadline";

  /** The signed upload link expired before the upload completed. */
  public static final String ENLACE_VENCIDO =
      "The signed upload link expired before the upload completed";

  private MotivosArchivo() {}
}
