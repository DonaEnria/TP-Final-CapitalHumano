package com.capitalhumano.persistencia;

import com.capitalhumano.modelo.Competencia;
import com.capitalhumano.modelo.TipoCompetencia;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

/** Consulta del catálogo de competencias en PostgreSQL. */
public class CompetenciaDAOSQL implements CompetenciaDAO {

    private static final String SELECT_COMPETENCIAS = """
            SELECT "idCompetencia" AS id, nombre, descripcion, activo,
                   "idTipoCompetencia" AS tipo, tecnologia, comportamiento
            FROM "Competencia"
            """;

    private final BaseSQL db;

    public CompetenciaDAOSQL(BaseSQL db) {
        this.db = Objects.requireNonNull(db);
    }

    /** TODO fuera de CU025: alta de competencias. */
    @Override
    public void crearCompetencia(
            Competencia competencia) {
        throw new UnsupportedOperationException(
            "Pendiente implementar la persistencia de competencias.");
    }

    /** TODO fuera de CU025: modificación de competencias. */
    @Override
    public void modificarCompetencia(
            Competencia competencia) {
        throw new UnsupportedOperationException(
            "Pendiente implementar la modificación de competencias.");
    }

    /** TODO fuera de CU025: definir baja lógica/física de competencias. */
    @Override
    public void eliminarCompetencia(Long id) {
        throw new UnsupportedOperationException(
            "Pendiente implementar la baja de competencias.");
    }

    @Override
    public Competencia obtenerCompetencia(Long id) {
        if (id == null) return null;

        return db.leer(
            SELECT_COMPETENCIAS + "WHERE \"idCompetencia\" = ?",
            CompetenciaDAOSQL::mapearCompetencia,
            id
        ).stream().findFirst().orElse(null);
    }

    @Override
    public List<Competencia> buscarCompetencias(String nombre) {
        return consultar(nombre == null ? "" : nombre.trim(), false);
    }

    @Override
    public List<Competencia> buscarCompetenciasActivas(String nombre) {
        return consultar(nombre == null ? "" : nombre.strip(), true);
    }

    private List<Competencia> consultar(String criterio, boolean soloActivas) {
        String sql = SELECT_COMPETENCIAS + (soloActivas ? "WHERE activo" : "");
        if (criterio.isEmpty()) {
            return db.leer(sql + " ORDER BY id", CompetenciaDAOSQL::mapearCompetencia);
        }

        // La coincidencia es literal, incluso si el usuario ingresa % o _.
        sql += (soloActivas ? " AND " : "WHERE ") + """
                strpos(lower(nombre COLLATE pg_unicode_fast), lower(? COLLATE pg_unicode_fast)) > 0
                ORDER BY id
                """;
        return db.leer(sql, CompetenciaDAOSQL::mapearCompetencia, criterio);
    }

    static Competencia mapearCompetencia(ResultSet r)
            throws SQLException {

        return new Competencia(
            r.getLong("id"),
            r.getString("nombre"),
            r.getString("descripcion"),
            r.getBoolean("activo"),
            TipoCompetencia.valueOf(r.getString("tipo")),
            r.getString("tecnologia"),
            r.getString("comportamiento")
        );
    }
}
