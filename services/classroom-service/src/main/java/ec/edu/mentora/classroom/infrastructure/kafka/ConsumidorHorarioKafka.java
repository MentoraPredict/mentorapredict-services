package ec.edu.mentora.classroom.infrastructure.kafka;

import ec.edu.mentora.classroom.application.evento.ConsumidorHorario;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Kafka input adapter of the schedule topic. */
@Component
public class ConsumidorHorarioKafka {

  private final ConsumidorHorario consumidor;

  public ConsumidorHorarioKafka(ConsumidorHorario consumidor) {
    this.consumidor = consumidor;
  }

  @KafkaListener(
      topics = "${aul.eventos.topicos.horario}",
      groupId = "${aul.eventos.grupos.horario}")
  public void consumir(ConsumerRecord<String, String> registro) {
    String valor = registro.value();
    if (valor != null) {
      consumidor.consumir(valor);
    }
  }
}
