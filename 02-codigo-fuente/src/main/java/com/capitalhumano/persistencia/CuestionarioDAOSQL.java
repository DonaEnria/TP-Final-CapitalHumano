package com.capitalhumano.persistencia;

import com.capitalhumano.dto.Avance;
import com.capitalhumano.dto.ResultadoCuestionario;
import com.capitalhumano.modelo.*;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Implementación SQL del cuestionario, sus bloques, respuestas y resultados. */
public class CuestionarioDAOSQL implements CuestionarioDAO {
    private static final String SELECT_CUESTIONARIOS = """
            SELECT q.*, c.* FROM app_cuestionario q
            JOIN app_candidato c ON c.numero = q.candidato
            """;

    private final BaseSQL db;
    private final OpcionRespuestaDAO opcionDAO;
    private final EvaluacionDAO evaluacionDAO;

    public CuestionarioDAOSQL(BaseSQL db) {
        this(db, new OpcionRespuestaDAOSQL(db), new EvaluacionDAOSQL(db));
    }

    public CuestionarioDAOSQL(BaseSQL db, OpcionRespuestaDAO opcionDAO, EvaluacionDAO evaluacionDAO) {
        this.db = Objects.requireNonNull(db);
        this.opcionDAO = Objects.requireNonNull(opcionDAO);
        this.evaluacionDAO = Objects.requireNonNull(evaluacionDAO);
    }

    private static void validar(Cuestionario q) {
        if (q == null || q.getCandidato() == null || q.getCandidato().getNroCandidato() == null
                || q.getEvaluacion() == null || q.getEvaluacion().getId() == null || q.getPuesto() == null
                || q.getClave() == null || q.getClave().length() != 8 || q.getEstado() == null) {
            throw new IllegalArgumentException("Se requiere candidato, evaluación registrada, estado y clave válida.");
        }
    }

    @Override
    public void guardar(Cuestionario q) {
        guardar(q, List.of());
    }

    @Override
    public void guardar(Cuestionario q, List<ItemEmision> items) {
        validar(q);
        if (q.getId() != null) throw new IllegalArgumentException("El cuestionario ya tiene identificador.");
        int porBloque = Objects.requireNonNullElse(q.getCantidadPreguntasPorBloque(), 2);
        int porFactor = Objects.requireNonNullElse(q.getCantidadPreguntasPorFactor(), 2);
        long id = db.transaccion(() -> {
            if (existeClave(q.getClave())) {
                throw new IllegalArgumentException("La clave ya está asignada a otro cuestionario.");
            }
            long nuevo = db.insertar("""
                    INSERT INTO "Cuestionario" ("idEvaluacion", "nroCandidato", clave, "fechaCreacion",
                        "idEstadoCuestionario", "cantAccesos", posicion, "fechaCambioEstado",
                        "cantPreguntasPorBloque", "cantPreguntasPorFactor", "fechaInicio", "fechaFin", "ultimoIngreso")
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    RETURNING "idCuestionario"
                    """, q.getEvaluacion().getId(), q.getCandidato().getNroCandidato(), q.getClave(),
                    BaseSQL.milis(q.getFechaCreacion()), q.getEstado().name(), q.getCantidadAccesos(),
                    q.getPosicion(), BaseSQL.milis(q.getFechaCambioEstado()), porBloque, porFactor,
                    BaseSQL.milis(q.getFechaInicio()), BaseSQL.milis(q.getFechaFin()), BaseSQL.milis(q.ultimoIngreso()));
            insertarBloques(nuevo, items);
            return nuevo;
        });
        q.setId(id);
        q.setCantidadPreguntasPorBloque(porBloque);
        q.setCantidadPreguntasPorFactor(porFactor);
        q.getEvaluacion().agregarCuestionario(q);
    }

    @Override
    public boolean existeClave(String clave) {
        return db.leer("SELECT EXISTS (SELECT 1 FROM app_cuestionario WHERE lower(clave) = lower(?))",
                r -> r.getBoolean(1), clave).getFirst();
    }

    @Override
    public boolean tieneBloques(long id) {
        return db.leer("SELECT EXISTS (SELECT 1 FROM \"BloqueCuestionario\" WHERE \"idCuestionario\" = ?)",
                r -> r.getBoolean(1), id).getFirst();
    }

    @Override
    public boolean existe(long id) {
        return db.leer("SELECT EXISTS (SELECT 1 FROM app_cuestionario WHERE id = ?)",
                r -> r.getBoolean(1), id).getFirst();
    }

