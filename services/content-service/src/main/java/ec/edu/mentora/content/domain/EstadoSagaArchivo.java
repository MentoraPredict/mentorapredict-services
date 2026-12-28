package ec.edu.mentora.content.domain;

/** Lifecycle of the signed upload and antivirus review saga of one file reference. */
public enum EstadoSagaArchivo {
  /** The signed PUT link was issued and the analysis request was sent. */
  ENLACE_EMITIDO,
  /** The upload was confirmed and the service still waits for the antivirus verdict. */
  EN_ANALISIS,
  /** The file was released and the content was published once. */
  PUBLICADO,
  /** The file was rejected, removed or its verdict timed out; the content stays hidden. */
  EN_CUARENTENA;

  /** True while the saga has not reached a verdict yet. */
  public boolean esperaVeredicto() {
    return this == ENLACE_EMITIDO || this == EN_ANALISIS;
  }

  /** True once the saga reached a terminal verdict. */
  public boolean resuelta() {
    return !esperaVeredicto();
  }
}
