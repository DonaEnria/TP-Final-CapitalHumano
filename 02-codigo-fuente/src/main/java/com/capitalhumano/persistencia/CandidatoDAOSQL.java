package com.capitalhumano.persistencia;

import com.capitalhumano.modelo.Candidato;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

/** Implementación SQL de las operaciones de persistencia de candidatos. */
public class CandidatoDAOSQL implements CandidatoDAO {

    private final BaseSQL db;

    public CandidatoDAOSQL(BaseSQL db) {
        this.db = Objects.requireNonNull(db);
    }

    /** TODO fuera de CU025: persistir altas en el repositorio definitivo. */
    @Override
    public void crearCandidato(Candidato candidato) {
        throw new UnsupportedOperationException("Pendiente implementar la persistencia de candidatos.");
    }

    /** TODO fuera de CU025: persistir modificaciones en el repositorio definitivo. */
    @Override
    public void modificarCandidato(Candidato candidato) {
        throw new UnsupportedOperationException("Pendiente implementar la modificación de candidatos.");
    }

    /** TODO fuera de CU025: definir el acceso por tipo y número de documento en el repositorio. */
    @Override
    public Candidato obtenerCandidato(String tipoDoc, String nroDoc) {
        throw new UnsupportedOperationException("Pendiente implementar la consulta de un candidato.");
    }

    /** CU025. PostgreSQL conserva el orden de selección al recuperar los datos vigentes. */
    @Override
    public List<Candidato> buscarActivos(List<Candidato> candidatosAEvaluar) {
        if (candidatosAEvaluar == null || candidatosAEvaluar.isEmpty()) return List.of();
        Integer[] numeros = candidatosAEvaluar.stream()
                .filter(Objects::nonNull)
                .map(Candidato::getNroCandidato)
                .toArray(Integer[]::new);
        return db.leer("""
                SELECT c.* FROM unnest(?::integer[]) WITH ORDINALITY AS seleccion(numero, orden)
                JOIN app_candidato c USING (numero)
                WHERE c.activo AND NOT c.eliminado
                ORDER BY seleccion.orden
                """, CandidatoDAOSQL::mapearCandidato, (Object) numeros);
    }

    /** Búsqueda por los tres criterios que presenta la pantalla de CU025. */
    @Override
    public List<Candidato> buscarCandidatos(String apellido, String nombre, Integer nroCandidato) {
        return db.leer("""
                SELECT * FROM app_candidato
                WHERE activo AND NOT eliminado
                  AND strpos(lower(apellido COLLATE pg_unicode_fast), lower(? COLLATE pg_unicode_fast)) > 0
                  AND strpos(lower(nombre COLLATE pg_unicode_fast), lower(? COLLATE pg_unicode_fast)) > 0
                  AND (?::integer IS NULL OR numero = ?)
                ORDER BY numero
                """, CandidatoDAOSQL::mapearCandidato, apellido == null ? "" : apellido.trim(),
                nombre == null ? "" : nombre.trim(), nroCandidato, nroCandidato);
    }

    @Override
    public List<Candidato> buscarConCuestionarios() {
        return db.leer("""
                SELECT c.* FROM app_candidato c
                WHERE EXISTS (SELECT 1 FROM app_cuestionario q WHERE q.candidato = c.numero)
                ORDER BY c.numero
                """, CandidatoDAOSQL::mapearCandidato);
    }

    static Candidato mapearCandidato(ResultSet r) throws SQLException {
        return new Candidato(r.getBoolean("activo"), r.getInt("numero"),
                r.getString("apellido"), r.getString("nombre"), r.getString("tipo_doc"),
                r.getString("documento"), BaseSQL.fecha(r, "nacimiento"), r.getString("genero"),
                r.getString("nacionalidad"), r.getString("escolaridad"), r.getString("email"),
                r.getBoolean("eliminado"));
    }
}