    private static Cuestionario mapearCuestionario(ResultSet r, Evaluacion evaluacion) throws SQLException {
        var q = new Cuestionario(r.getLong("id"), BaseSQL.fecha(r, "creado"),
                r.getInt("cantPreguntasPorFactor"), r.getInt("cantPreguntasPorBloque"),
                BaseSQL.fecha(r, "inicio"), BaseSQL.fecha(r, "fin"), BaseSQL.fecha(r, "fechaCambioEstado"),
                r.getInt("accesos"), r.getString("clave"), EstadoCuestionario.valueOf(r.getString("estado")),
                CandidatoDAOSQL.mapearCandidato(r), evaluacion);
        q.restaurarProgreso(BaseSQL.fecha(r, "ultimo"), r.getInt("posicion"));
        return q;
    }

    static List<Cuestionario> obtenerPorEvaluacion(BaseSQL db, Evaluacion evaluacion) {
        return db.leer(SELECT_CUESTIONARIOS + "WHERE q.evaluacion = ? ORDER BY q.id",
                r -> mapearCuestionario(r, evaluacion), evaluacion.getId());
    }

    private Cuestionario leerCabecera(ResultSet r) throws SQLException {
        var evaluacion = evaluacionDAO.obtenerPorId(r.getLong("evaluacion"));
        return mapearCuestionario(r, evaluacion);
    }

