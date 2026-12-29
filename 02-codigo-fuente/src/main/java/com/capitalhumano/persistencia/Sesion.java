package com.capitalhumano.persistencia;

import com.capitalhumano.gestor.*;
import com.capitalhumano.servicio.*;

/** Comparte una conexión e inicializa los DAO, servicios y gestores de la aplicación. */
public class Sesion implements AutoCloseable {
  final BaseSQL db;
  final CuestionarioDAO registro;
  final EvaluacionDAO evaluaciones;

  public final GestorPreguntas preguntas;
  public final GestorFactores gestorFactores;
  public final GestorCompetencias catalogo;
  public final GestorPuestos puestos;
  public final GestorCandidatos candidatos;
  public final GestorCuestionarios cuestionarios;
  public final GestorOpcionesRespuesta respuestas;
  public final GestorReportes reportes;

  public Sesion(String url) {
    db = new BaseSQL(url);
    try {
      PuestoDAO puestoDAO = new PuestoDAOSQL(db);
      CompetenciaDAO competenciaDAO = new CompetenciaDAOSQL(db);
      FactorDAO factorDAO = new FactorDAOSQL(db, competenciaDAO);
      OpcionRespuestaDAO opcionDAO = new OpcionRespuestaDAOSQL(db);
      PreguntaDAO preguntaDAO = new PreguntaDAOSQL(db, opcionDAO);
      CandidatoDAO candidatoDAO = new CandidatoDAOSQL(db);
      ConfiguracionDAO configuracionDAO = new ConfiguracionDAOSQL(db);
      evaluaciones = new EvaluacionDAOSQL(db, puestoDAO);
      registro = new CuestionarioDAOSQL(db, opcionDAO, evaluaciones);

      AuditoriaDAO auditoriaDAO = new AuditoriaDAOSQL(db);
      var servicioAuditoria = new ServicioAuditoria(auditoriaDAO);
      IProveedorIA proveedorIA = new ServicioIntegracionIA(new API_Externa_IA());
      respuestas = new GestorOpcionesRespuesta(opcionDAO);
      preguntas = new GestorPreguntas(preguntaDAO, proveedorIA, servicioAuditoria, "CONSULTOR");
      gestorFactores = new GestorFactores(factorDAO, competenciaDAO);
      catalogo = new GestorCompetencias(competenciaDAO, gestorFactores, preguntas);
      puestos = new GestorPuestos(puestoDAO, registro);
      cuestionarios = new GestorCuestionarios(candidatoDAO, registro, evaluaciones,
          new ExportadorExcel(), configuracionDAO, factorDAO, preguntaDAO, servicioAuditoria);
      candidatos = new GestorCandidatos(candidatoDAO, cuestionarios);
      reportes = new GestorReportes(evaluaciones, registro, new ExportadorCSV(), cuestionarios);
    } catch (RuntimeException | Error fallo) {
      db.close();
      throw fallo;
    }
  }

  @Override
  public void close() {
    db.close();
  }
}