package com.capitalhumano.persistencia;

import com.capitalhumano.dto.EvaluacionDTO;
import com.capitalhumano.modelo.Evaluacion;
import java.util.List;
import java.util.Objects;

/** Implementación SQL de las evaluaciones de un puesto. */
public class EvaluacionDAOSQL implements EvaluacionDAO {
    private final BaseSQL db;
    private final PuestoDAO puestoDAO;

    public EvaluacionDAOSQL(BaseSQL db) {
        this(db, new PuestoDAOSQL(db));
    }

    public EvaluacionDAOSQL(BaseSQL db, PuestoDAO puestoDAO) {
        this.db = Objects.requireNonNull(db);
        this.puestoDAO = Objects.requireNonNull(puestoDAO);
    }

    private void validarNueva(Evaluacion evaluacion) {
        if (evaluacion == null || evaluacion.getPuesto() == null) {
            throw new IllegalArgumentException("La evaluación debe indicar un puesto.");
        }
        if (evaluacion.getId() != null) {
            throw new IllegalArgumentException("La evaluación ya tiene un identificador.");
        }
    }

    @Override
    public void guardar(Evaluacion evaluacion) {
        validarNueva(evaluacion);
        insertar(evaluacion);
    }

    @Override
    public void guardarConCuestionarios(Evaluacion evaluacion, Runnable guardarCuestionarios) {
        validarNueva(evaluacion);
        Objects.requireNonNull(guardarCuestionarios);
        try {
            db.transaccion(() -> {
                insertar(evaluacion);
                guardarCuestionarios.run();
                return null;
            });
        } catch (RuntimeException | Error fallo) {
            evaluacion.setId(null);
            throw fallo;
        }
    }

    @Override
    public Evaluacion obtenerPorId(long id) {
        return db.leer("""
                SELECT "idEvaluacion", fecha, codigo FROM "Evaluacion" WHERE "idEvaluacion" = ?
                """, r -> new Evaluacion(r.getLong("idEvaluacion"), BaseSQL.fecha(r, "fecha"),
                puestoDAO.obtenerPuesto(r.getString("codigo"))), id)
                .stream().findFirst().orElseThrow(() -> new IllegalArgumentException("La evaluación no existe."));
    }

    @Override
    public List<EvaluacionDTO> obtenerEvaluacionesPorPuesto(String codigoPuesto) {
        return db.leer("""
                SELECT e."idEvaluacion", e.fecha, p.nombre
                FROM "Evaluacion" e JOIN "Puesto" p ON p.codigo = e.codigo
                WHERE e.codigo = ? ORDER BY e."idEvaluacion"
                """, r -> new EvaluacionDTO(r.getLong("idEvaluacion"), BaseSQL.fecha(r, "fecha"),
                r.getString("nombre")), validarCodigo(codigoPuesto));
    }

    /**
    // @Override
    public List<Evaluacion> obtenerEvaluacionesEntidadPorPuesto(String codigoPuesto) {
        Puesto puesto = puestoDAO.obtenerPuesto(validarCodigo(codigoPuesto));
        if (puesto == null) return List.of();
        return db.leer("""
                SELECT "idEvaluacion", fecha FROM "Evaluacion" WHERE codigo = ? ORDER BY "idEvaluacion"
                """, r -> {
                    var evaluacion = new Evaluacion(r.getLong("idEvaluacion"), BaseSQL.fecha(r, "fecha"), puesto);
                    CuestionarioDAOSQL.obtenerPorEvaluacion(db, evaluacion).forEach(evaluacion::agregarCuestionario);
                    return evaluacion;
                }, puesto.getCodigo());
    }

    // @Override
    public void eliminar(Evaluacion evaluacion) {
        if (evaluacion == null || evaluacion.getId() == null) return;
        int filas = db.ejecutar("""
                DELETE FROM "Evaluacion" e WHERE e."idEvaluacion" = ?
                AND NOT EXISTS (SELECT 1 FROM "Cuestionario" q WHERE q."idEvaluacion" = e."idEvaluacion")
                """, evaluacion.getId());
        if (filas != 1) throw new IllegalArgumentException("La evaluación no existe o ya tiene cuestionarios.");
    }
    */

    private void insertar(Evaluacion evaluacion) {
        long id = db.insertar("""
                INSERT INTO "Evaluacion" (codigo, fecha) VALUES (?, ?) RETURNING "idEvaluacion"
                """, evaluacion.getPuesto().getCodigo(), BaseSQL.milis(evaluacion.getFecha()));
        evaluacion.setId(id);
    }

    private String validarCodigo(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            throw new IllegalArgumentException("El código del puesto es obligatorio.");
        }
        return codigo.trim();
    }
}
