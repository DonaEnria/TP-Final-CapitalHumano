package com.capitalhumano;
import com.capitalhumano.modelo.*;
import com.capitalhumano.gestor.*;
import com.capitalhumano.persistencia.*;
import com.capitalhumano.servicio.*;
import java.util.Date;
import java.util.List;

/** CU026 y regresiones de CU025 con CAPITAL_TEST_SCHEMA en un esquema vacío. */
public final class PruebasCU026 {
    private static BaseSQL base;
    private static EvaluacionDAO evaluacionDAO;
    private static ConfiguracionDAO configuracionDAO;
    private static FactorDAO factorDAO;
    private static OpcionRespuestaDAO opcionDAO;
    private static PreguntaDAO preguntaDAO;
    private static int ejecutadas;
    private static int fallidas;

    private PruebasCU026() { }

    public static void main(String[] args) {
        CatalogoPruebas.ejecutar(PruebasCU026::ejecutarPruebas);
    }

    private static void ejecutarPruebas(BaseSQL db) {
        base = db;
        evaluacionDAO = new EvaluacionDAOSQL(db);
        configuracionDAO = new ConfiguracionDAOSQL(db);
        configuracionDAO.actualizarParametros(new ConfiguracionSistema(1L, "Lea las instrucciones", 1, 3));
        factorDAO = new FactorDAOSQL(db, new CompetenciaDAOSQL(db));
        opcionDAO = new OpcionRespuestaDAOSQL(db);
        preguntaDAO = new PreguntaDAOSQL(db, opcionDAO);
        for (Factor factor : factorDAO.obtenerFactoresPorCompetencia(10L)) {
            for (int j = 0; j < 2; j++) {
                var opciones = List.of(new OpcionRespuesta(null, "Bajo", 4.0, 1, true),
                        new OpcionRespuesta(null, "Alto", 6.0, 2, true));
                preguntaDAO.crearPregunta(new Pregunta(null, "Pregunta " + factor.getId() + "." + j,
                        "Enunciado", "", true, TipoPregunta.ESCALA, factor.getCompetencia(), factor, opciones));
            }
        }

        probar("DAO obtiene un único cuestionario vigente con la firma singular del diagrama",
                PruebasCU026::consultaSingular);
        probar("el DAO persiste cambios, rechaza claves repetidas y retira altas sin actividad", PruebasCU026::altaYBaja);
        probar("la clave incorrecta impide iniciar y no consume accesos", PruebasCU026::claveIncorrecta);
        probar("cancelar conserva el cuestionario ACTIVO y no genera bloques", PruebasCU026::cancelarInstrucciones);
        probar("el máximo de accesos finaliza el cuestionario como INCOMPLETO", PruebasCU026::maximoAccesos);
        probar("el vencimiento EN_CURSO finaliza como INCOMPLETO", PruebasCU026::vencimientoEnCurso);
        probar("el vencimiento ACTIVO antes del primer ingreso queda SIN_CONTESTAR",
                PruebasCU026::vencimientoActivoAntesDeIniciar);
        probar("los parámetros se conservan solo al actualizar PostgreSQL", PruebasCU026::persistirParametros);
        probar("una actualización requiere una configuración existente", PruebasCU026::configuracionInexistente);
        probar("modificarParametros actualiza el tiempo máximo central", PruebasCU026::modificarParametrosActualizaTiempo);
        probar("el cierre programado finaliza cuestionarios vencidos según su estado",
                PruebasCU026::cierreProgramado);
        probar("el cierre programado persiste el vencimiento en curso", PruebasCU026::cierreProgramadoEnCurso);
        probar("CU025 y CU026 omiten solo el factor con preguntas insuficientes", PruebasCU026::factorInsuficiente);
        probar("CU026 rechaza una competencia sin factores evaluables", PruebasCU026::ningunFactorEvaluable);
        probar("reanudar devuelve el primer bloque pendiente sin volver a generar preguntas", PruebasCU026::reanudar);
        probar("aceptar genera bloques, guardar exige respuestas completas y finalizar calcula resultados",
                PruebasCU026::flujoCompleto);
        ejecutar("Pruebas CU026 ejecutadas: " + ejecutadas + "; fallidas: " + fallidas + ".");
        if (fallidas > 0) throw new AssertionError("Fallaron " + fallidas + " pruebas de CU026.");
    }

