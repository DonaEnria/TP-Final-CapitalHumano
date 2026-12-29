package com.capitalhumano.persistencia;

import com.capitalhumano.dto.CandidatoDTO;
import com.capitalhumano.dto.OpcionRespuestaDTO;
import com.capitalhumano.modelo.*;
import java.nio.file.Files;
import java.util.Date;
import java.util.List;

/** Se ejecuta con CAPITAL_TEST_SCHEMA en un esquema de prueba vacío de PostgreSQL 18. */
public final class PruebasEjecucion {
  private static void comprobar(boolean condicion, String mensaje) {
    if (!condicion) throw new AssertionError(mensaje);
  }

  private static int cantidad(BaseSQL db, String consulta, Object... parametros) {
    return db.leer(consulta, r -> r.getInt(1), parametros).get(0);
  }

  public static void comprobarTrasReapertura(Sesion s) {
    AuditoriaDAO auditoriaDAO = new AuditoriaDAOSQL(s.db);
    var auditorias = auditoriaDAO.obtenerAuditorias();
    comprobar(auditorias.size() == 1, "La baja debe dejar una sola auditoría");
    var baja = auditorias.get(0);
    comprobar(baja.getFechaHora() != null
            && baja.getDetalleOperacion().equals("Usuario: CONSULTOR | Baja lógica de pregunta")
            && baja.getEntidadAfectada().startsWith("Pregunta PERSISTENCIA (id "),
        "No se recuperó la auditoría de la baja al reabrir la sesión");
    comprobar(s.db.leer("""
        SELECT (SELECT count(*) FROM "Resultado" WHERE cumplimiento AND "puntajeObtenido"=10)=1
          AND (SELECT count(*) FROM "ResultadoCompetencia" WHERE "cumpleMinimo")=3
          AND (SELECT count(*) FROM "ResultadoFactor" WHERE "puntajeObtenido"=10)=3
          AND (SELECT count(*) FROM "BloqueCuestionario" WHERE completado AND "fechaCompletado" IS NOT NULL)=3
          AND (SELECT count(*) FROM "RespuestaCandidato" WHERE "fechaRespuesta" IS NOT NULL
               AND "idPregunta" IS NOT NULL AND "idOpcionRespuesta" IS NOT NULL)=6
          AND EXISTS (SELECT 1 FROM "RegistroEjecucion" WHERE accion='Confirmar bloque')
        """, r -> r.getBoolean(1)).get(0), "Relaciones del DER después de reabrir");
  }

  private static void comprobarCargaInicial(BaseSQL db) {
    comprobar(cantidad(db, """
        SELECT count(*) FROM "ConfiguracionSistema"
        WHERE "idConfiguracionSistema" = 1 AND "tiempoMaximoMinutos" = 60 AND "cantidadAccesosMaximos" = 3
        """) == 1, "Falta la configuración inicial");
    comprobar(cantidad(db, "SELECT count(*) FROM app_candidato") == 4
        && cantidad(db, "SELECT count(*) FROM app_puesto") == 2
        && cantidad(db, "SELECT count(*) FROM app_pregunta") == 6, "Catálogo inicial incorrecto");
    for (var tipo : TipoPregunta.values()) {
      int opciones = switch (tipo) {
        case OPCION_MULTIPLE -> 3;
        case VERDADERO_FALSO -> 2;
        case ESCALA -> 4;
      };
      comprobar(cantidad(db, """
          SELECT count(*) FROM (
            SELECT p."idPregunta" FROM "Pregunta" p JOIN "OpcionRespuesta" o USING ("idPregunta")
            WHERE p.activo AND p."idTipoPregunta" = ?
            GROUP BY p."idPregunta"
            HAVING count(*) = ? AND bool_and(o.activo AND o."versionOpciones" = 1)
              AND min(o.orden) = 1 AND max(o.orden) = count(*) AND sum(o.puntaje) = 10
          ) AS preguntas
          """, tipo.name(), opciones) == 2, "Conjuntos iniciales incorrectos para " + tipo);
    }
  }

