package ec.edu.mentora.classroom.infrastructure.kafka;

import ec.edu.mentora.classroom.application.evento.ConsumidorParalelo;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Kafka input adapter of the section topic. */
@Component
public class ConsumidorParaleloKafka {

  private final ConsumidorParalelo consumidor;

  public ConsumidorParaleloKafka(ConsumidorParalelo consumidor) {
    this.consumidor = consumidor;
  }

  @KafkaListener(
      topics = "${aul.eventos.topicos.paralelo}",
      groupId = "${aul.eventos.grupos.paralelo}")
  public void consumir(ConsumerRecord<String, String> registro) {
    String valor = registro.value();
    if (valor != null) {
      consumidor.consumir(valor);
    }
  }
}
