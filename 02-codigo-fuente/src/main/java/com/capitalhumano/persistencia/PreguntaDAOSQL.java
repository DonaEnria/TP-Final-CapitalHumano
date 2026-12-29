package com.capitalhumano.persistencia;

import com.capitalhumano.dto.CompetenciaDTO;
import com.capitalhumano.dto.FactorDTO;
import com.capitalhumano.dto.PreguntaDTO;
import com.capitalhumano.modelo.*;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Implementación SQL de preguntas y de las opciones que pertenecen a cada pregunta. */
public class PreguntaDAOSQL implements PreguntaDAO {
    private static final String DESDE_CATALOGO = """
            FROM "Pregunta" p
            JOIN "Factor" f ON f."idFactor" = p."idFactor"
            JOIN "Competencia" c ON c."idCompetencia" = f."idCompetencia"
            """;

    private static final String ACTIVAS = "WHERE p.activo AND f.activo AND c.activo";

    private static final String SELECT_GRILLA = """
            SELECT p."idPregunta", p.nombre, f.nombre AS nombre_factor, c.nombre AS nombre_competencia
            """ + DESDE_CATALOGO;

    // Agrupar solo las opciones de cada pregunta evita repetir los datos de su factor y competencia.
    private static final String SELECT_PREGUNTAS = """
            SELECT p."idPregunta", p.nombre, p.enunciado, p.descripcion, p.activo, p."idTipoPregunta",
                   f."idFactor", f.nombre AS nombre_factor, f.descripcion AS descripcion_factor,
                   f."nroOrden", f.activo AS factor_activo,
                   c."idCompetencia", c.nombre AS nombre_competencia, c.descripcion AS descripcion_competencia,
                   c.activo AS competencia_activa, c."idTipoCompetencia", c.tecnologia, c.comportamiento,
                   opciones.ids, opciones.textos, opciones.puntajes, opciones.ordenes
            """ + DESDE_CATALOGO + """
            LEFT JOIN LATERAL (
                SELECT array_agg(o."idOpcionRespuesta" ORDER BY o.orden) AS ids,
                       array_agg(o.texto ORDER BY o.orden) AS textos,
                       array_agg(o.puntaje ORDER BY o.orden) AS puntajes,
                       array_agg(o.orden ORDER BY o.orden) AS ordenes
                FROM "OpcionRespuesta" o
                WHERE o."idPregunta" = p."idPregunta" AND o.activo
            ) opciones ON true
            """;

    private final BaseSQL db;
    private final OpcionRespuestaDAO opcionDAO;

    public PreguntaDAOSQL(BaseSQL db) {
        this(db, new OpcionRespuestaDAOSQL(db));
    }

    public PreguntaDAOSQL(BaseSQL db, OpcionRespuestaDAO opcionDAO) {
        this.db = Objects.requireNonNull(db);
        this.opcionDAO = Objects.requireNonNull(opcionDAO);
    }

    @Override
    public List<PreguntaDTO> buscarParaGrilla(List<Long> idsCompetencias, List<Long> idsFactores,
                                              String nombrePregunta) {
        if ((idsCompetencias != null && idsCompetencias.isEmpty())
                || (idsFactores != null && idsFactores.isEmpty())) return List.of();

        List<Object> parametros = new ArrayList<>(3);
        String filtros = filtrosBusqueda(idsCompetencias, idsFactores, nombrePregunta, parametros);
        return db.leer(SELECT_GRILLA + filtros + """

                ORDER BY c."idCompetencia", f."nroOrden", f."idFactor", p."idPregunta"
                """, fila -> {
            var competenciaDTO = new CompetenciaDTO(fila.getString("nombre_competencia"));
            var factorDTO = new FactorDTO(fila.getString("nombre_factor"), competenciaDTO);
            return new PreguntaDTO(fila.getLong("idPregunta"), fila.getString("nombre"), factorDTO);
        }, parametros.toArray());
    }

