-- Datos de referencia necesarios para crear preguntas, evaluaciones y cuestionarios.
INSERT INTO "TipoCompetencia" ("idTipoCompetencia", nombre)
SELECT tipo, tipo FROM unnest(ARRAY['TECNICA', 'ACTITUDINAL']) AS tipo;

INSERT INTO "TipoPregunta" ("idTipoPregunta", nombre)
SELECT tipo, tipo FROM unnest(ARRAY['OPCION_MULTIPLE', 'VERDADERO_FALSO', 'ESCALA']) AS tipo;

INSERT INTO "EstadoCuestionario" ("idEstadoCuestionario", nombre)
SELECT estado, estado FROM unnest(ARRAY[
  'PENDIENTE', 'ACTIVO', 'EN_CURSO', 'COMPLETADO', 'INCOMPLETO', 'SIN_CONTESTAR'
]) AS estado;

INSERT INTO "Consultor" ("nombreUsuario", "tipoAcceso") VALUES ('CONSULTOR', 'CONSULTOR');

INSERT INTO "ConfiguracionSistema" ("idConfiguracionSistema", "instruccionesCuestionario",
                                   "tiempoMaximoMinutos", "cantidadAccesosMaximos")
VALUES (1, 'Respondé todas las preguntas de cada bloque antes de avanzar. Los bloques confirmados quedan cerrados. Podés salir y retomar con la misma clave.', 60, 3);

-- Empresas, puestos y competencias requeridas.
INSERT INTO "Empresa" (nombre) VALUES ('Empresa A'), ('TechCorp');

INSERT INTO "Puesto" (codigo, nombre, "descripción", activo, "idEmpresa") VALUES
  ('PST-001', 'Analista de sistemas', 'Análisis funcional', TRUE,
   (SELECT "idEmpresa" FROM "Empresa" WHERE nombre = 'TechCorp')),
  ('PST-002', 'Asistente administrativo', 'Administración', TRUE,
   (SELECT "idEmpresa" FROM "Empresa" WHERE nombre = 'Empresa A'));

INSERT INTO "Competencia" ("idCompetencia", nombre, descripcion, activo, "idTipoCompetencia", comportamiento) VALUES
  (1, 'Trabajo en equipo', '', TRUE, 'ACTITUDINAL', 'Trabajo en equipo'),
  (2, 'Comunicación', '', TRUE, 'ACTITUDINAL', 'Comunicación'),
  (3, 'Planificación', '', TRUE, 'ACTITUDINAL', 'Planificación');

INSERT INTO requiere (codigo, "idCompetencia", "puntajeMinimo") VALUES
  ('PST-001', 1, 5), ('PST-001', 2, 5), ('PST-001', 3, 5), ('PST-002', 1, 4);

INSERT INTO "Factor" ("idFactor", "idCompetencia", nombre, descripcion, "nroOrden", activo) VALUES
  (1, 1, 'Cooperación', '', 1, TRUE),
  (2, 2, 'Claridad', '', 1, TRUE),
  (3, 3, 'Prioridades', '', 1, TRUE);

-- El CU021 toma los conjuntos de preguntas reales. Cada una tiene sus propias opciones.
WITH preguntas AS (
  INSERT INTO "Pregunta" ("idFactor", "idTipoPregunta", nombre, enunciado, descripcion, activo) VALUES
    (1, 'OPCION_MULTIPLE', 'COOPERACIÓN 1', '¿CÓMO ORGANIZÁS UNA TAREA COMPARTIDA?', '', TRUE),
    (1, 'VERDADERO_FALSO', 'COOPERACIÓN 2', 'ESCUCHAR A AMBAS PARTES AYUDA A RESOLVER UN DESACUERDO.', '', TRUE),
    (2, 'VERDADERO_FALSO', 'CLARIDAD 1', 'AL COMUNICAR UN CAMBIO DE ALCANCE CONVIENE EXPLICAR QUÉ TAREAS AFECTA.', '', TRUE),
    (2, 'ESCALA', 'CLARIDAD 2', '¿CON QUÉ FRECUENCIA CONFIRMÁS QUE SE ENTENDIÓ EL MENSAJE?', '', TRUE),
    (3, 'OPCION_MULTIPLE', 'PRIORIDADES 1', '¿CÓMO PRIORIZÁS UNA ENTREGA URGENTE?', '', TRUE),
    (3, 'ESCALA', 'PRIORIDADES 2', '¿CON QUÉ FRECUENCIA ESTIMÁS EL ESFUERZO ANTES DE PLANIFICAR UNA TAREA?', '', TRUE)
  RETURNING "idPregunta", "idTipoPregunta"
)
INSERT INTO "OpcionRespuesta" ("idPregunta", "versionOpciones", texto, puntaje, orden, activo)
SELECT p."idPregunta", 1, o.texto, o.puntaje, o.orden, TRUE
FROM preguntas p JOIN (VALUES
  ('OPCION_MULTIPLE', 'Acuerdo prioridades y plazos con el equipo', 10, 1),
  ('OPCION_MULTIPLE', 'Empiezo por la tarea más corta', 0, 2),
  ('OPCION_MULTIPLE', 'Espero a que alguien me asigne una tarea', 0, 3),
  ('VERDADERO_FALSO', 'Verdadero', 10, 1),
  ('VERDADERO_FALSO', 'Falso', 0, 2),
  ('ESCALA', 'Siempre', 10, 1),
  ('ESCALA', 'Casi siempre', 0, 2),
  ('ESCALA', 'A veces', 0, 3),
  ('ESCALA', 'Nunca', 0, 4)
) AS o(tipo, texto, puntaje, orden) ON o.tipo = p."idTipoPregunta"
ORDER BY p."idPregunta", o.orden;

INSERT INTO "Candidato" ("nroCandidato", apellido, nombre, "tipoDocumento", "nroDocumento", email, activo, eliminado) VALUES
  (101, 'Pérez', 'Ana', 'DNI', '39214560', '', TRUE, FALSE),
  (102, 'López', 'Juan', 'DNI', '40156232', '', TRUE, FALSE),
  (103, 'Gómez', 'Lucía', 'DNI', '38974211', '', TRUE, FALSE),
  (104, 'Pérez', 'Martín', 'DNI', '41245789', '', TRUE, FALSE);