    private static void consultaSingular() {
        Fixture f = new Fixture(EstadoCuestionario.ACTIVO, 0, new Date(), null, null);
        var leido = f.cuestionarioDAO.obtenerCuestionarioActivo("DNI", "100");
        igual(f.cuestionario.getId(), leido.getId());
        afirmar(leido != f.cuestionario, "Se devolvió la instancia local.");
        leido.cambiarEstado(EstadoCuestionario.SIN_CONTESTAR);
        igual(EstadoCuestionario.ACTIVO, f.cuestionarioDAO.porClave(" clave123 ").getEstado());
        igual(null, f.cuestionarioDAO.obtenerCuestionarioActivo("DNI", "999"));
    }

    private static void altaYBaja() {
        Fixture f = new Fixture(EstadoCuestionario.ACTIVO, 0, new Date(), null, null);
        CuestionarioDAO dao = new CuestionarioDAOSQL(base, opcionDAO, evaluacionDAO);
        esperar(IllegalArgumentException.class, () -> dao.guardar(f.cuestionario));
        esperar(IllegalArgumentException.class, () -> dao.guardar(
                new Cuestionario(EstadoCuestionario.ACTIVO, "clave123", f.candidato, f.evaluacion)));
        f.cuestionario.setCantidadPreguntasPorBloque(3);
        dao.actualizarCuestionario(f.cuestionario);
        igual(3, f.cuestionarioDAO.porClave("CLAVE123").getCantidadPreguntasPorBloque());
        CatalogoPruebas.eliminarCuestionario(base, f.cuestionario);
        igual(false, f.cuestionarioDAO.existeClave("CLAVE123"));
        igual(null, f.cuestionarioDAO.obtenerCuestionarioActivo("DNI", "100"));
        esperar(IllegalArgumentException.class, () -> dao.actualizarCuestionario(f.cuestionario));
    }

    private static void claveIncorrecta() {
        Fixture f = new Fixture(EstadoCuestionario.ACTIVO, 0, new Date(), null, null);
        esperar(IllegalArgumentException.class,
                () -> f.gestor.iniciarCuestionario("DNI", "100", "INCORRECTA"));
        igual(0, f.cuestionario.getCantidadAccesos());
        igual(EstadoCuestionario.ACTIVO, f.cuestionario.getEstado());
    }

    private static void cancelarInstrucciones() {
        Fixture f = new Fixture(EstadoCuestionario.ACTIVO, 0, new Date(), null, null);
        Cuestionario devuelto = f.gestor.iniciarCuestionario("DNI", "100", "CLAVE123");
        igual(f.cuestionario.getId(), devuelto.getId());
        igual(EstadoCuestionario.ACTIVO, devuelto.getEstado());
        igual(1, devuelto.getCantidadAccesos());
        igual(0, devuelto.getBloques().size());
        // La interfaz termina el flujo al cancelar y no invoca obtenerBloquePendiente.
        igual(EstadoCuestionario.ACTIVO, f.cuestionarioDAO.obtenerCuestionarioActivo("DNI", "100").getEstado());
    }

    private static void maximoAccesos() {
        Fixture f = new Fixture(EstadoCuestionario.ACTIVO, 3, new Date(), null, null);
        Cuestionario devuelto = f.gestor.iniciarCuestionario("DNI", "100", "CLAVE123");
        igual(EstadoCuestionario.INCOMPLETO, devuelto.getEstado());
        igual(3, devuelto.getCantidadAccesos());
        igual(EstadoCuestionario.INCOMPLETO, f.cuestionarioDAO.porClave(f.cuestionario.getClave()).getEstado());
    }

    private static void vencimientoEnCurso() {
        Date antigua = new Date(System.currentTimeMillis() - 120_000L);
        Fixture f = new Fixture(EstadoCuestionario.EN_CURSO, 0, antigua, antigua, antigua);
        Cuestionario devuelto = f.gestor.iniciarCuestionario("DNI", "100", "CLAVE123");
        igual(EstadoCuestionario.INCOMPLETO, devuelto.getEstado());
    }

