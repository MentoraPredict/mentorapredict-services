# Propuesta hist?rica ACA (MPC-569)

No aprobada ni activa. Sus nombres completos colisionan con los contratos vigentes de per?odo y paralelo. Se conserva ?nicamente para revisi?n y no debe utilizarse para generar o registrar esquemas.

```text
// Candidate payloads, pending review. Topic, envelope and consumers are not approved.
// Calendar dates are ISO 8601 YYYY-MM-DD. Identifiers are canonical UUID strings.
@namespace("mentora.aca.v1")
protocol EstructuraAcademicaEvents {
  /** Planned period becomes active. */
  record PeriodoAbierto {
    string periodoId;
    string fechaInicio;
    string fechaFin;
  }

  /** A group is created within an academic period and course. */
  record ParaleloCreado {
    string paraleloId;
    string periodoId;
    string cursoId;
    int capacidad;
    long version;
  }
}

```
