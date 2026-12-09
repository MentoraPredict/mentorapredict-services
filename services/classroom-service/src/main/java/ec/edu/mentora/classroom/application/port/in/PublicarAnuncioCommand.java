package ec.edu.mentora.classroom.application.port.in;

/** Command that publishes an announcement in a classroom. */
public record PublicarAnuncioCommand(String titulo, String contenido, boolean fijado) {

  public PublicarAnuncioCommand {
    if (titulo == null || titulo.isBlank() || contenido == null || contenido.isBlank()) {
      throw new IllegalArgumentException("The announcement title and content are required");
    }
  }
}