    private static void vencimientoActivoAntesDeIniciar() {
        Date antigua = new Date(System.currentTimeMillis() - 120_000L);
        Fixture f = new Fixture(EstadoCuestionario.ACTIVO, 0, antigua, null, antigua);
        Cuestionario devuelto = f.gestor.iniciarCuestionario("DNI", "100", "CLAVE123");
        igual(EstadoCuestionario.SIN_CONTESTAR, devuelto.getEstado());
        igual(0, devuelto.getCantidadAccesos());
    }

    private static void persistirParametros() {
        var original = configuracionDAO.obtenerParametros();
        try {
            var editada = configuracionDAO.obtenerParametros();
            editada.modificarParametros("Nuevo límite", 4);
            igual(1, configuracionDAO.obtenerParametros().getTiempoMaximoMinutos());
            configuracionDAO.actualizarParametros(editada);
            editada.modificarParametros("Cambio sin guardar", 10);
            var leida = configuracionDAO.obtenerParametros();
            igual("Nuevo límite", leida.getInstruccionesCuestionario());
            igual(4, leida.getTiempoMaximoMinutos());
            igual(3, leida.getCantidadAccesosMaximos());
        } finally {
            configuracionDAO.actualizarParametros(original);
        }
    }

    private static void configuracionInexistente() {
        esperar(IllegalArgumentException.class, () -> configuracionDAO.actualizarParametros(null));
        esperar(IllegalArgumentException.class, () -> configuracionDAO.actualizarParametros(
                new ConfiguracionSistema(999L, "No guardar", 2, 2)));
        igual(1, configuracionDAO.obtenerParametros().getTiempoMaximoMinutos());
    }

    private static void modificarParametrosActualizaTiempo() {
        ConfiguracionSistema configuracion = new ConfiguracionSistema(1L, "Instrucciones", 10, 3);
        configuracion.modificarParametros("Instrucciones actualizadas", 4);
        igual(4, configuracion.getTiempoMaximoMinutos());
        configuracion.modificarParametros("Nuevas instrucciones", 2);
        igual(2, configuracion.getTiempoMaximoMinutos());
        igual("Nuevas instrucciones", configuracion.getInstruccionesCuestionario());
        esperar(IllegalArgumentException.class, () -> configuracion.modificarParametros("No aplicar", 0));
        igual(2, configuracion.getTiempoMaximoMinutos());
        igual("Nuevas instrucciones", configuracion.getInstruccionesCuestionario());
    }

    private static void cierreProgramado() {
        Date antigua = new Date(System.currentTimeMillis() - 120_000L);
        Fixture activo = new Fixture(EstadoCuestionario.ACTIVO, 0, antigua, null, antigua);
        activo.gestor.finalizarCuestionariosVencidos();
        igual(EstadoCuestionario.SIN_CONTESTAR, activo.cuestionarioDAO.porClave("CLAVE123").getEstado());
    }

    private static void cierreProgramadoEnCurso() {
        Date antigua = new Date(System.currentTimeMillis() - 120_000L);

        Fixture enCurso = new Fixture(EstadoCuestionario.EN_CURSO, 0, antigua, antigua, antigua);
        enCurso.gestor.finalizarCuestionariosVencidos();
        igual(EstadoCuestionario.INCOMPLETO, enCurso.cuestionarioDAO.porClave("CLAVE123").getEstado());
    }

    private static void reanudar() {
        Fixture f = new Fixture(EstadoCuestionario.ACTIVO, 0, new Date(), null, null);
        Cuestionario cuestionario = f.gestor.iniciarCuestionario("DNI", "100", "CLAVE123");
        BloqueCuestionario primero = f.gestor.obtenerBloquePendiente(cuestionario);
        responderTodo(primero);
        f.gestor.guardarBloqueCuestionario(primero);
        int cantidadBloques = cuestionario.getBloques().size();
        Long idSegundoBloque = cuestionario.getBloques().get(1).getId();

        Cuestionario retomado = f.gestor.iniciarCuestionario("DNI", "100", "CLAVE123");
        igual(cuestionario.getId(), retomado.getId());
        igual(2, retomado.getBloques().getFirst().getRespuestas().size());
        igual(primero.getRespuestas().getFirst().getId(), retomado.getBloques().getFirst().getRespuestas().getFirst().getId());
        igual(2, retomado.getCantidadAccesos());
        igual(cantidadBloques, retomado.getBloques().size());
        igual(idSegundoBloque, f.gestor.obtenerBloquePendiente(retomado).getId());
    }

