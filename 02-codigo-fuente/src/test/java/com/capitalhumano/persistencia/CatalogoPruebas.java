package com.capitalhumano.persistencia;

import com.capitalhumano.modelo.Candidato;
import com.capitalhumano.modelo.Cuestionario;
import java.util.function.Consumer;
import com.capitalhumano.modelo.Evaluacion;
import java.util.List;

/** Datos de CU021, CU026 y CU028 en un esquema de prueba aislado de PostgreSQL. */
public final class CatalogoPruebas {
    private CatalogoPruebas() {}

    /** Cada caso arranca con las mismas filas aunque otro haya guardado preguntas. */
    public static void aislar(BaseSQL db, Runnable prueba) {
        db.ejecutar("SAVEPOINT caso");
        try {
            prueba.run();
        } finally {
            db.ejecutar("ROLLBACK TO SAVEPOINT caso");
            db.ejecutar("RELEASE SAVEPOINT caso");
        }
    }

    public static void candidato(BaseSQL db, Candidato c) {
        db.ejecutar("""
                INSERT INTO "Candidato" ("nroCandidato", apellido, nombre, "tipoDocumento", "nroDocumento",
                    "fechaNacimiento", genero, nacionalidad, escolaridad, email, activo, eliminado)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT ("nroCandidato") DO NOTHING
                """, c.getNroCandidato(), c.getApellido(), c.getNombre(), c.getTipoDocumento(), c.getNroDocumento(),
                BaseSQL.milis(c.getFechaNacimiento()), c.getGenero(), c.getNacionalidad(), c.getEscolaridad(),
                c.getEmail(), c.getActivo(), c.getEliminado());
    }

    /** CU028 lee resultados ya calculados. CU026 prueba el cálculo y los detalles por factor. */
    public static void resultado(BaseSQL db, Cuestionario q, double puntaje) {
        var requisito = q.getPuesto().getCompetenciasRequeridas().getFirst();
        double minimo = requisito.getPuntajeMinimo();
        long id = db.insertar("""
                INSERT INTO "Resultado" ("idCuestionario", "puntajeObtenido", "puntajeRequerido",
                    activo, cumplimiento, "fechaCalculo") VALUES (?, ?, ?, true, ?, ?) RETURNING "idResultado"
                """, q.getId(), puntaje, minimo, puntaje >= minimo, System.currentTimeMillis());
        db.ejecutar("""
                INSERT INTO "ResultadoCompetencia" ("idResultado", "idCompetencia", "puntajeObtenido", "cumpleMinimo")
                VALUES (?, ?, ?, ?)
                """, id, requisito.getCompetencia().getId(), puntaje, puntaje >= minimo);
    }

    public static void ejecutar(Consumer<BaseSQL> pruebas) {
        Postgres.esquemaPrueba();
        try (var db = new BaseSQL(Postgres.url())) {
            db.transaccion(() -> {
                db.ejecutar("SAVEPOINT catalogo_pruebas");
                db.ejecutar("""
                        INSERT INTO "Competencia" ("idCompetencia", nombre, activo, "idTipoCompetencia") VALUES
                            (10, 'Análisis', true, 'ACTITUDINAL'),
                            (11, 'Datos', true, 'ACTITUDINAL'),
                            (12, 'Datos antiguos', false, 'ACTITUDINAL')
                        """);
                db.ejecutar("""
                        INSERT INTO "Factor" ("idFactor", "idCompetencia", nombre, "nroOrden", activo) VALUES
                            (11, 11, 'Comunicación', 1, true),
                            (12, 11, 'Comunicación inactiva', 3, false),
                            (13, 12, 'Comunicación', 1, true),
                            (14, 11, 'Análisis', 2, true),
                            (20, 10, 'Factor 0', 1, true),
                            (21, 10, 'Factor 1', 2, true),
                            (22, 10, 'Factor 2', 3, true)
                        """);
                db.ejecutar("""
                        INSERT INTO "Empresa" (nombre) VALUES ('Acme'), ('Beta')
                        """);
                db.ejecutar("""
                        INSERT INTO "Puesto" (codigo, nombre, activo, "idEmpresa") VALUES
                          ('P-1', 'Analista', true, (SELECT "idEmpresa" FROM "Empresa" WHERE nombre = 'Acme')),
                          ('P-2', 'Tester', true, (SELECT "idEmpresa" FROM "Empresa" WHERE nombre = 'Beta')),
                          ('P-3', 'Analista retirado', false, (SELECT "idEmpresa" FROM "Empresa" WHERE nombre = 'Acme'))
                        """);
                db.ejecutar("""
                        INSERT INTO requiere (codigo, "idCompetencia", "puntajeMinimo") VALUES ('P-1', 10, 5), ('P-2', 10, 5)
                        """);
                long pregunta = db.insertar("""
                        INSERT INTO "Pregunta" ("idFactor", "idTipoPregunta", nombre, enunciado, activo)
                        VALUES (1, 'ESCALA', 'Escala', '¿Se cumple?', true) RETURNING "idPregunta"
                        """);
                db.ejecutar("""
                        INSERT INTO "OpcionRespuesta" ("idPregunta", "versionOpciones", texto, puntaje, orden, activo)
                        VALUES (?, 1, 'Inactiva', 10, 1, false),
                               (?, 2, 'No', 2, 3, true),
                               (?, 2, 'Sí, parcialmente', 3, 2, true),
                               (?, 2, 'Sí', 5, 1, true)
                        """, pregunta, pregunta, pregunta, pregunta);
                pruebas.accept(db);
                // Permite volver a ejecutar las suites en el mismo esquema.
                db.ejecutar("ROLLBACK TO SAVEPOINT catalogo_pruebas");
                return null;
            });
        }
    }

