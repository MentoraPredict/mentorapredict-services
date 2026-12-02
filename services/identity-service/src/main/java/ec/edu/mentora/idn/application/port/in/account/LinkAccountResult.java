package ec.edu.mentora.idn.application.port.in.account;

/** Outcomes of an attempted account link. */
public enum LinkAccountResult {
  CREATED,
  PERSON_NOT_CONFIRMED,
  ACCOUNT_NOT_CONFIRMED,
  ALREADY_LINKED
}
