package ec.edu.mentora.idn.application.port.out.account;

/** Makes the passwords the system gives before a person chooses their own. */
public interface TemporaryPasswordPort {

  /** A new password nobody can guess; whoever asks for it must erase it after use. */
  char[] next();
}
