package ec.edu.mentora.aud.application.port.out;

/** Counts the messages that were not accepted. It keeps the reason and never the message. */
public interface RejectionLog {
  void add(String source, String reason);
}