    @Override
    public Pregunta obtenerPregunta(Long idPregunta) {
        if (idPregunta == null) return null;
        return consultar(ACTIVAS + " AND p.\"idPregunta\" = ?", idPregunta).stream().findFirst().orElse(null);
    }

    @Override
    public List<Pregunta> buscarPregunta(Competencia competencia, Factor factor, String nombrePregunta) {
        if ((competencia != null && competencia.getId() == null)
                || (factor != null && factor.getId() == null)) return List.of();
        List<Object> parametros = new ArrayList<>(3);
        String filtros = filtrosBusqueda(competencia == null ? null : List.of(competencia.getId()),
                factor == null ? null : List.of(factor.getId()), nombrePregunta, parametros);
        return consultar(filtros, parametros.toArray());
    }

    /** Solo agrega condiciones para los criterios recibidos. Los valores se vinculan por JDBC. */
    private static String filtrosBusqueda(List<Long> idsCompetencias, List<Long> idsFactores,
                                          String nombrePregunta, List<Object> parametros) {
        StringBuilder sql = new StringBuilder(ACTIVAS);
        if (idsCompetencias != null) {
            sql.append(" AND f.\"idCompetencia\" = ANY (?)");
            parametros.add(idsCompetencias.toArray(Long[]::new));
        }
        if (idsFactores != null) {
            sql.append(" AND p.\"idFactor\" = ANY (?)");
            parametros.add(idsFactores.toArray(Long[]::new));
        }
        if (nombrePregunta != null && !nombrePregunta.isBlank()) {
            sql.append(" AND strpos(lower(p.nombre COLLATE pg_unicode_fast), lower(? COLLATE pg_unicode_fast)) > 0");
            parametros.add(nombrePregunta.strip());
        }
        return sql.toString();
    }

    @Override
    public List<Pregunta> obtenerPreguntasPorFactor(Long idFactor) {
        if (idFactor == null) return List.of();
        return consultar("WHERE p.\"idFactor\" = ?", idFactor);
    }

    private List<Pregunta> consultar(String condicion, Object... parametros) {
        return db.leer(SELECT_PREGUNTAS + condicion + """

                ORDER BY p."idPregunta"
                """, this::mapearPregunta, parametros);
    }

    private Pregunta mapearPregunta(ResultSet r) throws SQLException {
        Competencia competencia = new Competencia(r.getLong("idCompetencia"), r.getString("nombre_competencia"),
                r.getString("descripcion_competencia"), r.getBoolean("competencia_activa"),
                TipoCompetencia.valueOf(r.getString("idTipoCompetencia")),
                r.getString("tecnologia"), r.getString("comportamiento"));
        Factor factor = new Factor(r.getLong("idFactor"), r.getString("nombre_factor"),
                r.getString("descripcion_factor"), r.getObject("nroOrden", Integer.class),
                r.getBoolean("factor_activo"), competencia);
        return new Pregunta(r.getLong("idPregunta"), r.getString("nombre"), r.getString("enunciado"),
                r.getString("descripcion"), r.getBoolean("activo"),
                TipoPregunta.valueOf(r.getString("idTipoPregunta")), competencia, factor,
                mapearOpcionesVigentes(r));
    }

    private static List<OpcionRespuesta> mapearOpcionesVigentes(ResultSet fila) throws SQLException {
        Long[] ids = (Long[]) columna(fila, "ids");
        if (ids == null) return List.of();
        String[] textos = (String[]) columna(fila, "textos");
        Double[] puntajes = (Double[]) columna(fila, "puntajes");
        Integer[] ordenes = (Integer[]) columna(fila, "ordenes");
        List<OpcionRespuesta> opciones = new ArrayList<>(ids.length);
        for (int i = 0; i < ids.length; i++) {
            opciones.add(new OpcionRespuesta(ids[i], textos[i], puntajes[i], ordenes[i], true));
        }
        return opciones;
    }

    private static Object columna(ResultSet fila, String nombre) throws SQLException {
        var datos = fila.getArray(nombre);
        if (datos == null) return null;
        try {
            return datos.getArray();
        } finally {
            datos.free();
        }
    }

