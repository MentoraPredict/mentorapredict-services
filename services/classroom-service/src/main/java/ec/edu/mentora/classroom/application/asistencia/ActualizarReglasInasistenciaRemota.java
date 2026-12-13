package ec.edu.mentora.classroom.application.asistencia;

/** New values of the institution absence rules. */
public record ActualizarReglasInasistenciaRemota(
    int diasCorreccion,
    int diasFaltaConsecutiva,
    int umbralPreaviso,
    int umbralCritico,
    long versionEsperada,
    String autorizacion) {}