  private static void comprobarCandidatosYCompetencias(BaseSQL db) {
    CandidatoDAO candidatos = new CandidatoDAOSQL(db);
    CompetenciaDAO competencias = new CompetenciaDAOSQL(db);
    var todos = candidatos.buscarCandidatos(null, null, null);
    var seleccion = List.of(todos.getLast(), todos.get(1), todos.getFirst(), todos.get(2));
    comprobar(candidatos.buscarActivos(seleccion).stream().map(Candidato::getNroCandidato).toList()
        .equals(List.of(104, 102, 101, 103)), "Se alteró el orden de selección de CU025");
    comprobar(candidatos.buscarActivos(List.of()).isEmpty()
        && candidatos.buscarCandidatos(" PÉREZ ", "martÍN", 104).size() == 1,
        "No se respetó la selección vacía o los filtros de candidatos");
    var competencia = competencias.obtenerCompetencia(2L);
    competencia.setActivo(false);
    todos.getFirst().setEliminado(true);
    comprobar(competencias.obtenerCompetencia(2L).getActivo()
        && candidatos.buscarActivos(List.of(todos.getFirst())).size() == 1,
        "Se usó un cambio local sin guardar en la base");
    db.transaccion(() -> {
      CatalogoPruebas.aislar(db, () -> {
        db.ejecutar("UPDATE app_candidato SET activo = false WHERE numero = 102");
        db.ejecutar("UPDATE app_candidato SET eliminado = true WHERE numero = 103");
        db.ejecutar("UPDATE app_competencia SET nombre = 'Análisis de equipo', activo = false WHERE id = 2");
        comprobar(candidatos.buscarActivos(seleccion).stream().map(Candidato::getNroCandidato).toList()
            .equals(List.of(104, 101)) && candidatos.buscarCandidatos(null, null, null).size() == 2,
            "Se ofrecieron candidatos inactivos o eliminados");
        var actual = competencias.obtenerCompetencia(2L);
        comprobar(!actual.getActivo() && actual.getNombre().equals("Análisis de equipo")
            && competencias.buscarCompetencias(" ANÁLISIS ").getFirst().getId().equals(2L)
            && competencias.obtenerCompetencia(-1L) == null, "Se reutilizó una competencia desactualizada");
      });
      return null;
    });
    comprobar(candidatos.buscarActivos(seleccion).size() == 4 && competencias.obtenerCompetencia(2L).getActivo(),
        "La consulta no reflejó la reversión de los cambios");
  }

  private static void comprobarPuestos(Sesion s) {
    var original = s.puestos.obtenerPuesto("PST-002");
    comprobar(original.getCompetenciasRequeridas().getFirst().getPuntajeMinimo() == 4.0,
        "No se leyó el mínimo original del puesto");
    s.db.transaccion(() -> {
      CatalogoPruebas.aislar(s.db, () -> {
        s.db.ejecutar("""
            UPDATE "Puesto" SET nombre = 'Técnico', "idEmpresa" =
              (SELECT "idEmpresa" FROM "Empresa" WHERE nombre = 'TechCorp') WHERE codigo = 'PST-002'
            """);
        s.db.ejecutar("""
            UPDATE requiere SET "puntajeMinimo" = 8 WHERE codigo = 'PST-002'
            """);
        var resultados = s.puestos.buscarPuesto("pst-002", "TÉC", "tech");
        comprobar(resultados.size() == 1 && resultados.getFirst().getNombre().equals("Técnico")
            && resultados.getFirst().getCompetenciasRequeridas().getFirst().getPuntajeMinimo() == 8.0,
            "La sesión reutilizó la empresa, el nombre o los requisitos anteriores");
        s.db.ejecutar("UPDATE \"Puesto\" SET activo = false WHERE codigo = 'PST-002'");
        comprobar(s.puestos.buscarPuesto(null, null, null).size() == 1  // MODIFICACION - Eliminacion del metodo redundante buscarPuestos(..., ...)
            && !s.puestos.obtenerPuesto("PST-002").getActivo(), "Se siguió ofreciendo un puesto inactivo");
      });
      return null;
    });
    comprobar(s.puestos.buscarPuesto(null, null, null).size() == 2, "La consulta no reflejó la reversión"); // MODIFICACION - Eliminacion del metodo redundante buscarPuestos(..., ...)
  }

  private static void comprobarOrdenDuplicado(Runnable guardar) {
    try {
      guardar.run();
      throw new AssertionError("Se guardaron dos opciones con el mismo orden");
    } catch (IllegalStateException ex) {
      comprobar(ex.getCause() instanceof java.sql.SQLException sql && "23505".equals(sql.getSQLState()),
          ex.getMessage());
    }
  }