    private static void factorInsuficiente() {
        Fixture f = new Fixture(EstadoCuestionario.ACTIVO, 0, new Date(), null, null);
        Long factor = f.factores.getFirst().getId();
        preguntaDAO.eliminarPregunta(preguntaDAO.obtenerPreguntasPorFactor(factor).getFirst().getId());
        var q = f.gestor.iniciarCuestionario("DNI", "100", "CLAVE123");
        noNulo(f.gestor.obtenerBloquePendiente(q));
        var preguntas = q.getBloques().stream().flatMap(b -> b.getPreguntas().stream()).toList();
        igual(4, preguntas.size());
        afirmar(preguntas.stream().noneMatch(p -> factor.equals(p.getFactor().getId())),
                "No se debe incluir un factor con una sola pregunta activa.");
    }

    private static void ningunFactorEvaluable() {
        Fixture f = new Fixture(EstadoCuestionario.ACTIVO, 0, new Date(), null, null);
        for (Factor factor : f.factores)
            preguntaDAO.eliminarPregunta(preguntaDAO.obtenerPreguntasPorFactor(factor.getId()).getFirst().getId());
        var q = f.gestor.iniciarCuestionario("DNI", "100", "CLAVE123");
        esperar(IllegalStateException.class, () -> f.gestor.obtenerBloquePendiente(q));
        igual(0, f.cuestionarioDAO.porClave("CLAVE123").getBloques().size());
    }

    private static void flujoCompleto() {
        Fixture f = new Fixture(EstadoCuestionario.ACTIVO, 0, new Date(), null, null);
        Cuestionario devuelto = f.gestor.iniciarCuestionario("DNI", "100", "CLAVE123");
        igual(EstadoCuestionario.ACTIVO, devuelto.getEstado());
        igual(0, devuelto.getBloques().size());

        BloqueCuestionario bloque = f.gestor.obtenerBloquePendiente(devuelto);
        noNulo(bloque);
        igual(EstadoCuestionario.EN_CURSO, devuelto.getEstado());
        igual(2, devuelto.getCantidadPreguntasPorFactor());
        igual(2, devuelto.getCantidadPreguntasPorBloque());
        afirmar(devuelto.getBloques().size() == 3, "Se esperaban tres bloques para seis preguntas.");

        Pregunta faltante = bloque.getPreguntas().get(1);
        bloque.agregarRespuesta(respuestaAlta(bloque.getPreguntas().get(0)));
        afirmar(!bloque.validarRespuestasCompletas(), "El bloque debía marcar la pregunta pendiente.");
        f.gestor.guardarBloqueCuestionario(bloque);
        igual(false, bloque.getCompletado());
        igual(null, bloque.getRespuestas().get(0).getFechaRespuesta());

        bloque.agregarRespuesta(respuestaAlta(faltante));
        f.gestor.guardarBloqueCuestionario(bloque);
        igual(true, bloque.getCompletado());
        afirmar(bloque.getRespuestas().stream().allMatch(r -> r.getId() != null && r.getFechaRespuesta() != null),
                "Al guardar el bloque deben registrarse todas sus respuestas.");

        BloqueCuestionario siguiente;
        while ((siguiente = f.gestor.obtenerBloquePendiente(devuelto)) != null) {
            responderTodo(siguiente);
            f.gestor.guardarBloqueCuestionario(siguiente);
        }
        afirmar(devuelto.getBloques().stream().allMatch(b -> Boolean.TRUE.equals(b.getCompletado())),
                "Todos los bloques deben quedar completos antes de finalizar.");

        f.gestor.finalizarCuestionario(devuelto);
        igual(EstadoCuestionario.COMPLETADO, devuelto.getEstado());
        noNulo(devuelto.getFechaFin());
        igual(1, devuelto.getResultados().size());
        Resultado resultado = devuelto.getResultados().get(0);
        igual(3, resultado.getResultadosFactor().size());
        afirmar(resultado.getResultadosFactor().stream().allMatch(r -> r.getRespuestas().size() == 2),
                "Cada factor debe agrupar las dos respuestas de su identificador.");
        igual(6.0, resultado.getPuntajeObtenido());
        igual(5.0, resultado.getPuntajeRequerido());
        igual(true, resultado.cumpleMinimo());
        noNulo(resultado.getFechaCalculo());
        CuestionarioDAO lector = new CuestionarioDAOSQL(base, opcionDAO, evaluacionDAO);
        var guardado = lector.porClave("CLAVE123");
        igual(EstadoCuestionario.COMPLETADO, guardado.getEstado());
        igual(6, guardado.getPosicion());
        esperar(IllegalArgumentException.class, () -> CatalogoPruebas.eliminarCuestionario(base, guardado));
        igual(resultado.getId(), guardado.getResultados().getFirst().getId());
        igual(6.0, guardado.getResultados().getFirst().getPuntajeObtenido());
        igual(3, guardado.getResultados().getFirst().getResultadosFactor().size());
        igual(null, f.cuestionarioDAO.obtenerCuestionarioActivo("DNI", "100"));
    }

