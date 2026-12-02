package ec.edu.mentora.classroom.infrastructure.kafka;

import ec.edu.mentora.classroom.application.proyeccion.MensajeReplay;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;

/** Reads an inclusive offset range of one partition with a private consumer. */
final class LectorRango {

  private static final Duration ESPERA = Duration.ofMillis(200);

  private final Map<String, Object> opciones;

  LectorRango(Map<String, Object> opciones) {
    this.opciones = opciones;
  }

  List<MensajeReplay> leer(String topico, int particion, long desde, long hasta) {
    try (KafkaConsumer<String, String> consumidor = new KafkaConsumer<>(opciones)) {
      TopicPartition rango = new TopicPartition(topico, particion);
      consumidor.assign(List.of(rango));
      consumidor.seek(rango, desde);
      return leer(consumidor, rango, desde, hasta);
    }
  }

  private static List<MensajeReplay> leer(
      KafkaConsumer<String, String> consumidor, TopicPartition rango, long desde, long hasta) {
    Long finConocido = consumidor.endOffsets(List.of(rango)).get(rango);
    long fin = finConocido == null ? desde : finConocido;
    long limite = Math.min(hasta + 1, fin);
    List<MensajeReplay> mensajes = new ArrayList<>();
    while (consumidor.position(rango) < limite) {
      ConsumerRecords<String, String> registros = consumidor.poll(ESPERA);
      for (ConsumerRecord<String, String> registro : registros) {
        if (registro.offset() >= desde && registro.offset() <= hasta) {
          String valor = registro.value();
          if (valor != null) {
            mensajes.add(new MensajeReplay(registro.offset(), valor));
          }
        }
      }
      if (registros.isEmpty() && consumidor.position(rango) >= fin) {
        break;
      }
    }
    return mensajes;
  }
}
