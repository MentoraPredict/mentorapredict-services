package ec.edu.mentora.peo;

import ec.edu.mentora.peo.application.evento.EventoPeo;
import ec.edu.mentora.peo.application.evento.EventosPeo;
import ec.edu.mentora.peo.application.evento.ValidacionEventoPeo;
import ec.edu.mentora.peo.domain.VinculoEstudianteRepresentante;
import ec.edu.mentora.platform.tenant.TenantContext;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import tools.jackson.databind.json.JsonMapper;

/** Exports real PEO events and Java validation results to the existing Python Avro tooling. */
public final class ValidacionAvroPeoPrueba {
  private ValidacionAvroPeoPrueba() {}

  public static void main(String[] args) throws Exception {
    if (args.length != 2) {
      throw new IllegalArgumentException("Expected Python executable and Avro Tools jar");
    }
    Path archivo = Files.createTempFile("peo-avro-contract-", ".json");
    try {
      Files.writeString(archivo, JsonMapper.builder().build().writeValueAsString(casos()));
      Process proceso =
          new ProcessBuilder(
                  args[0],
                  "services/people-service/src/test/avro/validar_eventos_peo.py",
                  args[1],
                  archivo.toString())
              .inheritIO()
              .start();
      if (proceso.waitFor() != 0) {
        throw new IllegalStateException("PEO Avro contract validation failed");
      }
    } finally {
      TenantContext.clear();
      Files.deleteIfExists(archivo);
    }
  }

  private static List<Map<String, Object>> casos() {
    UUID persona = UUID.randomUUID();
    UUID representante = UUID.randomUUID();
    TenantContext.set(UUID.randomUUID());
    EventosPeo eventos = new EventosPeo(UUID::randomUUID, Clock.systemUTC());
    List<EventoPeo> producidos =
        List.of(
            eventos.personaRegistrada(persona, "ACTIVA"),
            eventos.datosPersonalesActualizados(persona, "ACTIVA"),
            eventos.perfilEstudianteRegistrado(persona, "ACTIVO"),
            eventos.perfilDocenteRegistrado(persona, "ACTIVO"),
            eventos.perfilRepresentanteRegistrado(persona, "ACTIVO"),
            eventos.vinculoFamiliarRegistrado(
                new VinculoEstudianteRepresentante(
                    persona,
                    representante,
                    VinculoEstudianteRepresentante.TipoVinculo.MADRE,
                    true)));
    List<Map<String, Object>> resultado = new ArrayList<>();
    for (EventoPeo evento : producidos) {
      agregar(resultado, evento, evento.data());
      for (String campo : evento.data().keySet()) {
        Map<String, Object> ausente = new HashMap<>(evento.data());
        ausente.remove(campo);
        agregar(resultado, evento, ausente);
        Map<String, Object> incorrecto = new HashMap<>(evento.data());
        incorrecto.put(campo, evento.data().get(campo) instanceof Boolean ? "true" : 42);
        agregar(resultado, evento, incorrecto);
      }
      Map<String, Object> adicional = new HashMap<>(evento.data());
      adicional.put("datosCifrados", "synthetic");
      agregar(resultado, evento, adicional);
    }
    return resultado;
  }

  private static void agregar(
      List<Map<String, Object>> casos, EventoPeo base, Map<String, Object> data) {
    EventoPeo candidato =
        new EventoPeo(
            base.id(),
            base.tenantId(),
            base.correlationId(),
            base.tipo(),
            base.agregadoId(),
            base.schemaVersion(),
            base.occurredAt(),
            data);
    boolean aceptado;
    try {
      ValidacionEventoPeo.validar(candidato);
      aceptado = true;
    } catch (IllegalArgumentException invalid) {
      aceptado = false;
    }
    casos.add(Map.of("tipo", base.tipo(), "data", data, "javaAcepta", aceptado));
  }
}