    private static RespuestaCandidato respuestaAlta(Pregunta pregunta) {
        OpcionRespuesta opcion = pregunta.getOpciones().stream()
                .filter(o -> Boolean.TRUE.equals(o.getActivo()) && o.getPuntaje() == 6.0)
                .findFirst().orElseThrow();
        return new RespuestaCandidato(pregunta, opcion);
    }

    private static void responderTodo(BloqueCuestionario bloque) {
        for (Pregunta pregunta : bloque.getPreguntas()) bloque.agregarRespuesta(respuestaAlta(pregunta));
    }

    private static void probar(String nombre, Runnable caso) {
        ejecutadas++;
        try {
            CatalogoPruebas.aislar(base, caso);
            System.out.println("OK  " + nombre);
        } catch (Throwable error) {
            fallidas++;
            System.err.println("ERROR  " + nombre + " -> " + error);
        }
    }

    private static void ejecutar(String mensaje) { System.out.println(mensaje); }

    private static void esperar(Class<? extends Throwable> tipo, Runnable accion) {
        try {
            accion.run();
        } catch (Throwable error) {
            if (tipo.isInstance(error)) return;
            throw new AssertionError("Se esperaba " + tipo.getSimpleName() + " pero se recibió "
                    + error.getClass().getSimpleName(), error);
        }
        throw new AssertionError("Se esperaba " + tipo.getSimpleName() + " y no se lanzó excepción.");
    }

    private static void afirmar(boolean condicion, String mensaje) {
        if (!condicion) throw new AssertionError(mensaje);
    }

    private static void igual(Object esperado, Object actual) {
        if (esperado == null ? actual != null : !esperado.equals(actual)) {
            throw new AssertionError("Esperado: " + esperado + "; actual: " + actual);
        }
    }

    private static void noNulo(Object valor) {
        if (valor == null) throw new AssertionError("Se esperaba un valor no nulo.");
    }

    private static final class Fixture {
        private final List<Factor> factores = factorDAO.obtenerFactoresPorCompetencia(10L);
        private final Competencia competencia = factores.get(0).getCompetencia();
        private final Puesto puesto;
        private final Evaluacion evaluacion;
        private final Candidato candidato = new Candidato(true, 1, "Pérez", "Ana", "DNI", "100",
                null, null, null, null, "ana@example.test", false);
        private final Cuestionario cuestionario;
        private final CuestionarioDAO cuestionarioDAO = new CuestionarioDAOSQL(base, opcionDAO, evaluacionDAO);
        private final GestorCuestionarios gestor;

        private Fixture(EstadoCuestionario estado, int accesos, Date fechaCambioEstado,
                        Date fechaInicio, Date fechaCreacion) {
            List<CompetenciaRequerida> requeridas = List.of(new CompetenciaRequerida(competencia, 5.0));
            puesto = new Puesto("P-1", "Analista", "", true, new Empresa("Acme"), requeridas);
            evaluacion = new Evaluacion(null, new Date(), puesto);
            evaluacionDAO.guardar(evaluacion);

            cuestionario = new Cuestionario(null, fechaCreacion == null ? new Date() : fechaCreacion,
                    null, null, fechaInicio, null, fechaCambioEstado, accesos, "CLAVE123", estado,
                    candidato, evaluacion);
            CatalogoPruebas.candidato(base, candidato);
            cuestionarioDAO.guardar(cuestionario);
            gestor = new GestorCuestionarios(new CandidatoDAOSQL(base), cuestionarioDAO,
                    evaluacionDAO, new ExportadorExcel(), configuracionDAO, factorDAO, preguntaDAO);
        }

    }
}