  private static void comprobarOpciones(Sesion s) {
    var factor = s.gestorFactores.buscarFactor("Trabajo en equipo", "Cooperación").getFirst();
    OpcionRespuestaDAO dao = new OpcionRespuestaDAOSQL(s.db);
    var origen = s.respuestas.buscarConjuntos().stream()
        .filter(c -> c.getNombre().equals("CLARIDAD 2")).findFirst().orElseThrow();
    var tipo = s.preguntas.tipoDeConjunto(origen.getId());
    comprobar(tipo == TipoPregunta.ESCALA, "Falta la escala inicial");
    var filas = s.respuestas.opcionesParaGrilla(origen.getId());
    // La ponderación de la nueva pregunta es independiente de la que tenga el origen.
    for (var fila : filas) fila.setPuntaje(fila.getOrden() == 1 ? 10.0 : 0.0);
    s.preguntas.darDeAltaPregunta(factor.getCompetencia(), factor, "Escala de prueba",
        "¿Con qué frecuencia?", "", filas, origen.getId());
    var p = s.preguntas.buscarPregunta(factor).stream()
        .filter(pregunta -> pregunta.getNombre().equals("ESCALA DE PRUEBA")).findFirst().orElseThrow();
    var originales = s.respuestas.opcionesParaAlta(p.getId());
    comprobar(originales.size() == 4 && p.getTipo() == tipo
        && originales.stream().map(OpcionRespuesta::getTexto).toList()
            .equals(filas.stream().map(OpcionRespuestaDTO::getTexto).toList())
        && originales.stream().noneMatch(o -> filas.stream().anyMatch(a -> a.getId().equals(o.getId()))),
        "La pregunta nueva debe tener su propio conjunto de opciones");

    // El segundo INSERT de la versión falla por repetir el orden de la primera opción.
    var repetidas = originales.stream().map(o ->
        new OpcionRespuesta(o.getId(), o.getTexto(), o.getPuntaje(), 1, true)).toList();
    comprobarOrdenDuplicado(() -> dao.guardarOpciones(p.getId(), repetidas));
    comprobarOrdenDuplicado(() ->
        s.preguntas.modificarPregunta(p, tipo, p.getNombre(), "Cambio fallido", "", repetidas));
    comprobar(dao.obtenerOpcionesPorVersion(p.getId(), 2).isEmpty()
        && dao.obtenerOpcionesPorPregunta(p.getId()).stream().map(OpcionRespuesta::getId).toList()
            .equals(originales.stream().map(OpcionRespuesta::getId).toList())
        && cantidad(s.db, "SELECT count(*) FROM app_pregunta WHERE id=? AND enunciado=?",
            p.getId(), p.getEnunciado()) == 1, "Quedó una edición parcial tras el error");

    var nuevas = originales.stream().map(o -> new OpcionRespuesta(o.getId(), o.getTexto(),
        o.getOrden() == 2 ? 10.0 : 0.0, o.getOrden(), true)).toList();
    s.preguntas.modificarPregunta(p, tipo, p.getNombre(), p.getEnunciado(), "", nuevas);
    var vigentes = s.respuestas.opcionesParaAlta(p.getId());
    var anteriores = dao.obtenerOpcionesPorVersion(p.getId(), 1);
    comprobar(vigentes.get(1).getPuntaje() == 10.0 && anteriores.get(1).getPuntaje() == 0.0
        && !anteriores.get(1).getActivo() && !vigentes.get(1).getId().equals(anteriores.get(1).getId()),
        "El selector o el historial mezcló las ponderaciones");
    s.db.ejecutar("UPDATE app_pregunta SET descripcion = ? WHERE id = ?", "Desde SQL", p.getId());
    var consultada = s.preguntas.buscarPregunta(null, null, "Escala de prueba").get(0);
    comprobar("Desde SQL".equals(consultada.getDescripcion()), "Se reutilizó una pregunta desactualizada");
    s.db.ejecutar("""
        ALTER TABLE "RegistroAuditoria" ADD CONSTRAINT fallo_auditoria CHECK (false) NOT VALID
        """);
    try {
      s.preguntas.darDeBajaPregunta(p);
      throw new AssertionError("Se aceptó una baja sin auditoría");
    } catch (IllegalStateException fallo) {
      comprobar(fallo.getMessage().contains("fallo_auditoria"), fallo.getMessage());
      comprobar(p.getActivo() && cantidad(s.db, "SELECT count(*) FROM app_pregunta WHERE id = ? AND activo",
          p.getId()) == 1 && cantidad(s.db, "SELECT count(*) FROM app_auditoria") == 0,
          "El fallo de auditoría dejó una baja parcial");
    } finally {
      s.db.ejecutar("ALTER TABLE \"RegistroAuditoria\" DROP CONSTRAINT fallo_auditoria");
    }
    s.preguntas.darDeBajaPregunta(p);
    comprobar(!p.getActivo(), "La baja no actualizó el estado de la pregunta seleccionada");
    try {
      s.preguntas.darDeBajaPregunta(consultada);
      throw new AssertionError("Se aceptó una segunda baja de la misma pregunta");
    } catch (IllegalArgumentException esperado) {
      comprobar(cantidad(s.db, "SELECT count(*) FROM app_auditoria WHERE entidad = ?",
          "Pregunta " + p.getNombre() + " (id " + p.getId() + ")") == 1, "La baja duplicó la auditoría");
    }
    comprobar(s.respuestas.opcionesParaAlta(p.getId()).isEmpty()
        && s.respuestas.opcionesParaAlta(origen.getId()).stream().map(OpcionRespuesta::getId).toList()
            .equals(filas.stream().map(OpcionRespuestaDTO::getId).toList()),
        "El catálogo debe conservar la escala de origen y excluir la de prueba");
  }

