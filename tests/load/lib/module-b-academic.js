// Contract-level predicates; these do not imply cryptographic or tenant verification.
const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
export function validPeriod(p) {
  return !!p && uuid.test(p.id) && typeof p.codigo === 'string' && !!p.codigo.trim() &&
    typeof p.nombre === 'string' && !!p.nombre.trim() && /^\d{4}-\d{2}-\d{2}$/.test(p.fechaInicio) &&
    /^\d{4}-\d{2}-\d{2}$/.test(p.fechaFin) && p.fechaInicio <= p.fechaFin &&
    ['PLANIFICADO', 'ACTIVO', 'CERRADO', 'ANULADO'].includes(p.estado) && Number.isSafeInteger(p.version) && p.version >= 0;
}
export function validPage(page) {
  return !!page && Array.isArray(page.elementos) && page.elementos.every(validPeriod) && typeof page.siguienteToken === 'string';
}
export function validStructure(data, fixture) {
  if (!data || !['periodos', 'niveles', 'cursos', 'paralelos'].every((key) => Array.isArray(data[key]))) return false;
  const period = data.periodos.find((x) => x && x.id === fixture.period);
  const level = data.niveles.find((x) => x && x.id === fixture.level);
  const course = data.cursos.find((x) => x && x.id === fixture.course);
  const group = data.paralelos.find((x) => x && x.id === fixture.group);
  return validPeriod(period) && !!level && !!course && !!group && course.nivelId === level.id &&
    group.periodoId === period.id && group.cursoId === course.id && !!group.cupo &&
    Number.isInteger(group.cupo.total) && group.cupo.total > 0 && Number.isInteger(group.cupo.ocupado) &&
    group.cupo.ocupado >= 0 && group.cupo.ocupado <= group.cupo.total;
}
export function validNextPage(first, second) {
  return validPage(first) && first.elementos.length === 1 && !!first.siguienteToken &&
    validPage(second) && second.elementos.length === 1 && first.elementos[0].id !== second.elementos[0].id &&
    first.siguienteToken !== second.siguienteToken;
}
