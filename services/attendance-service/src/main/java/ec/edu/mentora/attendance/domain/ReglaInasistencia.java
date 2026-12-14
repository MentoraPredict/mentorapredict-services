package ec.edu.mentora.attendance.domain;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Absence rules of one institution.
 *
 * <p>RN-049 bounds the days in which the author may still correct a record; RN-051 defines the
 * consecutive absences that raise an alert. The percentages drive the attendance summary warnings.
 */
public record ReglaInasistencia(
    UUID tenantId,
    int diasCorreccion,
    int diasFaltaConsecutiva,
    int umbralPreaviso,
    int umbralCritico,
    long version,
    Instant actualizadaEn,
    @Nullable UUID actualizadaPor) {

  public static final int DIAS_CORRECCION_POR_DEFECTO = 3;
  public static final int DIAS_FALTA_CONSECUTIVA_POR_DEFECTO = 3;
  public static final int UMBRAL_PREAVISO_POR_DEFECTO = 85;
  public static final int UMBRAL_CRITICO_POR_DEFECTO = 70;

  public ReglaInasistencia {
    if (tenantId == null || actualizadaEn == null) {
      throw new IllegalArgumentException("Absence rules require an institution and an instant");
    }
    exigirRango(diasCorreccion, 0, 30, "The correction window must be between 0 and 30 days");
    exigirRango(diasFaltaConsecutiva, 2, 10, "The absence alert must be between 2 and 10 days");
    exigirRango(umbralPreaviso, 0, 100, "The attendance thresholds must be percentages");
    exigirRango(umbralCritico, 0, 100, "The attendance thresholds must be percentages");
    if (umbralCritico > umbralPreaviso) {
      throw new IllegalArgumentException("The critical threshold cannot exceed the warning one");
    }
    if (version < 0) {
      throw new IllegalArgumentException("The rules version cannot be negative");
    }
  }

  private static void exigirRango(int valor, int minimo, int maximo, String mensaje) {
    if (valor < minimo || valor > maximo) {
      throw new IllegalArgumentException(mensaje);
    }
  }

  /** Institutional defaults, returned while no rule has been stored. */
  public static ReglaInasistencia porDefecto(UUID tenantId, Instant ahora) {
    return new ReglaInasistencia(
        tenantId,
        DIAS_CORRECCION_POR_DEFECTO,
        DIAS_FALTA_CONSECUTIVA_POR_DEFECTO,
        UMBRAL_PREAVISO_POR_DEFECTO,
        UMBRAL_CRITICO_POR_DEFECTO,
        0L,
        ahora,
        null);
  }

  public ReglaInasistencia conVersion(long nuevaVersion, Instant ahora, @Nullable UUID editor) {
    return new ReglaInasistencia(
        tenantId,
        diasCorreccion,
        diasFaltaConsecutiva,
        umbralPreaviso,
        umbralCritico,
        nuevaVersion,
        ahora,
        editor);
  }

  public boolean alcanzaAlerta(int faltasConsecutivas) {
    return faltasConsecutivas >= diasFaltaConsecutiva;
  }

  public boolean enPreaviso(int porcentajeAsistencia) {
    return porcentajeAsistencia < umbralPreaviso;
  }

  public boolean enNivelCritico(int porcentajeAsistencia) {
    return porcentajeAsistencia < umbralCritico;
  }
}
