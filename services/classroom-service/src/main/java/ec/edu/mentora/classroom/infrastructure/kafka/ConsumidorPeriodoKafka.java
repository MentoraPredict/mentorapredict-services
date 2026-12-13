package ec.edu.mentora.classroom.infrastructure.kafka;

import ec.edu.mentora.classroom.application.evento.ConsumidorPeriodo;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Kafka input adapter of the academic-period topic. */
@Component
public class ConsumidorPeriodoKafka {

  private final ConsumidorPeriodo consumidor;

  public ConsumidorPeriodoKafka(ConsumidorPeriodo consumidor) {
    this.consumidor = consumidor;
  }

  @KafkaListener(
      topics = "${aul.eventos.topicos.periodo}",
      groupId = "${aul.eventos.grupos.periodo}")
  public void consumir(ConsumerRecord<String, String> registro) {
    String valor = registro.value();
    if (valor != null) {
      consumidor.consumir(valor);
    }
  }
}