  private static void comprobarAuditoria(BaseSQL db) {
    AuditoriaDAO dao = new AuditoriaDAOSQL(db);
    var iniciales = dao.obtenerAuditorias();
    comprobar(iniciales.size() == 1, "Falta la auditoría de la baja o se duplicó");
    var fecha = new Date(1_700_000_000_123L);
    var registro = new RegistroAuditoria(fecha, "Cambio de 'descripción'", "Pregunta de prueba");
    AuditoriaDAO escritor = new AuditoriaDAOSQL(db);
    escritor.registrarAuditoria(registro);
    var lecturas = dao.obtenerAuditorias();
    comprobar(lecturas.size() == 2 && lecturas.get(0).getEntidadAfectada().equals(
        iniciales.get(0).getEntidadAfectada()), "La consulta no respetó el orden de registro");
    var recuperado = lecturas.get(1);
    comprobar(fecha.equals(recuperado.getFechaHora())
        && registro.getDetalleOperacion().equals(recuperado.getDetalleOperacion())
        && registro.getEntidadAfectada().equals(recuperado.getEntidadAfectada()),
        "Se alteraron los datos de la auditoría");

    int eventos = cantidad(db, "SELECT count(*) FROM \"RegistroEjecucion\"");
    try {
      dao.registrarEjecucion(new RegistroEjecucion(fecha, "Ingresar", "EN_CURSO"));
      throw new AssertionError("Se aceptó un evento sin cuestionario");
    } catch (IllegalArgumentException esperado) {
      comprobar(cantidad(db, "SELECT count(*) FROM \"RegistroEjecucion\"") == eventos,
          "Se guardó un evento sin cuestionario");
    }
  }

  private static void comprobarLimiteDeAccesos(Sesion s) {
    var puesto = s.puestos.buscarPuesto(null, "Analista", "").get(0); // MODIFICACION - Eliminacion del metodo redundante buscarPuestos(..., ...)
    var candidato = s.candidatos.buscarCandidatos("López", "", null).get(0);
    var claves = s.cuestionarios.generarClavesAcceso(List.<CandidatoDTO>of(candidato));
    s.cuestionarios.evaluarCandidatos(claves, puesto);
    var q = s.cuestionarios.porClave(claves.get(0).getClaveAcceso());
    q = s.cuestionarios.iniciarCuestionario(q.getCandidato().getTipoDocumento(), q.getCandidato().getNroDocumento(), q.getClave());
    ConfiguracionDAO dao = new ConfiguracionDAOSQL(s.db);
    var original = dao.obtenerParametros();
    try {
      dao.actualizarParametros(new ConfiguracionSistema(original.getId(), "Un acceso", 60, 1));
      try {
        s.cuestionarios.validarIngreso(q.getCandidato().getTipoDocumento(), q.getCandidato().getNroDocumento(), q.getClave());
        throw new AssertionError("Se ignoró el nuevo límite de ingresos");
      } catch (IllegalArgumentException esperado) {
        q = s.cuestionarios.porClave(q.getClave());
        comprobar(q.getEstado() == EstadoCuestionario.INCOMPLETO && q.getCantidadAccesos() == 1,
            "El cuestionario no aplicó el límite vigente");
      }
    } finally {
      dao.actualizarParametros(original);
    }
  }

  private static Long primeraOpcion(Cuestionario q) {
    var bloque = q.getBloques().getFirst();
    return bloque.getRespuestas().stream().filter(r -> r.getPregunta().equals(bloque.getPreguntas().getFirst()))
        .findFirst().orElseThrow().getOpcionSeleccionada().getId();
  }

  private static void comprobarCorreccion(Sesion s, Cuestionario q) {
    var opciones = q.getBloques().getFirst().getPreguntas().getFirst().getOpciones();
    s.cuestionarios.responder(q, 0, opciones.getFirst());
    var primera = q.getBloques().getFirst().getRespuestas().getFirst();
    s.cuestionarios.responder(q, 0, opciones.getLast());
    var leido = s.cuestionarios.porClave(q.getClave());
    var guardada = leido.getBloques().getFirst().getRespuestas().getFirst();
    comprobar(leido != q && leido.getBloques().stream().mapToInt(b -> b.getRespuestas().size()).sum() == 1 && guardada.getId().equals(primera.getId())
        && guardada.getFechaRespuesta() != null && guardada.getOpcionSeleccionada().getId().equals(opciones.getLast().getId()),
        "La corrección duplicó la respuesta o se perdió la nueva opción");
    comprobar(cantidad(s.db, """
        SELECT count(*) FROM "RespuestaCandidato"
        WHERE "idRespuestaCandidato" = ? AND "fechaRespuesta" = ? AND "idOpcionRespuesta" = ?
        """, guardada.getId(), guardada.getFechaRespuesta().getTime(), opciones.getLast().getId()) == 1,
        "El identificador o la fecha de respuesta no provienen de la base");
  }

