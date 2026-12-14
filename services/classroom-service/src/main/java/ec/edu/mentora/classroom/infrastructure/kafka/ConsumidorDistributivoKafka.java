package ec.edu.mentora.classroom.infrastructure.kafka;

import ec.edu.mentora.classroom.application.evento.ConsumidorDistributivo;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Kafka input adapter of the teaching-distribution topic. */
@Component
public class ConsumidorDistributivoKafka {

  private final ConsumidorDistributivo consumidor;

  public ConsumidorDistributivoKafka(ConsumidorDistributivo consumidor) {
    this.consumidor = consumidor;
  }

  @KafkaListener(
      topics = "${aul.eventos.topicos.distributivo}",
      groupId = "${aul.eventos.grupos.distributivo}")
  public void consumir(ConsumerRecord<String, String> registro) {
    String valor = registro.value();
    if (valor != null) {
      consumidor.consumir(valor);
    }
  }
}
