package ec.edu.mentora.classroom.application.replay;

import ec.edu.mentora.classroom.application.evento.TopicoAul;

/** Outcome of a replay range. */
public record ResultadoReplay(
    TopicoAul topico, int particion, long desde, long hasta, int leidos, int aplicados) {}