  private static void comprobarVencimiento(Sesion s, String clave) {
    var q = s.registro.porClave(clave);
    var candidato = s.candidatos.buscarCandidatos("", "", q.getCandidato().getNroCandidato()).getFirst();
    comprobar(s.candidatos.validarCandidatos(List.of(candidato)).size() == 1, "No se detectó el cuestionario activo");
    s.db.ejecutar("UPDATE app_cuestionario SET creado = ? WHERE id = ?",
        System.currentTimeMillis() - java.time.Duration.ofDays(16).toMillis(), q.getId());
    comprobar(s.candidatos.validarCandidatos(List.of(candidato)).isEmpty()
        && s.registro.porClave(clave).getEstado() == EstadoCuestionario.SIN_CONTESTAR,
        "El vencimiento en la BD no liberó al candidato para otra evaluación");
    comprobar(cantidad(s.db, """
        SELECT count(*) FROM "RegistroEjecucion" WHERE "idCuestionario" = ? AND detalle = 'SIN_CONTESTAR'
        """, q.getId()) == 1, "El vencimiento no se auditó exactamente una vez");
    var claves = s.cuestionarios.generarClavesAcceso(List.of(candidato));
    s.cuestionarios.evaluarCandidatos(claves, q.getPuesto());
    comprobar(!q.getId().equals(s.registro.porClave(claves.getFirst().getClaveAcceso()).getId()),
        "Se reutilizó el cuestionario vencido");
  }

  private static String comprobarAltaEvaluacion(Sesion s) {
    var puesto = s.puestos.buscarPuesto(null, "Analista", "").get(0); // MODIFICACION - Eliminacion del metodo redundante buscarPuestos(..., ...)
    var candidatos = List.of(s.candidatos.buscarCandidatos("", "", 101).get(0),
        s.candidatos.buscarCandidatos("", "", 104).get(0));
    var canceladas = s.cuestionarios.generarClavesAcceso(candidatos);
    s.cuestionarios.limpiarClavesPendientes();
    try {
      s.cuestionarios.evaluarCandidatos(canceladas, puesto);
      throw new AssertionError("Se reutilizaron claves de una selección cancelada");
    } catch (IllegalStateException esperado) {
      comprobar(canceladas.stream().noneMatch(c -> s.registro.existeClave(c.getClaveAcceso())),
          "Se persistieron claves canceladas");
    }
    var claves = s.cuestionarios.generarClavesAcceso(candidatos);
    comprobar(claves.stream().map(CandidatoDTO::getClaveAcceso).distinct().count() == candidatos.size()
        && claves.stream().allMatch(c -> c.getClaveAcceso().matches("(?=.*[A-Z])(?=.*[0-9])[A-Z0-9]{8}")),
        "CU025 debe generar claves distintas, de ocho caracteres, con letras y dígitos");
    int antes = s.evaluaciones.obtenerEvaluacionesPorPuesto(puesto.getCodigo()).size();
    // El primer cuestionario y sus bloques ya están insertados al fallar el segundo.
    s.db.ejecutar("""
        ALTER TABLE "Cuestionario" ADD CONSTRAINT fallo_segundo CHECK ("nroCandidato" <> 104)
        """);
    try {
      s.cuestionarios.evaluarCandidatos(claves, puesto);
      throw new AssertionError("Se aceptó una evaluación parcial");
    } catch (IllegalStateException fallo) {
      comprobar(fallo.getMessage().contains("fallo_segundo"), fallo.getMessage());
      comprobar(s.evaluaciones.obtenerEvaluacionesPorPuesto(puesto.getCodigo()).size() == antes
          && cantidad(s.db, """
              SELECT count(*) FROM "Cuestionario" WHERE "nroCandidato" IN (101,104)
              """) == 0 && !s.registro.existeClave(claves.get(0).getClaveAcceso()),
          "Quedaron datos de la evaluación que falló");
    } finally {
      s.db.ejecutar("ALTER TABLE \"Cuestionario\" DROP CONSTRAINT fallo_segundo");
    }
    s.cuestionarios.evaluarCandidatos(claves, puesto);
    var lista = CatalogoPruebas.evaluacionesConCuestionarios(s.db, s.evaluaciones, puesto.getCodigo());
    comprobar(lista.size() == antes + 1, "El reintento duplicó la evaluación");
    var evaluacion = lista.getLast();
    var cabecera = s.evaluaciones.obtenerPorId(evaluacion.getId());
    comprobar(cabecera.getPuesto().getCodigo().equals(puesto.getCodigo())
        && cabecera.getFecha().equals(evaluacion.getFecha()) && cabecera.obtenerCuestionarios().isEmpty(),
        "La consulta por id debe recuperar el puesto sin volver a cargar los cuestionarios");
    comprobar(evaluacion.obtenerCuestionarios().size() == 2 && evaluacion.obtenerCuestionarios().stream()
        .allMatch(q -> q.getEvaluacion() == evaluacion && q.getCandidato() != null),
        "Faltan participantes de la evaluación");
    try {
      CatalogoPruebas.eliminarEvaluacion(s.db, evaluacion);
      throw new AssertionError("Se eliminó una evaluación con cuestionarios");
    } catch (IllegalArgumentException esperado) {
      comprobar(s.reportes.listarEvaluacionesDelPuesto(puesto.getCodigo()).size() == lista.size(),
          "Se perdió una evaluación al consultar el reporte");
    }
    try {
      var carpeta = Files.createTempDirectory("cu025-excel-");
      try {
        s.cuestionarios.exportarResultado(puesto, claves, carpeta.toString());
        try (var archivos = Files.list(carpeta)) {
          var archivo = archivos.filter(p -> p.toString().endsWith(".xls")).findFirst().orElseThrow();
          try {
            var contenido = Files.readString(archivo);
            for (var dto : claves) {
              var q = s.cuestionarios.porClave(dto.getClaveAcceso());
              comprobar(dto.getNroCandidato().equals(q.getCandidato().getNroCandidato())
                  && contenido.contains(">" + dto.getClaveAcceso() + "</Data>"),
                  "La clave exportada debe abrir el cuestionario de su candidato");
            }
          } finally {
            Files.deleteIfExists(archivo);
          }
        }
      } finally {
        Files.deleteIfExists(carpeta);
      }
    } catch (java.io.IOException e) {
      throw new AssertionError("Falló la exportación de claves", e);
    }
    return claves.get(0).getClaveAcceso();
  }

