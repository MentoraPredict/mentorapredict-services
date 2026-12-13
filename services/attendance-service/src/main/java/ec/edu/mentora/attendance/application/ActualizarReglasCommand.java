package ec.edu.mentora.attendance.application;

/** New values of the institution absence rules. */
public record ActualizarReglasCommand(
    int diasCorreccion,
    int diasFaltaConsecutiva,
    int umbralPreaviso,
    int umbralCritico,
    long versionEsperada) {}