    /**
     * Recupera las evaluaciones y sus cuestionarios
     * para las pruebas de persistencia.
     */
    public static List<Evaluacion> evaluacionesConCuestionarios(
            BaseSQL db, EvaluacionDAO dao, String codigoPuesto) {

        return dao.obtenerEvaluacionesPorPuesto(codigoPuesto).stream()
                .map(dto -> {
                    var evaluacion = dao.obtenerPorId(dto.getId());

                    CuestionarioDAOSQL.obtenerPorEvaluacion(db, evaluacion)
                            .forEach(evaluacion::agregarCuestionario);

                    return evaluacion;
                })
                .toList();
    }

    /**
    * Elimina una evaluación sin cuestionarios
    * dentro del entorno de pruebas.
    */
    public static void eliminarEvaluacion(
            BaseSQL db, Evaluacion evaluacion) {

        if (evaluacion == null || evaluacion.getId() == null) {
            return;
        }

        int filas = db.ejecutar("""
                DELETE FROM "Evaluacion" e
                WHERE e."idEvaluacion" = ?
                AND NOT EXISTS (
                    SELECT 1
                    FROM "Cuestionario" q
                    WHERE q."idEvaluacion" = e."idEvaluacion"
                )
                """, evaluacion.getId());

        if (filas != 1) {
            throw new IllegalArgumentException(
                "La evaluación no existe o ya tiene cuestionarios."
            );
        }
    }

    /**
     * Elimina un cuestionario sin actividad
     * dentro del entorno de pruebas.
    */
    public static void eliminarCuestionario(
            BaseSQL db, Cuestionario q) {

        if (q == null || q.getId() == null) {
            return;
        }

        int filas = db.ejecutar("""
                DELETE FROM "Cuestionario" q
                WHERE q."idCuestionario" = ?
                AND q."cantAccesos" = 0
                AND q."idEstadoCuestionario"
                    IN ('PENDIENTE', 'ACTIVO')
                AND NOT EXISTS (
                    SELECT 1
                    FROM "BloqueCuestionario" b
                    WHERE b."idCuestionario" = q."idCuestionario"
                )
                AND NOT EXISTS (
                    SELECT 1
                    FROM "RegistroEjecucion" r
                    WHERE r."idCuestionario" = q."idCuestionario"
                )
                AND NOT EXISTS (
                    SELECT 1
                    FROM "Resultado" r
                    WHERE r."idCuestionario" = q."idCuestionario"
                )
                """, q.getId());

        if (filas != 1) {
            throw new IllegalArgumentException(
                "El cuestionario no existe o ya tiene actividad."
            );
        }

        q.getEvaluacion().quitarCuestionario(q);
    }
}
