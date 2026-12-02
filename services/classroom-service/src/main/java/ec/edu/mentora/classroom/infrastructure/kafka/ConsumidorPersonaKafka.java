package ec.edu.mentora.classroom.infrastructure.kafka;

import ec.edu.mentora.classroom.application.evento.ConsumidorPersona;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Kafka input adapter of the person topic. */
@Component
public class ConsumidorPersonaKafka {

  private final ConsumidorPersona consumidor;

  public ConsumidorPersonaKafka(ConsumidorPersona consumidor) {
    this.consumidor = consumidor;
  }

  @KafkaListener(
      topics = "${aul.eventos.topicos.persona}",
      groupId = "${aul.eventos.grupos.persona}")
  public void consumir(ConsumerRecord<String, String> registro) {
    String valor = registro.value();
    if (valor != null) {
      consumidor.consumir(valor);
    }
  }
}
