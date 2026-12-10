package ec.edu.mentora.idn.application.port.out.account;

/** The passwords that are known to be compromised or too common to protect an account. */
public interface PasswordBlocklistPort {

  /** Ignores case: writing a common password in capitals does not make it uncommon. */
  boolean contains(char[] password);
}
