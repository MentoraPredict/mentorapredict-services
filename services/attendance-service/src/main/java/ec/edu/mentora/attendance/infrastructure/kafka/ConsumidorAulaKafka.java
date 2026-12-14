package ec.edu.mentora.attendance.infrastructure.kafka;

import ec.edu.mentora.attendance.application.evento.ConsumidorAula;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Kafka input adapter of the classroom topic. */
@Component
public class ConsumidorAulaKafka {

  private final ConsumidorAula consumidor;

  public ConsumidorAulaKafka(ConsumidorAula consumidor) {
    this.consumidor = consumidor;
  }

  @KafkaListener(topics = "${att.eventos.topicos.aula}", groupId = "${att.eventos.grupos.aula}")
  public void consumir(ConsumerRecord<String, String> registro) {
    String valor = registro.value();
    if (valor != null) {
      consumidor.consumir(valor);
    }
  }
}
