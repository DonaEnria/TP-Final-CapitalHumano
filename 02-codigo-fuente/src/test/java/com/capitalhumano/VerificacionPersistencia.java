package com.capitalhumano;
import com.capitalhumano.modelo.*;
import com.capitalhumano.dto.*;
import com.capitalhumano.persistencia.*;
import java.nio.file.*;
import java.util.*;

/** Se ejecuta en tres procesos separados para verificar cierres reales de la conexión. */
final class VerificacionPersistencia {
  private static void comprobar(boolean ok, String detalle) {
    if (!ok) throw new AssertionError(detalle);
  }

  public static void main(String[] args) throws Exception {
    Postgres.esquemaPrueba();
    try (var s = new Sesion(Postgres.url())) {
      var puesto = s.puestos.buscarPuesto(null, "Analista", "").get(0); // MODIFICACION - Eliminacion del metodo redundante buscarPuestos(..., ...)
      var candidato = s.candidatos.buscarCandidatos("Gómez", "", null).get(0);
      switch (args[1]) {
        case "crear" -> {
          var c = s.catalogo.buscarCompetencia("").get(0);
          var f = s.gestorFactores.buscarFactor(c).get(0);
          s.preguntas.darDeAltaPregunta(
              c,
              f,
              "Persistencia",
              "¿Se conserva esta pregunta?",
              "Inicial",
              s.respuestas.opcionesParaAlta(TipoPregunta.ESCALA),
              TipoPregunta.ESCALA);
          var p = s.preguntas.buscarPregunta(c, f, "Persistencia").get(0);
          s.preguntas.modificarPregunta(
              p,
              TipoPregunta.ESCALA,
              "Persistencia",
              "¿Se conserva esta pregunta?",
              "Editada",
              s.respuestas.opcionesParaAlta(TipoPregunta.ESCALA));
          var claves = s.cuestionarios.generarClavesAcceso(List.<CandidatoDTO>of(candidato));
          s.cuestionarios.evaluarCandidatos(claves, puesto);
          var emision = s.cuestionarios.cargarPorClave(claves.get(0).getClaveAcceso());
          var q = emision.cuestionario();
          var items = emision.items();
          q = s.cuestionarios.iniciarCuestionario(q.getCandidato().getTipoDocumento(), q.getCandidato().getNroDocumento(), q.getClave());
          for (int i = 0; i < Math.min(q.getPosicion() + q.getCantidadPreguntasPorBloque(), items.size()); i++) s.cuestionarios.responder(q, i, items.get(i).opciones().get(0));
          s.cuestionarios.confirmarBloque(q);
          s.cuestionarios.responder(q, q.getPosicion(), items.get(q.getPosicion()).opciones().get(0));
          Files.writeString(
              Path.of(args[0] + ".control"),
              q.getClave()
                  + "\n"
                  + items.stream()
                      .map(CuestionarioDAO.ItemEmision::texto)
                      .reduce((a, b) -> a + "\n" + b)
                      .orElseThrow());
        }
        case "retomar" -> {
          var lineas = Files.readAllLines(Path.of(args[0] + ".control"));
          var emision = s.cuestionarios.cargarPorClave(lineas.get(0));
          var q = emision.cuestionario();
          var items = emision.items();
          comprobar(
              q.getPosicion() == 2 && q.getBloques().stream().mapToInt(b -> b.getRespuestas().size()).sum() == 3 && q.getCantidadAccesos() == 1,
              "Bloque, borrador y accesos");
          comprobar(
              items.stream()
                  .map(CuestionarioDAO.ItemEmision::texto)
                  .toList()
                  .equals(lineas.subList(1, lineas.size())),
              "Misma selección de preguntas");
          var p = s.preguntas.buscarPregunta(null, null, "persistencia").get(0);
          comprobar("EDITADA".equals(p.getDescripcion()), "Edición de pregunta");
          s.preguntas.darDeBajaPregunta(p);
          q = s.cuestionarios.iniciarCuestionario(q.getCandidato().getTipoDocumento(), q.getCandidato().getNroDocumento(), q.getClave());
          while (q.getPosicion() < items.size()) {
            for (int i = q.getPosicion(); i < Math.min(q.getPosicion() + q.getCantidadPreguntasPorBloque(), items.size()); i++)
              s.cuestionarios.responder(q, i, items.get(i).opciones().get(0));
            s.cuestionarios.confirmarBloque(q);
          }
        }
        case "reporte" -> {
          var q = s.cuestionarios.porClave(Files.readAllLines(Path.of(args[0] + ".control")).get(0));
          comprobar(
              q.getEstado() == EstadoCuestionario.COMPLETADO
                  && q.getCantidadAccesos() == 2
                  && s.reportes.superaMinimos(q),
              "Cuestionario finalizado");
          comprobar(
              s.reportes
                  .emitirOrdenMerito(puesto, List.of(q.getEvaluacion().getId()))
                  .leerCuestionarios()
                  .stream().anyMatch(fila -> fila.getId().equals(q.getId()) && fila.getResultados().size() == 3),
              "Reporte reconstruido");
          comprobar(
              s.preguntas.buscarPregunta(null, null, "persistencia").isEmpty(), "Baja lógica");
          PruebasEjecucion.comprobarTrasReapertura(s);
          var claves = s.cuestionarios.generarClavesAcceso(List.<CandidatoDTO>of(candidato));
          s.cuestionarios.evaluarCandidatos(claves, puesto);
          comprobar(
              s.cuestionarios.porClave(claves.get(0).getClaveAcceso()).getId() > q.getId(),
              "Nuevo cuestionario después de reabrir");
        }
        default -> throw new IllegalArgumentException("Fase desconocida");
      }
    }
  }
}
