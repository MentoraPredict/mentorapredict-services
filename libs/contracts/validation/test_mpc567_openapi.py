"""MPC-567 contract checks. Requires PyYAML and jsonschema; no services are started."""
from pathlib import Path
import re
import unittest
import yaml
from jsonschema import Draft202012Validator, FormatChecker

ROOT = Path(__file__).resolve().parents[3]
OPENAPI = ROOT / 'libs/contracts/openapi'

class ContractChecks(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.api = yaml.safe_load((OPENAPI / 'people-service.yaml').read_text(encoding='utf-8'))
        cls.proto = (ROOT / 'libs/contracts/proto/academic-service/v1/academic-service.proto').read_text(encoding='utf-8')
        cls.ops = {op['operationId']: (path, method, op) for path, methods in cls.api['paths'].items() if path.startswith('/v1/academico/') for method, op in methods.items() if method in ('get', 'post', 'put')}

    def test_coverage_and_original_routes(self):
        expected = {'listarPeriodosAcademicos','crearPeriodoAcademico','obtenerPeriodoAcademico','actualizarPeriodoAcademico','activarPeriodoAcademico','cerrarPeriodoAcademico','anularPeriodoAcademico','listarNivelesAcademicos','crearNivelAcademico','actualizarNivelAcademico','listarCursosAcademicos','crearCursoAcademico','obtenerCursoAcademico','actualizarCursoAcademico','listarParalelosAcademicos','crearParaleloAcademico','obtenerParaleloAcademico','abrirParaleloAcademico','cerrarParaleloAcademico','actualizarCupoAcademico','consultarEstructuraAcademica'}
        self.assertEqual(set(self.ops), expected)
        self.assertEqual(len(re.findall(r'\brpc\s+\w+\s*\(', self.proto)), 21)
        self.assertIn('/v1/personas', self.api['paths'])
        self.assertIn('/v1/personas/{estudianteId}/representantes', self.api['paths'])

    def test_routes_parameters_responses_and_refs(self):
        for other in ('identity-service.yaml','classroom-service.yaml','attendance-service.yaml'):
            existing = yaml.safe_load((OPENAPI / other).read_text(encoding='utf-8'))['paths']
            self.assertFalse(set(p for p, _, _ in self.ops.values()) & set(existing))
        for path, method, op in self.ops.values():
            self.assertEqual(set(re.findall(r'{(\w+)}', path)), {p['name'] for p in op.get('parameters', []) if p['in'] == 'path'})
            self.assertTrue({'400','401','403','404','409','503'} <= set(op['responses']))
        def visit(value):
            if isinstance(value, dict):
                if '$ref' in value:
                    node = self.api
                    for part in value['$ref'].removeprefix('#/').split('/'):
                        node = node[part.replace('~1','/').replace('~0','~')]
                for v in value.values(): visit(v)
            elif isinstance(value,list):
                for v in value: visit(v)
        visit(self.api)

    def test_schema_examples_and_boundaries(self):
        schemas = self.api['components']['schemas']
        for name in ('AcademicoCrearPeriodo','AcademicoVersionEsperada'):
            schema = schemas[name]
            Draft202012Validator(schema, format_checker=FormatChecker()).validate(schema['example'])
        v = Draft202012Validator(schemas['AcademicoVersionEsperada'])
        self.assertTrue(v.is_valid({'versionEsperada': 0}))
        self.assertFalse(v.is_valid({}))
        self.assertFalse(v.is_valid({'versionEsperada': -1}))
        for name in ('AcademicoCrearCurso','AcademicoCrearNivel','AcademicoCrearParalelo'):
            Draft202012Validator.check_schema(schemas[name])
        for oid in ('listarPeriodosAcademicos','listarNivelesAcademicos','listarCursosAcademicos','listarParalelosAcademicos'):
            size = next(p['schema'] for p in self.ops[oid][2]['parameters'] if p['name'] == 'tamano')
            self.assertEqual((size['minimum'],size['maximum'],size['default']), (0,200,50))

if __name__ == '__main__':
    unittest.main()
