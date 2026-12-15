package ec.edu.mentora.tenant.domain.parameter;

/**
 * What a parameter is set to. Each parameter has its own kind of value, and a value can only exist
 * inside the range that its parameter allows.
 */
public sealed interface ParameterValue permits GradingPeriods {

  /** The parameter this value belongs to. */
  ParameterCode code();
}
