package com.capitalhumano.persistencia;

import com.capitalhumano.dto.CompetenciaDTO;
import com.capitalhumano.dto.FactorDTO;
import com.capitalhumano.dto.PreguntaDTO;
import com.capitalhumano.modelo.OpcionRespuesta;
import com.capitalhumano.modelo.TipoPregunta;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

/** Implementación SQL de opciones de una pregunta y sus versiones emitidas. */
public class OpcionRespuestaDAOSQL implements OpcionRespuestaDAO {
    private static final String SELECT_OPCIONES = """
            SELECT "idOpcionRespuesta", texto, puntaje, orden, activo FROM "OpcionRespuesta"
            """;
    private static final String DESDE_CATALOGO = """
            FROM "Pregunta" p
            JOIN "Factor" f ON f."idFactor" = p."idFactor" AND f.activo
            JOIN "Competencia" c ON c."idCompetencia" = f."idCompetencia" AND c.activo
            """;

    private final BaseSQL db;

    public OpcionRespuestaDAOSQL(BaseSQL db) {
        this.db = Objects.requireNonNull(db);
    }

    @Override
    public List<OpcionRespuesta> buscarOpciones(String nombre) {
        String filtro = nombre == null ? "" : nombre.trim();
        return db.leer("""
                SELECT id AS "idOpcionRespuesta", texto, puntaje, orden, activo FROM app_opcion
                WHERE activo AND strpos(lower(texto COLLATE pg_unicode_fast),
                                        lower(? COLLATE pg_unicode_fast)) > 0
                ORDER BY orden, id
                """, this::mapearOpcionRespuesta, filtro);
    }

    @Override
    public List<PreguntaDTO> buscarConjuntos(int minimoOpciones) {
        // Una fila por pregunta. MIN y MAX coinciden si todas las opciones activas son de la misma versión.
        return db.leer("""
                SELECT p."idPregunta", p.nombre, f.nombre AS nombre_factor, c.nombre AS nombre_competencia
                """ + DESDE_CATALOGO + """
                JOIN (
                    SELECT "idPregunta"
                    FROM "OpcionRespuesta"
                    WHERE activo
                    GROUP BY "idPregunta"
                    HAVING count(*) >= ? AND min("versionOpciones") = max("versionOpciones")
                ) disponibles ON disponibles."idPregunta" = p."idPregunta"
                WHERE p.activo
                ORDER BY p.nombre, c.nombre, f.nombre, p."idPregunta"
                """, fila -> {
            var competencia = new CompetenciaDTO(fila.getString("nombre_competencia"));
            var factor = new FactorDTO(fila.getString("nombre_factor"), competencia);
            return new PreguntaDTO(fila.getLong("idPregunta"), fila.getString("nombre"), factor);
        }, minimoOpciones);
    }

    @Override
    public List<OpcionRespuesta> obtenerOpcionesPorTipo(TipoPregunta tipo) {
        return db.leer(SELECT_OPCIONES + """
                WHERE activo AND "idPregunta" = (
                    SELECT min("idPregunta") FROM app_opcion WHERE activo AND tipo = ?
                )
                ORDER BY orden
                """, this::mapearOpcionRespuesta, tipo.name());
    }

    @Override
    public List<OpcionRespuesta> obtenerOpcionesPorPregunta(long idPregunta) {
        return db.leer("""
                SELECT o."idOpcionRespuesta", o.texto, o.puntaje, o.orden, o.activo
                """ + DESDE_CATALOGO + """
                JOIN "OpcionRespuesta" o ON o."idPregunta" = p."idPregunta"
                WHERE p."idPregunta" = ? AND p.activo AND o.activo
                ORDER BY o.orden
                """, this::mapearOpcionRespuesta, idPregunta);
    }

    @Override
    public List<OpcionRespuesta> obtenerOpcionesPorVersion(long idPregunta, int version) {
        return db.leer(SELECT_OPCIONES + """
                WHERE "idPregunta" = ? AND "versionOpciones" = ? ORDER BY orden
                """, this::mapearOpcionRespuesta, idPregunta, version);
    }

    @Override
    public void crearOpcionRespuesta(OpcionRespuesta opcion) {
        throw new UnsupportedOperationException("Pendiente implementar el alta de opciones.");
    }

    @Override
    public void modificarOpcionRespuesta(OpcionRespuesta opcion) {
        throw new UnsupportedOperationException("Pendiente implementar la modificación de opciones.");
    }

    @Override
    public void eliminarOpcionRespuesta(Long id) {
        throw new UnsupportedOperationException("Pendiente implementar la baja de opciones.");
    }

    @Override
    public List<OpcionRespuesta> guardarOpciones(long idPregunta, List<OpcionRespuesta> opciones) {
        return db.transaccion(() -> insertarVersion(idPregunta, opciones));
    }

    private List<OpcionRespuesta> insertarVersion(long idPregunta, List<OpcionRespuesta> opciones) {
        int version = db.leer("""
                SELECT coalesce(max("versionOpciones"), 0) + 1 FROM "OpcionRespuesta"
                WHERE "idPregunta" = ?
                """, r -> r.getInt(1), idPregunta).get(0);
        if (version > 1) {
            db.ejecutar("""
                    UPDATE "OpcionRespuesta" SET activo = false WHERE "idPregunta" = ? AND activo
                    """, idPregunta);
        }

        // JDBC envía el conjunto en una sola sentencia. Cada fila vuelve con su ID real.
        String[] textos = opciones.stream().map(OpcionRespuesta::getTexto).toArray(String[]::new);
        Double[] puntajes = opciones.stream().map(OpcionRespuesta::getPuntaje).toArray(Double[]::new);
        Integer[] ordenes = opciones.stream().map(OpcionRespuesta::getOrden).toArray(Integer[]::new);
        return db.leer("""
                INSERT INTO "OpcionRespuesta" ("idPregunta", "versionOpciones", texto, puntaje, orden, activo)
                SELECT ?, ?, o.texto, o.puntaje, o.orden, true
                FROM unnest(?::text[], ?::double precision[], ?::integer[]) AS o(texto, puntaje, orden)
                RETURNING "idOpcionRespuesta", texto, puntaje, orden, activo
                """, this::mapearOpcionRespuesta, idPregunta, version, textos, puntajes, ordenes);
    }

    private OpcionRespuesta mapearOpcionRespuesta(ResultSet r) throws SQLException {
        return new OpcionRespuesta(r.getLong("idOpcionRespuesta"), r.getString("texto"),
                r.getDouble("puntaje"), r.getInt("orden"), r.getBoolean("activo"));
    }
}