  public static void main(String[] args) {
    Postgres.esquemaPrueba();
    String clave;
    CuestionarioDAO.ItemEmision anterior;
    try (var s = new Sesion(Postgres.url())) {
      comprobarCargaInicial(s.db);
      comprobarCandidatosYCompetencias(s.db);
      comprobarPuestos(s);
      comprobar(cantidad(s.db, """
          SELECT count(*) FROM information_schema.triggers WHERE trigger_schema=current_schema()
          """) == 0, "Quedaron disparadores de ejecución");
      var puesto = s.puestos.buscarPuesto(null, "Analista", "").get(0); // MODIFICACION - Eliminacion del metodo redundante buscarPuestos(..., ...)
      var candidato = s.candidatos.buscarCandidatos("Gómez", "", null).get(0);
      CandidatoDAO candidatos = new CandidatoDAOSQL(s.db);
      comprobar(candidatos.buscarConCuestionarios().isEmpty(), "Hay candidatos con cuestionarios antes del alta");
      var claves = s.cuestionarios.generarClavesAcceso(List.<CandidatoDTO>of(candidato));
      s.cuestionarios.evaluarCandidatos(claves, puesto);
      comprobar(candidatos.buscarConCuestionarios().stream().map(Candidato::getNroCandidato).toList()
          .equals(List.of(candidato.getNroCandidato())), "Se esperaban solo los candidatos de la evaluación");
      clave = claves.get(0).getClaveAcceso();
      var q = s.cuestionarios.porClave(clave);
      var parametros = s.cuestionarios.obtenerParametros(q);
      comprobar(parametros.getId() == 1L && parametros.getTiempoMaximoMinutos() == 60,
          "El cuestionario no usa la configuración inicial");
      s.db.ejecutar("""
          INSERT INTO "ConfiguracionSistema" ("idConfiguracionSistema", "instruccionesCuestionario",
                                              "tiempoMaximoMinutos", "cantidadAccesosMaximos")
          VALUES (2, 'Otra configuración', 30, 5)
          """);
      s.db.ejecutar("""
          UPDATE "Cuestionario" SET "idConfiguracionSistema" = 2 WHERE "idCuestionario" = ?
          """, q.getId());
      ConfiguracionDAO dao = new ConfiguracionDAOSQL(s.db);
      comprobar(s.cuestionarios.obtenerParametros(q).getId() == 2L, "Se ignoró la configuración asociada");
      dao.actualizarParametros(new ConfiguracionSistema(2L, "Para este cuestionario", 40, 4));
      comprobar(s.cuestionarios.obtenerParametros(q).getTiempoMaximoMinutos() == 40
          && dao.obtenerParametros().getTiempoMaximoMinutos() == 60,
          "Se actualizó otra configuración o se reutilizaron parámetros anteriores");
      anterior = s.cuestionarios.cargarPorClave(clave).items().getFirst();
      var p = s.preguntas.buscarPregunta(anterior.factor()).stream()
          .filter(x -> x.getId().equals(anterior.idPregunta())).findFirst().orElseThrow();
      var opciones = p.getOpciones();
      s.preguntas.modificarPregunta(p, p.getTipo(), p.getNombre(), "Otro enunciado", "", opciones);
      comprobar(p.getOpciones().get(0).getId().equals(anterior.opciones().get(0).getId()),
          "Cambiar el enunciado creó otra versión de opciones");
      var nuevas = p.getOpciones().stream().map(o -> new OpcionRespuesta(o.getId(), o.getTexto(),
          o.getOrden() == 2 ? 10.0 : 0.0, o.getOrden(), true)).toList();
      s.preguntas.modificarPregunta(p, p.getTipo(), p.getNombre(), p.getEnunciado(), "", nuevas);
      comprobar(!p.getOpciones().get(0).getId().equals(anterior.opciones().get(0).getId()),
          "El cambio de ponderación sobrescribió una opción emitida");
    }

    try (var s = new Sesion(Postgres.url())) {
      comprobar(cantidad(s.db, "SELECT count(*) FROM app_pregunta") == 6
          && cantidad(s.db, "SELECT count(*) FROM app_pregunta WHERE enunciado = 'OTRO ENUNCIADO'") == 1,
          "Se volvió a cargar el catálogo al abrir la sesión");
      var q = s.cuestionarios.porClave(clave);
      var parametros = s.cuestionarios.obtenerParametros(q);
      comprobar(parametros.getId() == 2L && parametros.getCantidadAccesosMaximos() == 4
          && parametros.getTiempoMaximoMinutos() == 40
          && parametros.getInstruccionesCuestionario().equals("Para este cuestionario"),
          "No se recuperaron los parámetros del cuestionario tras reabrir la sesión");
      var items = s.cuestionarios.cargarPorClave(clave).items();
      comprobar(items.get(0).texto().equals(anterior.texto())
          && items.get(0).opciones().get(0).getPuntaje() == 10.0, "Se alteró la emisión");
      var doc = q.getCandidato();
      try {
        s.cuestionarios.validarIngreso(doc.getTipoDocumento(), doc.getNroDocumento() + "0", clave);
        throw new AssertionError("Se aceptó el documento de otro candidato");
      } catch (IllegalArgumentException esperado) {
        comprobar(s.cuestionarios.porClave(clave).getCantidadAccesos() == 0, "El rechazo consumió un ingreso");
      }
      var previo = s.cuestionarios.validarIngreso(doc.getTipoDocumento(), doc.getNroDocumento(), clave);
      comprobar(previo.getCantidadAccesos() == 0 && previo.getEstado() == EstadoCuestionario.ACTIVO,
          "Leer las instrucciones consumió un acceso");
      q = s.cuestionarios.iniciarCuestionario(q.getCandidato().getTipoDocumento(),
          q.getCandidato().getNroDocumento(), clave);
      var inicio = q.getFechaCambioEstado();
      try {
        s.cuestionarios.confirmarBloque(q);
        throw new AssertionError("Se aceptó un bloque vacío");
      } catch (IllegalArgumentException esperado) {
        comprobar(q.getPosicion() == 0, "Se avanzó sin responder");
      }
      comprobarCorreccion(s, q);
      var copia = s.cuestionarios.porClave(clave);
      while (q.getPosicion() < items.size()) {
        var bloque = s.cuestionarios.obtenerBloquePendiente(q);
        for (int i = q.getPosicion(); i < (q.getPosicion() + bloque.getPreguntas().size()); i++) {
          var item = items.get(i);
          // Dos competencias obtienen 10 y una obtiene 0. El promedio supera 5.
          s.cuestionarios.responder(q, i, item.opciones().get(item.factor().getId() == 1L ? 1 : 0));
        }
        if ((q.getPosicion() + bloque.getPreguntas().size()) == items.size()) {
          int posicion = q.getPosicion();
          s.db.ejecutar("ALTER TABLE \"ResultadoFactor\" ADD CONSTRAINT fallo_prueba CHECK (false)");
          try {
            s.cuestionarios.confirmarBloque(q);
            throw new AssertionError("Debió fallar el INSERT de ResultadoFactor");
          } catch (IllegalStateException esperado) {
            comprobar(esperado.getMessage().contains("fallo_prueba"), esperado.getMessage());
            comprobar(q.getPosicion() == posicion && q.getEstado() == EstadoCuestionario.EN_CURSO
                && q.getResultados().isEmpty(), "Avance parcial en memoria");
            comprobar(cantidad(s.db, """
                SELECT count(*) FROM "RegistroEjecucion" WHERE "idCuestionario" = ? AND accion = 'Confirmar bloque'
                """, q.getId()) == 2, "Se auditó la confirmación del bloque que falló");
            comprobar(cantidad(s.db, """
                SELECT count(*) FROM "Resultado"
                """) == 0 && cantidad(s.db, """
                SELECT count(*) FROM "BloqueCuestionario" WHERE completado
                """) == 2, "Avance parcial en la base");
          } finally {
            s.db.ejecutar("ALTER TABLE \"ResultadoFactor\" DROP CONSTRAINT fallo_prueba");
          }
        }
        s.cuestionarios.confirmarBloque(q);
        if (q.getPosicion() == q.getCantidadPreguntasPorBloque()) {
          comprobar(q.getBloques().getFirst().getCompletado(), "La confirmación no actualizó el bloque");
          try {
            s.cuestionarios.responder(copia, 0, copia.getBloques().getFirst().getPreguntas().getFirst().getOpciones().getLast());
            throw new AssertionError("Una lectura anterior pudo cambiar una respuesta confirmada");
          } catch (IllegalStateException esperado) {
            comprobar(primeraOpcion(s.cuestionarios.porClave(clave)).equals(primeraOpcion(q)),
                "Una respuesta confirmada cambió desde una copia anterior");
          }
        }
        if (q.getEstado() == EstadoCuestionario.EN_CURSO)
          comprobar(q.getFechaCambioEstado().equals(inicio), "Se cambió la fecha sin cambiar el estado");
      }
      s.cuestionarios.finalizarCuestionario(q);
      comprobar(!s.reportes.superaMinimos(q) && q.getResultados().stream().mapToDouble(Resultado::getPuntajeObtenido).average().orElseThrow() > 5, "El promedio compensó una competencia desaprobada");
      comprobar(cantidad(s.db, """
          SELECT count(*) FROM "Resultado" WHERE NOT cumplimiento AND "puntajeObtenido">"puntajeRequerido"
          """) == 1, "El resultado global no coincide");
      comprobar(cantidad(s.db, """
          SELECT count(*) FROM "RegistroEjecucion" WHERE "idCuestionario" = ? AND accion = 'Confirmar bloque'
          """, q.getId()) == 3, "Auditoría duplicada o faltante");
      comprobar(cantidad(s.db, """
          SELECT count(*) FROM "RegistroEjecucion"
          WHERE "idCuestionario" = ? AND accion = 'Ingresar' AND detalle = 'EN_CURSO' AND "fechaHora" = ?
          """, q.getId(), inicio.getTime()) == 1, "El ingreso no quedó asociado al cuestionario");
    }
    try (var s = new Sesion(Postgres.url())) {
      var q = s.cuestionarios.porClave(clave);
      comprobar(!s.reportes.superaMinimos(q) && q.getResultados().size() == 3
          && q.getResultados().stream().allMatch(r -> r.getResultadosFactor().size() == 1),
          "No se recuperó el detalle histórico del cuestionario");
      // El CU028 debe respetar el resultado registrado por CU026 si luego se cambian los mínimos.
      s.db.transaccion(() -> {
        CatalogoPruebas.aislar(s.db, () -> {
          var codigo = q.getPuesto().getCodigo();
          int ajustados = s.db.ejecutar("UPDATE requiere SET \"puntajeMinimo\" = 0 WHERE codigo = ?", codigo);
          comprobar(ajustados == 3, "No se actualizaron los requisitos del puesto de prueba");
          var historico = s.registro.buscarCuestionariosPorEvaluaciones(List.of(q.getEvaluacion().getId()))
              .stream().filter(c -> c.getId().equals(q.getId())).findFirst().orElseThrow();
          comprobar(!s.reportes.superaMinimos(historico), "Los mínimos actuales alteraron el resultado histórico");
          comprobar(s.reportes.puntajePromedio(historico) > 5, "Se alteró el promedio histórico");
        });
        return null;
      });
      comprobarOpciones(s);
      comprobarAuditoria(s.db);
      comprobarLimiteDeAccesos(s);
      clave = comprobarAltaEvaluacion(s);
    }
    try (var s = new Sesion(Postgres.url())) {
      var evaluacion = s.cuestionarios.porClave(clave).getEvaluacion();
      comprobar(evaluacion.obtenerCuestionarios().size() == 2 && cantidad(s.db, """
          SELECT count(*) FROM "Evaluacion"
          """) == 3, "La reapertura perdió participantes o volvió a guardar evaluaciones");
      comprobarVencimiento(s, clave);
    }
    System.out.println("OK: emisión, bloque incompleto, reversión, reintento, mínimos e historial.");
  }
}
