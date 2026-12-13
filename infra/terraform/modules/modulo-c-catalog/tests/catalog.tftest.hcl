variables {}

run "exposes_canonical_catalogue" {
  command = plan

  assert {
    condition     = length(output.services) == 2
    error_message = "The QA catalogue enables only the functional AUL and ATT services."
  }

  assert {
    condition     = length(output.topics) == 6
    error_message = "The QA catalogue provisions only the six topics owned by AUL and ATT."
  }

  assert {
    condition     = output.services["AUL"].level == 1 && output.services["ATT"].level == 1
    error_message = "AUL and ATT are level 1 services."
  }

  assert {
    condition     = output.topics["mp.aul.unidad.v1"].partitions == 12
    error_message = "The classroom unit topic must use the canonical 12 partitions."
  }

  assert {
    condition     = output.topics["mp.att.asistencia.v1"].partitions == 24
    error_message = "The attendance topic must use the canonical 24 partitions."
  }

  assert {
    condition     = output.topics["mp.att.justificacion.v1"].partitions == 6
    error_message = "The justification topic must use the canonical 6 partitions."
  }
}

run "declares_aul_and_att_topic_access" {
  command = plan

  assert {
    condition = output.services["AUL"].produced_topics == [
      "mp.aul.aula.v1",
      "mp.aul.unidad.v1",
      "mp.aul.anuncio.v1",
      "mp.aul.actividad.v1"
    ]
    error_message = "AUL may produce only its four contract-owned topics."
  }

  assert {
    condition = output.services["AUL"].consumed_topics == [
      "mp.peo.persona.v1",
      "mp.enr.matricula.v1",
      "mp.aca.periodo.v1",
      "mp.aca.paralelo.v1",
      "mp.aca.distributivo.v1",
      "mp.aca.horario.v1"
    ]
    error_message = "AUL may consume only the six declared A/B inputs."
  }

  assert {
    condition = output.services["ATT"].produced_topics == [
      "mp.att.asistencia.v1",
      "mp.att.justificacion.v1"
    ]
    error_message = "ATT may produce only its two assigned topics."
  }

  assert {
    condition = output.services["ATT"].consumed_topics == [
      "mp.aul.aula.v1",
      "mp.peo.persona.v1"
    ]
    error_message = "ATT may consume only its two declared inputs."
  }

  assert {
    condition = alltrue(flatten([
      for service in values(output.services) : [
        for topic in concat(service.produced_topics, service.consumed_topics, service.lake_ingestion_topics) :
        !strcontains(topic, "*")
      ]
    ]))
    error_message = "No service may receive wildcard topic access."
  }

  assert {
    condition = output.topics["mp.aul.actividad.v1"].consumers == [] &&
      output.topics["mp.aul.actividad.v1"].lake_ingestion_consumers == []
    error_message = "Unimplemented RSK and ANL services must not be provisioned as consumers in this promotion."
  }
}
