package ec.edu.mentora.assignment.application;

import ec.edu.mentora.assignment.domain.Tarea;

/**
 * Result of creating or publishing an assignment.
 *
 * @param tarea the created or published assignment
 * @param creado true when this call produced the change, false for an idempotent replay
 */
public record ResultadoTarea(Tarea tarea, boolean creado) {}
