package ec.edu.mentora.peo.application.port.out;

import ec.edu.mentora.peo.application.evento.EventoPeo;

public interface OutboxEventPort {
  void registrar(EventoPeo evento);
}