    @Override
    public Emision cargarPorClave(String clave) {
        if (clave == null || clave.isBlank()) throw new IllegalArgumentException("La clave es obligatoria.");
        return db.transaccion(() -> {
            var q = db.leer(SELECT_CUESTIONARIOS + "WHERE lower(q.clave) = lower(?)",
                    this::leerCabecera, clave.trim()).stream().findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("La clave ingresada no existe."));
            var items = leerBloques(q);
            leerResultados(q, true);
            for (var participante : obtenerPorEvaluacion(db, q.getEvaluacion())) {
                q.getEvaluacion().agregarCuestionario(participante.getId().equals(q.getId()) ? q : participante);
            }
            return new Emision(q, items);
        });
    }

    @Override
    public Cuestionario porClave(String clave) {
        return cargarPorClave(clave).cuestionario();
    }

    @Override
    public Cuestionario obtenerCuestionarioActivo(String tipoDoc, String nroDoc) {
        return db.leer(SELECT_CUESTIONARIOS + """
                WHERE c.tipo_doc = ? AND c.documento = ? AND q.estado IN ('ACTIVO', 'EN_CURSO')
                """, r -> {
                    var q = leerCabecera(r);
                    leerBloques(q);
                    return q;
                }, tipoDoc, nroDoc).stream().findFirst().orElse(null);
    }

    @Override
    public List<Cuestionario> abiertos() {
        return db.leer(SELECT_CUESTIONARIOS + "WHERE q.estado IN ('ACTIVO','EN_CURSO') ORDER BY q.id",
                this::leerCabecera);
    }

    @Override
    public List<Cuestionario> buscarCuestionariosCompletos(String codigoPuesto) {
        return consultarParaReporte("""
                JOIN "Evaluacion" e ON e."idEvaluacion" = q.evaluacion
                WHERE e.codigo = ? AND q.estado = 'COMPLETADO' ORDER BY q.id
                """, codigo(codigoPuesto));
    }

    @Override
    public List<Cuestionario> buscarCuestionariosPorEvaluaciones(List<Long> idsEvaluaciones) {
        if (idsEvaluaciones == null || idsEvaluaciones.isEmpty()) return List.of();
        String parametros = String.join(", ", Collections.nCopies(idsEvaluaciones.size(), "?"));
        return consultarParaReporte("WHERE q.evaluacion IN (" + parametros + ") ORDER BY q.id", idsEvaluaciones.toArray());
    }

    /**
     * Recupera desde PostgreSQL los cuestionarios y sus resultados.
     * Utiliza un mapa de identidad local para reutilizar las instancias
     * de Evaluacion que comparten los cuestionarios del mismo reporte.
     * Cada evaluación se recupera mediante EvaluacionDAO una sola vez
     * por consulta.
    */
    /**
    private List<Cuestionario> consultarParaReporte(String filtro, Object... parametros) {
        return db.leer(SELECT_CUESTIONARIOS + filtro, r -> {
            var q = leerCabecera(r);
            leerResultados(q, false);
            return q;
        }, parametros);
    }
    */

    // Map local
    private List<Cuestionario> consultarParaReporte(
            String filtro, Object... parametros) {

        Map<Long, Evaluacion> evaluaciones = new HashMap<>();

        return db.leer(SELECT_CUESTIONARIOS + filtro, r -> {

            long id = r.getLong("evaluacion");

            Evaluacion evaluacion = evaluaciones.computeIfAbsent(
                id,
                evaluacionDAO::obtenerPorId
            );

            Cuestionario q = mapearCuestionario(r, evaluacion);

            leerResultados(q, false);

            return q;

        }, parametros);
    }

    private static String codigo(String codigoPuesto) {
        if (codigoPuesto == null || codigoPuesto.isBlank()) {
            throw new IllegalArgumentException("El código del puesto es obligatorio.");
        }
        return codigoPuesto.trim();
    }

    @Override
    public Integer contarCandidatosPorPuesto(String codigoPuesto) {
        return db.leer("""
                SELECT count(DISTINCT q."nroCandidato") FROM "Cuestionario" q
                JOIN "Evaluacion" e USING ("idEvaluacion") WHERE e.codigo = ?
                """, r -> r.getInt(1), codigo(codigoPuesto)).getFirst();
    }

    @Override
    public Integer contarCuestionariosPorPuesto(String codigoPuesto) {
        return db.leer("""
                SELECT count(*) FROM "Cuestionario" q JOIN "Evaluacion" e USING ("idEvaluacion")
                WHERE e.codigo = ?
                """, r -> r.getInt(1), codigo(codigoPuesto)).getFirst();
    }

    @Override
    public Integer contarEvaluacionesCompletasPorPuesto(String codigoPuesto) {
        return db.leer("""
                SELECT count(*) FROM "Cuestionario" q JOIN "Evaluacion" e USING ("idEvaluacion")
                WHERE e.codigo = ? AND q."idEstadoCuestionario" = 'COMPLETADO'
                """, r -> r.getInt(1), codigo(codigoPuesto)).getFirst();
    }

    @Override
    public List<Integer> versionesOpcionesActivas(Long idPregunta) {
        return db.leer("""
                SELECT DISTINCT o."versionOpciones"
                FROM "Pregunta" p JOIN "OpcionRespuesta" o USING ("idPregunta")
                WHERE p."idPregunta" = ? AND p.activo AND o.activo
                """, r -> r.getInt(1), idPregunta);
    }

    private void insertarBloques(long id, List<ItemEmision> items) {
        long bloque = 0;
        for (var item : items) {
            if (item.ordenEnBloque() == 1) {
                bloque = db.insertar("""
                        INSERT INTO "BloqueCuestionario" ("idCuestionario", numero) VALUES (?, ?)
                        RETURNING "idBloqueCuestionario"
                        """, id, item.numeroBloque());
            }
            db.ejecutar("""
                    INSERT INTO incluye ("idBloqueCuestionario", "idPregunta", "ordenGlobal", "ordenEnBloque",
                                         enunciado, "versionOpciones")
                    VALUES (?, ?, ?, ?, ?, ?)
                    """, bloque, item.idPregunta(), item.ordenGlobal(), item.ordenEnBloque(),
                    item.texto(), item.versionOpciones());
        }
    }

    private List<ItemEmision> leerBloques(Cuestionario q) {
        return db.leer("""
                SELECT b."idBloqueCuestionario", b.numero, b.completado, b."fechaCompletado",
                       i."idPregunta", i.enunciado, i."versionOpciones", i."ordenGlobal", i."ordenEnBloque",
                       f.*, c.nombre AS competencia, c.descripcion AS descripcion_competencia,
                       c.activo AS competencia_activa, c."idTipoCompetencia", c.tecnologia, c.comportamiento,
                       r."idRespuestaCandidato", r."fechaRespuesta", r."idOpcionRespuesta"
                FROM "BloqueCuestionario" b JOIN incluye i USING ("idBloqueCuestionario")
                JOIN "Pregunta" p ON p."idPregunta" = i."idPregunta"
                JOIN "Factor" f ON f."idFactor" = p."idFactor"
                JOIN "Competencia" c ON c."idCompetencia" = f."idCompetencia"
                LEFT JOIN "RespuestaCandidato" r ON r."idBloqueCuestionario" = b."idBloqueCuestionario"
                                               AND r."ordenGlobal" = i."ordenGlobal"
                WHERE b."idCuestionario" = ? ORDER BY i."ordenGlobal"
                """, r -> {
                    var factor = FactorDAOSQL.mapearFactorConCompetencia(r);
                    long id = r.getLong("idPregunta");
                    int version = r.getInt("versionOpciones");
                    var opciones = opcionDAO.obtenerOpcionesPorVersion(id, version);
                    var pregunta = Pregunta.emitida(id, r.getString("enunciado"), factor, opciones);
                    long idBloque = r.getLong("idBloqueCuestionario");
                    if (q.getBloques().isEmpty() || q.getBloques().getLast().getId() != idBloque) {
                        q.agregarBloque(new BloqueCuestionario(idBloque, r.getInt("numero"),
                                r.getBoolean("completado"), BaseSQL.fecha(r, "fechaCompletado")));
                    }
                    var bloque = q.getBloques().getLast();
                    bloque.agregarPregunta(pregunta);
                    Long elegida = r.getObject("idOpcionRespuesta", Long.class);
                    if (elegida != null) {
                        var opcion = opciones.stream().filter(o -> elegida.equals(o.getId())).findFirst()
                                .orElseThrow(() -> new IllegalStateException("Falta la opción emitida."));
                        var respuesta = new RespuestaCandidato(pregunta, opcion);
                        respuesta.registrar(r.getLong("idRespuestaCandidato"), BaseSQL.fecha(r, "fechaRespuesta"));
                        bloque.agregarRespuesta(respuesta);
                    }
                    return new ItemEmision(id, factor, pregunta.getEnunciado(), opciones, version,
                            bloque.getNumero(), r.getInt("ordenGlobal"), r.getInt("ordenEnBloque"));
                }, q.getId());
    }

    @Override
    public void actualizarCuestionario(Cuestionario q) {
        validar(q);
        int filas = db.ejecutar("""
                UPDATE app_cuestionario SET estado = ?, inicio = ?, fin = ?, accesos = ?, "fechaCambioEstado" = ?,
                    "cantPreguntasPorBloque" = coalesce(?, "cantPreguntasPorBloque"),
                    "cantPreguntasPorFactor" = coalesce(?, "cantPreguntasPorFactor"), ultimo = ?, posicion = ?
                WHERE id = ? AND evaluacion = ? AND candidato = ?
                  AND estado IN ('PENDIENTE','ACTIVO','EN_CURSO')
                """, q.getEstado().name(), BaseSQL.milis(q.getFechaInicio()), BaseSQL.milis(q.getFechaFin()),
                q.getCantidadAccesos(), BaseSQL.milis(q.getFechaCambioEstado()), q.getCantidadPreguntasPorBloque(),
                q.getCantidadPreguntasPorFactor(), BaseSQL.milis(q.ultimoIngreso()), q.getPosicion(),
                q.getId(), q.getEvaluacion().getId(), q.getCandidato().getNroCandidato());
        if (filas != 1) throw new IllegalArgumentException("El cuestionario no existe o no admite cambios.");
    }

    @Override
    public void iniciarConBloques(Cuestionario q, List<ItemEmision> items) {
        db.transaccion(() -> {
            actualizarCuestionario(q);
            insertarBloques(q.getId(), items);
            leerBloques(q);
            return null;
        });
    }

    private record RegistroRespuesta(long id, Date fecha) {}

    private RegistroRespuesta insertarRespuesta(Cuestionario q, int indice, OpcionRespuesta opcion) {
        return db.leer("""
                INSERT INTO "RespuestaCandidato" ("idCuestionario", "ordenGlobal", "fechaRespuesta",
                    "idBloqueCuestionario", "idPregunta", "versionOpciones", "idOpcionRespuesta")
                SELECT i.cuestionario, i.orden, (extract(epoch FROM clock_timestamp())*1000)::bigint,
                       i."idBloqueCuestionario", i."idPregunta", i."versionOpciones", o."idOpcionRespuesta"
                FROM app_item i JOIN "OpcionRespuesta" o USING ("idPregunta", "versionOpciones")
                JOIN "BloqueCuestionario" b USING ("idBloqueCuestionario")
                JOIN app_cuestionario q ON q.id = i.cuestionario
                WHERE q.id = ? AND i.orden = ? AND o."idOpcionRespuesta" = ? AND NOT b.completado
                  AND q.estado = 'EN_CURSO'
                  AND i.orden >= q.posicion AND i.orden < q.posicion + q."cantPreguntasPorBloque"
                ON CONFLICT ("idCuestionario", "ordenGlobal") DO UPDATE SET
                    "idOpcionRespuesta" = EXCLUDED."idOpcionRespuesta", "fechaRespuesta" = EXCLUDED."fechaRespuesta"
                RETURNING "idRespuestaCandidato", "fechaRespuesta"
                """, r -> new RegistroRespuesta(r.getLong(1), BaseSQL.fecha(r, "fechaRespuesta")),
                q.getId(), indice, opcion.getId()).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("La opción o el bloque ya no admite esta respuesta."));
    }

    @Override
    public void guardarRespuesta(Cuestionario q, int indice, RespuestaCandidato respuesta) {
        var fila = insertarRespuesta(q, indice, respuesta.getOpcionSeleccionada());
        respuesta.registrar(fila.id(), fila.fecha());
    }

    @Override
    public void guardarBloque(BloqueCuestionario bloque, Date fecha) {
        var q = bloque.getCuestionario();
        int inicio = (bloque.getNumero() - 1) * q.getCantidadPreguntasPorBloque();
        int siguiente = inicio + bloque.getPreguntas().size();
        var filas = db.transaccion(() -> {
            var registros = new ArrayList<RegistroRespuesta>();
            for (var respuesta : bloque.getRespuestas()) {
                int orden = inicio + bloque.getPreguntas().indexOf(respuesta.getPregunta());
                registros.add(insertarRespuesta(q, orden, respuesta.getOpcionSeleccionada()));
            }
            completarBloque(q.getId(), bloque.getNumero(), fecha);
            int cambios = db.ejecutar("UPDATE app_cuestionario SET posicion = ? WHERE id = ?",
                    siguiente, q.getId());
            if (cambios != 1) throw new IllegalStateException("El cuestionario no existe.");
            return registros;
        });
        for (int i = 0; i < filas.size(); i++) {
            bloque.getRespuestas().get(i).registrar(filas.get(i).id(), filas.get(i).fecha());
        }
        q.restaurarProgreso(q.ultimoIngreso(), siguiente);
    }

    private void completarBloque(long id, int numero, Date fecha) {
        int bloques = db.ejecutar("""
                UPDATE "BloqueCuestionario" b SET completado = true, "fechaCompletado" = ?
                WHERE b."idCuestionario" = ? AND b.numero = ? AND NOT b.completado
                    AND NOT EXISTS (
                        SELECT 1 FROM incluye i WHERE i."idBloqueCuestionario" = b."idBloqueCuestionario"
                        AND NOT EXISTS (
                            SELECT 1 FROM "RespuestaCandidato" r
                            WHERE r."idBloqueCuestionario" = b."idBloqueCuestionario"
                              AND r."ordenGlobal" = i."ordenGlobal"
                        )
                    )
                """, BaseSQL.milis(fecha), id, numero);
        if (bloques != 1) throw new IllegalStateException("El bloque no está pendiente.");
    }

    @Override
    public List<Resultado> guardarAvance(Cuestionario q, Avance avance,
                                         ResultadoCuestionario resumen, Runnable registrarEjecucion) {
        return db.transaccion(() -> {
            actualizarCuestionario(q, avance);
            registrarEjecucion.run();
            return resumen == null ? List.of() : guardarResultados(q, resumen, avance.fin());
        });
    }

    private void actualizarCuestionario(Cuestionario q, Avance avance) {
        int filas = db.ejecutar("""
                UPDATE app_cuestionario SET estado = ?, inicio = ?, fin = ?, ultimo = ?, accesos = ?,
                    posicion = ?, "fechaCambioEstado" = ?
                WHERE id = ? AND estado IN ('PENDIENTE','ACTIVO','EN_CURSO')
                """, avance.estado().name(), BaseSQL.milis(avance.inicio()), BaseSQL.milis(avance.fin()),
                BaseSQL.milis(avance.ultimoIngreso()), avance.accesos(), avance.posicion(), BaseSQL.milis(avance.fechaCambio()),
                q.getId());
        if (filas != 1) throw new IllegalStateException("El cuestionario no existe o no admite avances.");
        if (avance.bloque() != null) completarBloque(q.getId(), avance.bloque(), avance.instante());
    }

    @Override
    public List<Resultado> finalizar(Cuestionario q, Avance avance, ResultadoCuestionario resumen) {
        return db.transaccion(() -> {
            actualizarCuestionario(q, avance);
            return guardarResultados(q, resumen, avance.fin());
        });
    }

    private List<Resultado> guardarResultados(Cuestionario q, ResultadoCuestionario resumen, Date fecha) {
        long id = db.insertar("""
                INSERT INTO "Resultado" ("idCuestionario","puntajeObtenido","puntajeRequerido",activo,cumplimiento,"fechaCalculo")
                VALUES(?,?,?,true,?,?) RETURNING "idResultado"
                """, q.getId(), resumen.obtenido(), resumen.requerido(),
                resumen.cumplimiento(), BaseSQL.milis(fecha));
        var guardados = new ArrayList<Resultado>();
        for (var resultado : resumen.competencias()) {
            var requerida = resultado.getCompetenciaRequerida();
            boolean cumplioMinimo = resumen.competenciasAprobadas()
                    .contains(requerida.getCompetencia().getId());

            long detalle = db.insertar("""
                    INSERT INTO "ResultadoCompetencia"
                        ("idResultado",
                        "idCompetencia",
                        "puntajeObtenido",
                        "cumpleMinimo")
                    VALUES (?, ?, ?, ?)
                    RETURNING "idResultadoCompetencia"
                    """,
                    id,
                    requerida.getCompetencia().getId(),
                    resultado.getPuntajeObtenido(),
                    cumplioMinimo
            );

            var guardado = Resultado.restaurar(
                requerida,
                detalle,
                resultado.getPuntajeObtenido(),
                fecha,
                cumplioMinimo
            );
            for (var factor : resultado.getResultadosFactor()) {
                long idResultadoFactor = db.insertar("""
                        INSERT INTO "ResultadoFactor" ("idResultadoCompetencia","idFactor","puntajeObtenido")
                        VALUES(?,?,?) RETURNING "idResultadoFactor"
                        """, detalle, factor.getFactor().getId(), factor.getPuntajeObtenido());
                guardado.agregarResultadoFactor(ResultadoFactor.restaurar(idResultadoFactor, factor.getFactor(),
                        factor.getPuntajeObtenido(), factor.getRespuestas()));
            }
            guardados.add(guardado);
        }
        return guardados;
    }

    private void leerResultados(Cuestionario q, boolean incluirFactores) {
        if (q.getEstado() != EstadoCuestionario.COMPLETADO) return;
        var resultados = db.leer("""
                SELECT c."idResultadoCompetencia",
                       c."idCompetencia",
                       c."puntajeObtenido",
                       c."cumpleMinimo",
                       r."fechaCalculo"
                FROM "ResultadoCompetencia" c JOIN "Resultado" r USING ("idResultado")
                WHERE r."idCuestionario" = ? ORDER BY c."idResultadoCompetencia"
                """, r -> {
                    long competencia = r.getLong("idCompetencia");
                    var requerida = q.getPuesto().getCompetenciasRequeridas().stream()
                            .filter(req -> req.getCompetencia().getId() == competencia).findFirst()
                            .orElseThrow(() -> new IllegalStateException("Falta el requisito del resultado."));
                    var resultado = Resultado.restaurar(
                        requerida,
                        r.getLong("idResultadoCompetencia"),
                        r.getDouble("puntajeObtenido"),
                        BaseSQL.fecha(r, "fechaCalculo"),
                        r.getBoolean("cumpleMinimo")
                    );
                    if (incluirFactores) leerFactores(q, resultado).forEach(resultado::agregarResultadoFactor);
                    return resultado;
                }, q.getId());
        resultados.forEach(q::agregarResultado);
    }

    private List<ResultadoFactor> leerFactores(Cuestionario q, Resultado resultado) {
        return db.leer("""
                SELECT "idResultadoFactor", "idFactor", "puntajeObtenido" FROM "ResultadoFactor"
                WHERE "idResultadoCompetencia" = ? ORDER BY "idResultadoFactor"
                """, r -> {
                    long id = r.getLong("idFactor");
                    var respuestas = q.getBloques().stream().flatMap(b -> b.getRespuestas().stream())
                            .filter(a -> a.getPregunta().getFactor().getId() == id).toList();
                    if (respuestas.isEmpty()) throw new IllegalStateException("El factor no tiene respuestas.");
                    return ResultadoFactor.restaurar(r.getLong("idResultadoFactor"),
                            respuestas.getFirst().getPregunta().getFactor(), r.getDouble("puntajeObtenido"), respuestas);
                }, resultado.getId());
    }
}
