package ec.edu.mentora.tenant.interfaces.rest;

import ec.edu.mentora.tenant.application.port.in.ParameterUseCase.Current;
import ec.edu.mentora.tenant.application.port.in.ParameterUseCase.NewVersion;
import ec.edu.mentora.tenant.domain.parameter.ArchivedVersion;
import ec.edu.mentora.tenant.domain.parameter.GradingPeriods;
import ec.edu.mentora.tenant.domain.parameter.ParameterHistory.Dated;
import ec.edu.mentora.tenant.domain.parameter.ParameterValue;
import ec.edu.mentora.tenant.domain.parameter.ParameterVersion;
import ec.edu.mentora.tenant.domain.parameter.PeriodType;
import ec.edu.mentora.tenant.interfaces.rest.model.GradingPeriodsType;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Turns the parameters of the domain into the bodies of the contract, and the other way round. */
final class ParameterMapper {
  private ParameterMapper() {}

  static ec.edu.mentora.tenant.interfaces.rest.model.ParameterList list(List<Current> current) {
    return new ec.edu.mentora.tenant.interfaces.rest.model.ParameterList(
        current.stream().map(ParameterMapper::parameter).toList());
  }

  /** The versions that count and the archived ones, from the oldest start. */
  static ec.edu.mentora.tenant.interfaces.rest.model.ParameterHistory history(
      ec.edu.mentora.tenant.domain.parameter.ParameterHistory history,
      List<ArchivedVersion> archived) {
    List<ec.edu.mentora.tenant.interfaces.rest.model.ParameterVersion> versions =
        new ArrayList<>(history.all().stream().map(ParameterMapper::version).toList());
    archived.stream().map(ParameterMapper::archived).forEach(versions::add);
    versions.sort(
        Comparator.comparing(
            ec.edu.mentora.tenant.interfaces.rest.model.ParameterVersion::getValidFrom));
    return new ec.edu.mentora.tenant.interfaces.rest.model.ParameterHistory(
        code(history.code()), List.copyOf(versions));
  }

  /** An archived version: it has no last day, because it never rules. */
  static ec.edu.mentora.tenant.interfaces.rest.model.ParameterVersion archived(
      ArchivedVersion archived) {
    ParameterVersion version = archived.version();
    return new ec.edu.mentora.tenant.interfaces.rest.model.ParameterVersion(
            code(version.code()),
            value(version.value()),
            version.validFrom(),
            version.createdAt().atOffset(ZoneOffset.UTC))
        .createdBy(version.authorId())
        .supportingDocument(version.supportingDocument())
        .archivedBy(archived.archivedBy())
        .archivedAt(archived.archivedAt().atOffset(ZoneOffset.UTC));
  }

  static ec.edu.mentora.tenant.interfaces.rest.model.ParameterVersion version(Dated dated) {
    ParameterVersion version = dated.version();
    return new ec.edu.mentora.tenant.interfaces.rest.model.ParameterVersion(
            code(version.code()),
            value(version.value()),
            version.validFrom(),
            version.createdAt().atOffset(ZoneOffset.UTC))
        .validUntil(dated.validUntil())
        .createdBy(version.authorId())
        .supportingDocument(version.supportingDocument());
  }

  /** The value the caller asks for; it must be the kind of value of the parameter. */
  static NewVersion newVersion(ec.edu.mentora.tenant.interfaces.rest.model.ParameterChange change) {
    ec.edu.mentora.tenant.interfaces.rest.model.ParameterValue value =
        Objects.requireNonNull(change.getValue());
    return new NewVersion(
        new GradingPeriods(
            Objects.requireNonNull(value.getCount()),
            PeriodType.valueOf(Objects.requireNonNull(value.getType()).name())),
        Objects.requireNonNull(change.getValidFrom()),
        change.getSupportingDocument());
  }

  private static ec.edu.mentora.tenant.interfaces.rest.model.Parameter parameter(Current current) {
    Dated now = current.current();
    return new ec.edu.mentora.tenant.interfaces.rest.model.Parameter(
            code(current.code()),
            current.scheduled().stream().map(ParameterMapper::version).toList())
        .current(now == null ? null : version(now));
  }

  private static ec.edu.mentora.tenant.interfaces.rest.model.ParameterValue value(
      ParameterValue value) {
    return switch (value) {
      case GradingPeriods periods ->
          new ec.edu.mentora.tenant.interfaces.rest.model.ParameterValue(
              periods.count(), GradingPeriodsType.valueOf(periods.type().name()));
    };
  }

  private static ec.edu.mentora.tenant.interfaces.rest.model.ParameterCode code(
      ec.edu.mentora.tenant.domain.parameter.ParameterCode code) {
    return ec.edu.mentora.tenant.interfaces.rest.model.ParameterCode.valueOf(code.name());
  }
}
