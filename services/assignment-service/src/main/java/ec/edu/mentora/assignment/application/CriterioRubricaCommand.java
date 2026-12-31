package ec.edu.mentora.assignment.application;

import java.math.BigDecimal;

/** One criterion supplied when a rubric is created or replaced. */
public record CriterioRubricaCommand(String descripcion, BigDecimal porcentaje) {}