    @Override
    public Long obtenerFactorEmitido(Long idPregunta) {
        return db.leer("""
                SELECT p."idFactor" FROM "Pregunta" p JOIN incluye i USING ("idPregunta")
                WHERE p."idPregunta" = ? LIMIT 1
                """, r -> r.getLong("idFactor"), idPregunta).stream().findFirst().orElse(null);
    }

    @Override
    public void crearPregunta(Pregunta pregunta) {
        if (pregunta == null) throw new IllegalArgumentException("La pregunta es obligatoria.");
        if (pregunta.getId() != null) throw new IllegalArgumentException("La pregunta ya tiene un identificador.");
        record Alta(long id, List<OpcionRespuesta> opciones) {}
        Alta alta = db.transaccion(() -> {
            long id = db.insertar("""
                    INSERT INTO "Pregunta" ("idFactor", "idTipoPregunta", nombre, enunciado, descripcion, activo)
                    VALUES (?, ?, ?, ?, ?, ?) RETURNING "idPregunta"
                    """, pregunta.getFactor().getId(), pregunta.getTipo().name(), pregunta.getNombre(),
                    pregunta.getEnunciado(), pregunta.getDescripcion(), pregunta.getActivo());
            return new Alta(id, opcionDAO.guardarOpciones(id, pregunta.getOpciones()));
        });
        pregunta.setId(alta.id());
        pregunta.reemplazarOpciones(alta.opciones());
    }

    @Override
    public void modificarPregunta(Pregunta pregunta) {
        modificarPregunta(pregunta, true);
    }

    @Override
    public void modificarPregunta(Pregunta pregunta, boolean nuevaVersion) {
        if (pregunta == null || pregunta.getId() == null) {
            throw new IllegalArgumentException("La pregunta debe tener un id.");
        }
        modificarPregunta(pregunta, pregunta.getTipo(), pregunta.getNombre(), pregunta.getEnunciado(),
                pregunta.getDescripcion(), pregunta.getOpciones(), nuevaVersion);
    }

    @Override
    public void modificarPregunta(Pregunta pregunta, TipoPregunta tipo, String nombre, String enunciado,
                                  String descripcion, List<OpcionRespuesta> opciones, boolean nuevaVersion) {
        if (pregunta == null || pregunta.getId() == null) {
            throw new IllegalArgumentException("La pregunta debe tener un id.");
        }
        var guardadas = db.transaccion(() -> {
            int filas = db.ejecutar("""
                    UPDATE "Pregunta" SET "idTipoPregunta" = ?, nombre = ?, enunciado = ?, descripcion = ?
                    WHERE "idPregunta" = ? AND activo
                    """, tipo.name(), nombre, enunciado, descripcion, pregunta.getId());
            if (filas != 1) throw new IllegalArgumentException("La pregunta no existe o está inactiva.");
            return nuevaVersion
                    ? opcionDAO.guardarOpciones(pregunta.getId(), opciones)
                    : opcionDAO.obtenerOpcionesPorPregunta(pregunta.getId());
        });
        pregunta.setTipo(tipo);
        pregunta.setNombre(nombre);
        pregunta.setEnunciado(enunciado);
        pregunta.setDescripcion(descripcion);
        pregunta.reemplazarOpciones(guardadas);
    }

    @Override
    public void eliminarPregunta(Long id, Runnable registrarAuditoria) {
        Objects.requireNonNull(registrarAuditoria);
        db.transaccion(() -> {
            eliminarPregunta(id);
            registrarAuditoria.run();
            return null;
        });
    }

    @Override
    public void eliminarPregunta(Long id) {
        int filas = db.ejecutar("""
                UPDATE "Pregunta" SET activo = false WHERE "idPregunta" = ? AND activo
                """, id);
        if (filas != 1) throw new IllegalArgumentException("La pregunta no existe o está inactiva.");
    }
}
