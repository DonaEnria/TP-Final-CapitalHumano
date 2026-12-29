package com.capitalhumano.persistencia;

import com.capitalhumano.modelo.*;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Implementación SQL de las operaciones de persistencia de factores. */
public class FactorDAOSQL implements FactorDAO {

    private static final String SELECT_FACTORES = """
            SELECT "idFactor", "idCompetencia", nombre, descripcion, "nroOrden", activo
            FROM "Factor"
            """;

    private final BaseSQL db;
    private final CompetenciaDAO competenciaDAO;

    public FactorDAOSQL(BaseSQL db, CompetenciaDAO competenciaDAO) {
        this.db = Objects.requireNonNull(db);
        this.competenciaDAO = Objects.requireNonNull(competenciaDAO);
    }

    /** TODO fuera de CU025: alta de factores. */
    @Override
    public void crearFactor(Factor factor) {
        throw new UnsupportedOperationException(
                "Pendiente implementar la persistencia de factores.");
    }

    /** TODO fuera de CU025: modificación de factores. */
    @Override
    public void modificarFactor(Factor factor) {
        throw new UnsupportedOperationException(
                "Pendiente implementar la modificación de factores.");
    }

    /** TODO fuera de CU025: baja de factores. */
    @Override
    public void eliminarFactor(Long id) {
        throw new UnsupportedOperationException(
                "Pendiente implementar la baja de factores.");
    }

    @Override
    public List<Factor> obtenerFactoresPorCompetencia(Long idCompetencia) {
        if (idCompetencia == null) {
            return List.of();
        }

        Competencia competencia = competenciaDAO.obtenerCompetencia(idCompetencia);

        if (competencia == null) {
            return List.of();
        }

        return db.leer(SELECT_FACTORES + """
                WHERE "idCompetencia" = ?
                ORDER BY "nroOrden", "idFactor"
                """, r -> mapearFactor(r, competencia), idCompetencia);
    }

    @Override
    public List<Factor> obtenerFactoresPorCompetencia(List<Long> idsCompetencias, String nombreFactor) {
        if (idsCompetencias != null && idsCompetencias.isEmpty()) return List.of();

        List<Object> parametros = new ArrayList<>(2);
        StringBuilder sql = new StringBuilder("""
                SELECT f."idFactor", f."idCompetencia", f.nombre, f.descripcion, f."nroOrden", f.activo,
                       c.nombre AS competencia, c.descripcion AS descripcion_competencia,
                       c.activo AS competencia_activa, c."idTipoCompetencia",
                       c.tecnologia, c.comportamiento
                FROM "Factor" f
                JOIN "Competencia" c USING ("idCompetencia")
                WHERE f.activo AND c.activo
                """);
        if (idsCompetencias != null) {
            sql.append(" AND f.\"idCompetencia\" = ANY (?)");
            parametros.add(idsCompetencias.toArray(Long[]::new));
        }
        if (nombreFactor != null && !nombreFactor.isBlank()) {
            // El texto ingresado se busca literalmente, incluso si contiene % o _.
            String literal = nombreFactor.strip().replace("!", "!!").replace("%", "!%").replace("_", "!_");
            sql.append(" AND f.nombre COLLATE pg_unicode_fast ILIKE ? ESCAPE '!'");
            parametros.add("%" + literal + "%");
        }
        if (parametros.isEmpty()) return List.of();

        sql.append("""

                ORDER BY f."idCompetencia", f."nroOrden", f."idFactor"
                """);
        return db.leer(sql.toString(), FactorDAOSQL::mapearFactorConCompetencia, parametros.toArray());
    }

    static Factor mapearFactorConCompetencia(ResultSet r) throws SQLException {
        var competencia = new Competencia(
                r.getLong("idCompetencia"),
                r.getString("competencia"),
                r.getString("descripcion_competencia"),
                r.getBoolean("competencia_activa"),
                TipoCompetencia.valueOf(r.getString("idTipoCompetencia")),
                r.getString("tecnologia"),
                r.getString("comportamiento")
        );

        return mapearFactor(r, competencia);
    }

    private static Factor mapearFactor(ResultSet r, Competencia competencia)
            throws SQLException {

        if (competencia == null) {
            throw new SQLException(
                    "Falta la competencia del factor " + r.getLong("idFactor"));
        }

        return new Factor(
                r.getLong("idFactor"),
                r.getString("nombre"),
                r.getString("descripcion"),
                r.getObject("nroOrden", Integer.class),
                r.getBoolean("activo"),
                competencia
        );
    }
}
